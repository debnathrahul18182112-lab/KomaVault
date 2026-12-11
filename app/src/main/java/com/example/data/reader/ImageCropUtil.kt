package com.example.data.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import coil.size.Size
import coil.transform.Transformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure pixel-coordinate crop rectangle returned by [ImageCropUtil.computeCropBounds].
 */
data class CropBounds(
  val left: Int,
  val top: Int,
  val right: Int,
  val bottom: Int,
) {
  val width: Int get() = (right - left).coerceAtLeast(0)
  val height: Int get() = (bottom - top).coerceAtLeast(0)
}

/**
 * Fast, memory-safe Auto Crop Borders utility for Offline CBZ/CBR/ZIP/PDF/Folder pages.
 *
 * Scans outer edges (top, bottom, left, right) for uniform near-white (RGB >= 240)
 * or near-black (RGB <= 18) margins, applies a 2px safety margin, caps cropping at 35%
 * per side, and protects dark artwork from over-cropping.
 */
object ImageCropUtil {

  private const val WHITE_THRESHOLD = 240
  private const val BLACK_THRESHOLD = 18
  private const val SAFETY_MARGIN_PX = 2
  private const val MAX_CROP_RATIO = 0.35f
  private const val MIN_MEANINGFUL_TRIM_PX = 4

  // Bounded memory-safe LRU cache (~1/10 heap, capped at 24 MB) for direct bitmap crop lookups
  private val maxCacheKb: Int = (Runtime.getRuntime().maxMemory() / 1024L / 10L)
    .toInt()
    .coerceIn(4 * 1024, 24 * 1024)

