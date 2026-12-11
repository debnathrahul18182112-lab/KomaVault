package com.example.data.reader

import android.content.Context
import android.graphics.Bitmap
import coil.ImageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers

data class PdfRenderSize(
  val width: Int,
  val height: Int,
  val appliedScale: Float,
)

/**
 * Pure zoom state rules shared by Offline Reader gestures and HUD zoom buttons.
 */
object ReaderZoomSpec {
  const val MIN_ZOOM = 1.0f
  const val MAX_ZOOM = 4.0f
  const val ZOOM_STEP = 0.5f
  const val ZOOMED_THRESHOLD = 1.05f
  const val DOUBLE_TAP_MID_ZOOM = 2.0f
  const val DOUBLE_TAP_HIGH_ZOOM = 3.2f

  /**
   * Cycles double-tap zoom smoothly: 1.0x -> 2.0x -> 3.2x -> 1.0x.
   */
  fun nextDoubleTapScale(currentScale: Float): Float = when {
    currentScale < 1.5f -> DOUBLE_TAP_MID_ZOOM
    currentScale < 2.7f -> DOUBLE_TAP_HIGH_ZOOM
    else -> MIN_ZOOM
  }

  fun stepZoomIn(currentScale: Float): Float =
    (currentScale + ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM)

  fun stepZoomOut(currentScale: Float): Float =
    (currentScale - ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM)

  fun formatZoomPercent(scale: Float): String =
    "${(scale.coerceIn(MIN_ZOOM, MAX_ZOOM) * 100f).roundToInt()}%"
}

/**
 * High-resolution, OOM-safe page decoding and bounded LRU memory pipeline for the Offline Reader.
 *
 * - CBZ / CBR / ZIP / Folder images decode in full crisp ARGB_8888 up to 2560px width on Dispatchers.IO.
 * - PDF pages compute uniform 2.5x–3.0x DPI scaling cleanly capped at 2400px width.
 * - Memory LRU cache is strictly bounded (~16% of app heap, 16–48 MB) to prevent OutOfMemoryError.
 */
object ReaderImagePipeline {

  const val MAX_IMAGE_WIDTH_PX = 2560
  const val MAX_IMAGE_HEIGHT_PX = 6144

  const val PDF_MIN_DPI_SCALE = 2.5f
  const val PDF_TARGET_DPI_SCALE = 3.0f
  const val PDF_MAX_WIDTH_PX = 2400
  const val PDF_MAX_HEIGHT_PX = 4096

  private const val MIN_LRU_CACHE_BYTES = 16L * 1024L * 1024L
  private const val MAX_LRU_CACHE_BYTES = 48L * 1024L * 1024L

  @Volatile
  private var sharedImageLoader: ImageLoader? = null

  /**
   * Computes a safe bounded memory LRU size in bytes (~16% of max heap, clamped 16 MB..48 MB)
   * so high-res ARGB_8888 pages stay fast without triggering OutOfMemoryError.
   */
  fun computeSafeLruCacheBytes(maxHeapBytes: Long): Int {
    val target = maxHeapBytes / 6L
    return target.coerceIn(MIN_LRU_CACHE_BYTES, MAX_LRU_CACHE_BYTES).toInt()
  }

  /**
   * Computes crisp uniform PDF render dimensions at 2.5x–3.0x DPI scale, cleanly capped at
   * [maxWidthPx] (2400px) and [maxHeightPx] (4096px) while preserving exact aspect ratio.
   */
  fun computePdfRenderSize(
    pageWidth: Int,
    pageHeight: Int,
    targetDpiScale: Float = PDF_TARGET_DPI_SCALE,
    maxWidthPx: Int = PDF_MAX_WIDTH_PX,
    maxHeightPx: Int = PDF_MAX_HEIGHT_PX,
  ): PdfRenderSize {
    val safeW = pageWidth.coerceAtLeast(1)
    val safeH = pageHeight.coerceAtLeast(1)
    val desiredScale = targetDpiScale.coerceIn(PDF_MIN_DPI_SCALE, PDF_TARGET_DPI_SCALE)
    val widthLimitScale = maxWidthPx.toFloat() / safeW.toFloat()
    val heightLimitScale = maxHeightPx.toFloat() / safeH.toFloat()
    val finalScale = minOf(desiredScale, widthLimitScale, heightLimitScale)
    val outW = (safeW * finalScale).roundToInt().coerceIn(1, maxWidthPx)
    val outH = (safeH * finalScale).roundToInt().coerceIn(1, maxHeightPx)
    return PdfRenderSize(width = outW, height = outH, appliedScale = finalScale)
  }

  /**
   * Dedicated Offline Reader Coil ImageLoader configured for crisp ARGB_8888 decoding on IO
   * with a strictly bounded LRU memory cache.
   */
  fun getImageLoader(context: Context): ImageLoader {
    sharedImageLoader?.let { return it }
    return synchronized(this) {
      sharedImageLoader ?: run {
        val appContext = context.applicationContext
        val cacheBytes = computeSafeLruCacheBytes(Runtime.getRuntime().maxMemory())
        ImageLoader.Builder(appContext)
          .bitmapConfig(Bitmap.Config.ARGB_8888)
          .allowRgb565(false)
          .allowHardware(false)
          .crossfade(false)
          .fetcherDispatcher(Dispatchers.IO)
          .decoderDispatcher(Dispatchers.IO)
          .transformationDispatcher(Dispatchers.IO)
          .memoryCache {
            MemoryCache.Builder(appContext)
              .maxSizeBytes(cacheBytes)
              .strongReferencesEnabled(true)
              .weakReferencesEnabled(true)
              .build()
          }
          .build()
          .also { sharedImageLoader = it }
      }
    }
  }

  /**
   * Builds a crisp ARGB_8888 ImageRequest preserving native resolution up to 2560px width
   * without over-downsampling to viewport size.
   */
  fun buildHighResPageRequest(
    context: Context,
    data: Any,
    autoCropBorders: Boolean,
    retryAttempt: Int = 0,
  ): ImageRequest {
    val builder = ImageRequest.Builder(context)
      .data(data)
      .bitmapConfig(Bitmap.Config.ARGB_8888)
      .allowRgb565(false)
      .allowHardware(false)
      .size(Size(Dimension.Pixels(MAX_IMAGE_WIDTH_PX), Dimension.Pixels(MAX_IMAGE_HEIGHT_PX)))
      .scale(Scale.FIT)
      .precision(Precision.INEXACT)
      .memoryCachePolicy(if (retryAttempt > 0) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)
      .crossfade(false)

    if (retryAttempt > 0) {
      builder.setParameter("retry_attempt", retryAttempt)
    }
    if (autoCropBorders) {
      builder.transformations(AutoCropBordersTransformation)
    }
    return builder.build()
  }

  /**
   * Releases cached high-resolution reader bitmaps when exiting the Offline Reader.
   */
  fun clearMemoryCache() {
    sharedImageLoader?.memoryCache?.clear()
    ImageCropUtil.clearCache()
  }
}