  private val croppedBitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.allocationByteCount / 1024).coerceAtLeast(1)
  }

  /**
   * Computes crop bounds on raw ARGB_8888 pixels. Pure Kotlin for fast execution & JVM unit testing.
   */
  fun computeCropBounds(width: Int, height: Int, pixels: IntArray): CropBounds {
    val full = CropBounds(0, 0, width, height)
    if (width < 24 || height < 24 || pixels.size < width * height) return full

    val maxCropX = (width * MAX_CROP_RATIO).toInt()
    val maxCropY = (height * MAX_CROP_RATIO).toInt()
    val stepX = (width / 180).coerceAtLeast(1)
    val stepY = (height / 180).coerceAtLeast(1)

    val topMode = detectRowBorderMode(pixels, width, 0, stepX)
    val bottomMode = detectRowBorderMode(pixels, width, height - 1, stepX)
    val leftMode = detectColBorderMode(pixels, width, height, 0, stepY)
    val rightMode = detectColBorderMode(pixels, width, height, width - 1, stepY)

    // Guard against full-bleed dark/black pages: if all 4 edges are black, confirm interior has visible artwork
    val allBlackEdges = topMode == BorderMode.BLACK &&
      bottomMode == BorderMode.BLACK &&
      leftMode == BorderMode.BLACK &&
      rightMode == BorderMode.BLACK
    if (allBlackEdges && !hasNonBlackInterior(pixels, width, height)) {
      return full
    }

    var rawTop = 0
    if (topMode != BorderMode.NONE) {
      while (rawTop < maxCropY && isRowUniformBorder(pixels, width, rawTop, stepX, topMode)) {
        rawTop++
      }
    }

    var rawBottom = height - 1
    val minBottom = (height - 1 - maxCropY).coerceAtLeast(rawTop + 1)
    if (bottomMode != BorderMode.NONE) {
      while (rawBottom > minBottom && isRowUniformBorder(pixels, width, rawBottom, stepX, bottomMode)) {
        rawBottom--
      }
    }

    var rawLeft = 0
    if (leftMode != BorderMode.NONE) {
      while (rawLeft < maxCropX && isColUniformBorder(pixels, width, height, rawLeft, stepY, leftMode)) {
        rawLeft++
      }
    }

    var rawRight = width - 1
    val minRight = (width - 1 - maxCropX).coerceAtLeast(rawLeft + 1)
    if (rightMode != BorderMode.NONE) {
      while (rawRight > minRight && isColUniformBorder(pixels, width, height, rawRight, stepY, rightMode)) {
        rawRight--
      }
    }

    // Apply 2px safety margin on any cropped side so linework is never clipped
    val safeLeft = if (rawLeft > 0) (rawLeft - SAFETY_MARGIN_PX).coerceAtLeast(0) else 0
    val safeTop = if (rawTop > 0) (rawTop - SAFETY_MARGIN_PX).coerceAtLeast(0) else 0
    val safeRight = if (rawRight < width - 1) (rawRight + 1 + SAFETY_MARGIN_PX).coerceAtMost(width) else width
    val safeBottom = if (rawBottom < height - 1) (rawBottom + 1 + SAFETY_MARGIN_PX).coerceAtMost(height) else height

    val trimmedLeft = safeLeft
    val trimmedTop = safeTop
    val trimmedRight = width - safeRight
    val trimmedBottom = height - safeBottom

    // Skip tiny 1-3px noise trims and guard against degenerate crops
    val hasMeaningfulTrim = trimmedLeft >= MIN_MEANINGFUL_TRIM_PX ||
      trimmedTop >= MIN_MEANINGFUL_TRIM_PX ||
      trimmedRight >= MIN_MEANINGFUL_TRIM_PX ||
      trimmedBottom >= MIN_MEANINGFUL_TRIM_PX

    val newW = safeRight - safeLeft
    val newH = safeBottom - safeTop
    if (!hasMeaningfulTrim || newW < (width * 0.30f).toInt() || newH < (height * 0.30f).toInt()) {
      return full
    }

    return CropBounds(
      left = safeLeft,
      top = safeTop,
      right = safeRight,
      bottom = safeBottom,
    )
  }

  /**
   * Crops uniform near-white or near-black outer borders from [source] on [Dispatchers.IO].
   * Returns [source] unchanged if no safe crop applies.
   */
  suspend fun cropBorders(source: Bitmap): Bitmap = withContext(Dispatchers.IO) {
    cropBordersSync(source)
  }

  /**
   * Memory-safe LRU cached crop entry point for direct Bitmap callers.
   */
  suspend fun getOrCropCached(cacheKey: String, source: Bitmap): Bitmap = withContext(Dispatchers.IO) {
    croppedBitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }
    val cropped = cropBordersSync(source)
    if (!cropped.isRecycled) {
      croppedBitmapCache.put(cacheKey, cropped)
    }
    cropped
  }

  fun clearCache() {
    croppedBitmapCache.evictAll()
  }

  internal fun cropBordersSync(source: Bitmap): Bitmap {
    if (source.isRecycled || source.width < 24 || source.height < 24) return source

    // Downsample analysis grid for huge pages so scanning takes < 3ms and uses tiny temporary RAM
    val maxAnalysisDim = 480
    val scaleDown = maxOf(source.width, source.height).toFloat() / maxAnalysisDim
    val sampleBitmap = if (scaleDown > 1.25f) {
      val sw = (source.width / scaleDown).toInt().coerceAtLeast(32)
      val sh = (source.height / scaleDown).toInt().coerceAtLeast(32)
      Bitmap.createScaledBitmap(source, sw, sh, false)
    } else {
      source
    }

    val bounds = try {
      val w = sampleBitmap.width
      val h = sampleBitmap.height
      val pixels = IntArray(w * h)
      sampleBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
      val sampledBounds = computeCropBounds(w, h, pixels)
      if (sampleBitmap === source) {
        sampledBounds
      } else {
        val ratioX = source.width.toFloat() / w
        val ratioY = source.height.toFloat() / h
        val left = if (sampledBounds.left > 0) {
          ((sampledBounds.left * ratioX).toInt() - SAFETY_MARGIN_PX).coerceIn(0, (source.width * MAX_CROP_RATIO).toInt())
        } else 0
        val top = if (sampledBounds.top > 0) {
          ((sampledBounds.top * ratioY).toInt() - SAFETY_MARGIN_PX).coerceIn(0, (source.height * MAX_CROP_RATIO).toInt())
        } else 0
        val right = if (sampledBounds.right < w) {
          ((sampledBounds.right * ratioX).toInt() + SAFETY_MARGIN_PX).coerceIn(
            source.width - (source.width * MAX_CROP_RATIO).toInt(),
            source.width,
          )
        } else source.width
        val bottom = if (sampledBounds.bottom < h) {
          ((sampledBounds.bottom * ratioY).toInt() + SAFETY_MARGIN_PX).coerceIn(
            source.height - (source.height * MAX_CROP_RATIO).toInt(),
            source.height,
          )
        } else source.height
        CropBounds(left, top, right, bottom)
      }
    } finally {
      if (sampleBitmap !== source && !sampleBitmap.isRecycled) {
        sampleBitmap.recycle()
      }
    }

    if (bounds.left == 0 && bounds.top == 0 && bounds.right == source.width && bounds.bottom == source.height) {
      return source
    }
    if (bounds.width < 24 || bounds.height < 24) return source

    return runCatching {
      Bitmap.createBitmap(source, bounds.left, bounds.top, bounds.width, bounds.height)
    }.getOrDefault(source)
  }

  /**
   * Reads aspect ratio (width / height) of a page using inJustDecodeBounds=true (zero pixel allocation).
   */
  suspend fun readPageAspectRatio(
    context: Context,
    session: ComicReaderSession,
    source: ComicPageSource,
  ): Float? = withContext(Dispatchers.IO) {
    when (source) {
      is ComicPageSource.FilePage -> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.file.absolutePath, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) {
          opts.outWidth.toFloat() / opts.outHeight.toFloat()
        } else null
      }

      is ComicPageSource.UriPage -> {
        runCatching {
          val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          context.contentResolver.openInputStream(source.uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
          }
          if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth.toFloat() / opts.outHeight.toFloat()
          } else null
        }.getOrNull()
      }

      is ComicPageSource.PdfPage -> session.getPdfPageAspectRatio(source.pageIndex)

      is ComicPageSource.ZipEntryPage -> session.getZipPageAspectRatio(source.entryName)
    }
  }

  private enum class BorderMode { NONE, WHITE, BLACK }

  private fun detectRowBorderMode(pixels: IntArray, width: Int, row: Int, step: Int): BorderMode {
    if (isRowUniformBorder(pixels, width, row, step, BorderMode.WHITE)) return BorderMode.WHITE
    if (isRowUniformBorder(pixels, width, row, step, BorderMode.BLACK)) return BorderMode.BLACK
    return BorderMode.NONE
  }

  private fun detectColBorderMode(
    pixels: IntArray,
    width: Int,
    height: Int,
    col: Int,
    step: Int,
  ): BorderMode {
    if (isColUniformBorder(pixels, width, height, col, step, BorderMode.WHITE)) return BorderMode.WHITE
    if (isColUniformBorder(pixels, width, height, col, step, BorderMode.BLACK)) return BorderMode.BLACK
    return BorderMode.NONE
  }

  private fun isRowUniformBorder(
    pixels: IntArray,
    width: Int,
    row: Int,
    step: Int,
    mode: BorderMode,
  ): Boolean {
    val rowOffset = row * width
    var total = 0
    var matching = 0
    var x = 0
    while (x < width) {
      total++
      if (matchesMode(pixels[rowOffset + x], mode)) matching++
      x += step
    }
    if (total == 0) return false
    val requiredRatio = if (mode == BorderMode.BLACK) 0.992f else 0.985f
    return (matching.toFloat() / total) >= requiredRatio
  }

  private fun isColUniformBorder(
    pixels: IntArray,
    width: Int,
    height: Int,
    col: Int,
    step: Int,
    mode: BorderMode,
  ): Boolean {
    var total = 0
    var matching = 0
    var y = 0
    while (y < height) {
      total++
      if (matchesMode(pixels[y * width + col], mode)) matching++
      y += step
    }
    if (total == 0) return false
    val requiredRatio = if (mode == BorderMode.BLACK) 0.992f else 0.985f
    return (matching.toFloat() / total) >= requiredRatio
  }

  private fun hasNonBlackInterior(pixels: IntArray, width: Int, height: Int): Boolean {
    val startX = width / 4
    val endX = (width * 3) / 4
    val startY = height / 4
    val endY = (height * 3) / 4
    val stepX = ((endX - startX) / 24).coerceAtLeast(1)
    val stepY = ((endY - startY) / 24).coerceAtLeast(1)
    var brightSamples = 0
    var y = startY
    while (y < endY) {
      val rowOffset = y * width
      var x = startX
      while (x < endX) {
        if (!matchesMode(pixels[rowOffset + x], BorderMode.BLACK)) {
          brightSamples++
          if (brightSamples >= 6) return true
        }
        x += stepX
      }
      y += stepY
    }
    return false
  }

  private fun matchesMode(argb: Int, mode: BorderMode): Boolean {
    val a = (argb ushr 24) and 0xFF
    if (a < 16) return mode == BorderMode.WHITE
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return when (mode) {
      BorderMode.WHITE -> r >= WHITE_THRESHOLD && g >= WHITE_THRESHOLD && b >= WHITE_THRESHOLD
      BorderMode.BLACK -> r <= BLACK_THRESHOLD && g <= BLACK_THRESHOLD && b <= BLACK_THRESHOLD
      BorderMode.NONE -> false
    }
  }
}

/**
 * Memory-safe Coil Transformation that auto-crops uniform white/black comic page borders
 * on Dispatchers.IO while leveraging Coil's bounded memory LRU cache.
 */
object AutoCropBordersTransformation : Transformation {
  override val cacheKey: String = "komavault_auto_crop_borders_v1"

  override suspend fun transform(input: Bitmap, size: Size): Bitmap =
    ImageCropUtil.cropBorders(input)
}
