package com.example.data.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.LocalComicEntity
import com.github.junrar.Archive
import com.github.junrar.exception.UnsupportedRarV5Exception
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ComicPageSource {
  data class FilePage(val file: File) : ComicPageSource
  data class UriPage(val uri: Uri) : ComicPageSource
  data class PdfPage(val pageIndex: Int) : ComicPageSource
  data class ZipEntryPage(val pageIndex: Int, val entryName: String) : ComicPageSource
}

sealed interface ComicOpenResult {
  data class Ready(val session: ComicReaderSession) : ComicOpenResult
  data class Error(
    val title: String,
    val message: String,
    val isRar5Unsupported: Boolean = false,
  ) : ComicOpenResult
}

/**
 * Active open comic session with on-demand synchronized ZipFile decoding, bounded in-memory
 * bitmap LRU caching, automatic archive recovery, and idempotent resource cleanup.
 */
class ComicReaderSession(
  val comic: LocalComicEntity,
  val pages: List<ComicPageSource>,
  private val pdfRenderer: PdfRenderer? = null,
  private val pdfPfd: ParcelFileDescriptor? = null,
  private val pdfCacheDir: File? = null,
  private val zipArchiveFile: File? = null,
  initialZipFile: ZipFile? = null,
  private val ensureZipArchive: (suspend () -> File?)? = null,
  private val onSessionClosed: (() -> Unit)? = null,
) : AutoCloseable {

  private val closed = AtomicBoolean(false)
  private val pdfMutex = Mutex()
  private val zipReopenMutex = Mutex()

  @Volatile
  private var zipFile: ZipFile? = initialZipFile

  // Bounded in-memory LRU cache (~1/8 heap, clamped 8 MB..32 MB) for on-demand ZipFile bitmaps
  private val zipBitmapCache: LruCache<Int, Bitmap> by lazy {
    val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L)
      .toInt()
      .coerceIn(8 * 1024, 32 * 1024)
    object : LruCache<Int, Bitmap>(maxKb) {
      override fun sizeOf(key: Int, value: Bitmap): Int =
        (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
  }

  val pageCount: Int get() = pages.size

  /**
   * Synchronous fast-path lookup for already-decoded CBZ/ZIP pages to avoid spinner flashes
   * when swiping across cached pages.
   */
  fun getCachedZipPageBitmap(pageIndex: Int): Bitmap? {
    if (closed.get()) return null
    return zipBitmapCache.get(pageIndex)?.takeIf { !it.isRecycled }
  }

  /**
   * Decodes a CBZ/ZIP page directly from [ZipFile.getInputStream] on [Dispatchers.IO] in crisp
   * ARGB_8888 (capped safely at 2560px max dimension) and caches it in [zipBitmapCache].
   * Automatically recovers and re-copies the archive from [comic.uriString] if missing.
   */
  suspend fun decodeZipPageBitmap(
    pageIndex: Int,
    entryName: String,
    autoCropBorders: Boolean = false,
    forceReload: Boolean = false,
  ): Bitmap? = withContext(Dispatchers.IO) {
    if (closed.get()) return@withContext null

    if (!forceReload) {
      val cached = zipBitmapCache.get(pageIndex)?.takeIf { !it.isRecycled }
      if (cached != null) {
        return@withContext if (autoCropBorders) {
          ImageCropUtil.getOrCropCached("${comic.id}_zip_$pageIndex", cached)
        } else {
          cached
        }
      }
    } else {
      zipBitmapCache.remove(pageIndex)
    }

    var decoded = decodeZipEntryOnce(entryName = entryName, forceReopen = false)
    if (decoded == null && !closed.get()) {
      decoded = decodeZipEntryOnce(entryName = entryName, forceReopen = true)
    }

    val finalBitmap = decoded?.takeIf { !it.isRecycled } ?: return@withContext null
    if (!closed.get()) {
      zipBitmapCache.put(pageIndex, finalBitmap)
    }

    if (autoCropBorders) {
      ImageCropUtil.getOrCropCached("${comic.id}_zip_$pageIndex", finalBitmap)
    } else {
      finalBitmap
    }
  }

  /**
   * Gently pre-decodes an adjacent CBZ/ZIP page into memory if not already cached.
   */
  suspend fun prefetchZipPage(pageIndex: Int, entryName: String) {
    if (closed.get()) return
    if (getCachedZipPageBitmap(pageIndex) != null) return
    decodeZipPageBitmap(
      pageIndex = pageIndex,
      entryName = entryName,
      autoCropBorders = false,
      forceReload = false,
    )
  }

  /**
   * Reads aspect ratio (width / height) of a CBZ/ZIP entry using inJustDecodeBounds=true
   * (zero pixel allocation) synchronized on the active [ZipFile].
   */
  suspend fun getZipPageAspectRatio(entryName: String): Float? = withContext(Dispatchers.IO) {
    if (closed.get()) return@withContext null
    val zf = getOrReopenZipFile(forceReopen = false) ?: return@withContext null
    synchronized(zf) {
      if (closed.get()) return@synchronized null
      runCatching {
        val entry = zf.getEntry(entryName) ?: return@synchronized null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        zf.getInputStream(entry).use { stream ->
          BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
          bounds.outWidth.toFloat() / bounds.outHeight.toFloat()
        } else null
      }.getOrNull()
    }
  }

  private suspend fun getOrReopenZipFile(forceReopen: Boolean): ZipFile? {
    if (closed.get()) return null
    val expectedFile = zipArchiveFile
    val current = zipFile
    val fileMissing = expectedFile != null && (!expectedFile.exists() || expectedFile.length() == 0L)
    if (!forceReopen && current != null && !fileMissing) {
      return current
    }

    return zipReopenMutex.withLock {
      if (closed.get()) return@withLock null
      val recheck = zipFile
      val recheckMissing = expectedFile != null && (!expectedFile.exists() || expectedFile.length() == 0L)
      if (!forceReopen && recheck != null && !recheckMissing) {
        return@withLock recheck
      }

      val staleZip = zipFile
      zipFile = null
      if (staleZip != null) {
        synchronized(staleZip) { runCatching { staleZip.close() } }
      }

      val recoveredFile = ensureZipArchive?.invoke() ?: expectedFile
      if (recoveredFile == null || !recoveredFile.exists() || recoveredFile.length() == 0L) {
        return@withLock null
      }

      runCatching {
        ZipFile(recoveredFile).also { reopened ->
          if (closed.get()) {
            runCatching { reopened.close() }
            return@withLock null
          }
          zipFile = reopened
        }
      }.getOrNull()
    }
  }

  private suspend fun decodeZipEntryOnce(entryName: String, forceReopen: Boolean): Bitmap? {
    val zf = getOrReopenZipFile(forceReopen = forceReopen) ?: return null
    return synchronized(zf) {
      if (closed.get()) return@synchronized null
      runCatching {
        val entry = zf.getEntry(entryName) ?: return@synchronized null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        zf.getInputStream(entry).use { stream ->
          BitmapFactory.decodeStream(stream, null, bounds)
        }
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return@synchronized null

        val maxDim = maxOf(srcW, srcH)
        var sampleSize = 1
        while (maxDim / (sampleSize * 2) >= MAX_ZIP_BITMAP_DIM_PX) {
          sampleSize *= 2
        }

        decodeEntryWithSampleSize(zf, entry, sampleSize)
          ?: decodeEntryWithSampleSize(zf, entry, sampleSize * 2)
      }.getOrNull()
    }
  }

  private fun decodeEntryWithSampleSize(
    zf: ZipFile,
    entry: ZipEntry,
    sampleSize: Int,
  ): Bitmap? {
    return try {
      val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize.coerceAtLeast(1)
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inDither = false
        inScaled = false
      }
      val raw = zf.getInputStream(entry).use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
      } ?: return null

      val maxActual = maxOf(raw.width, raw.height)
      if (maxActual <= MAX_ZIP_BITMAP_DIM_PX) {
        raw
      } else {
        val ratio = MAX_ZIP_BITMAP_DIM_PX.toFloat() / maxActual.toFloat()
        val targetW = (raw.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (raw.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
        if (scaled !== raw) {
          raw.recycle()
        }
        scaled
      }
    } catch (_: OutOfMemoryError) {
      zipBitmapCache.trimToSize(zipBitmapCache.maxSize() / 2)
      null
    }
  }

  /**
   * Lazily renders a PDF page at crisp 2.5x–3.0x DPI scale (capped cleanly at 2400px max width)
   * onto a white ARGB_8888 bitmap on Dispatchers.IO.
   */
  suspend fun renderPdfPageToFile(
    pageIndex: Int,
    maxWidthPx: Int = ReaderImagePipeline.PDF_MAX_WIDTH_PX,
  ): File? =
    withContext(Dispatchers.IO) {
      if (closed.get()) return@withContext null
      val renderer = pdfRenderer ?: return@withContext null
      val dir = pdfCacheDir ?: return@withContext null
      if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null

      val targetFile = File(dir, "pdf_hd_page_${String.format(Locale.US, "%05d", pageIndex)}.jpg")
      if (targetFile.exists() && targetFile.length() > 0L) {
        return@withContext targetFile
      }

      pdfMutex.withLock {
        if (closed.get()) return@withLock null
        if (targetFile.exists() && targetFile.length() > 0L) {
          return@withLock targetFile
        }
        runCatching {
          dir.mkdirs()
          val tmpFile = File(dir, "pdf_hd_page_${String.format(Locale.US, "%05d", pageIndex)}.tmp")
          renderer.openPage(pageIndex).use { page ->
            val renderSize = ReaderImagePipeline.computePdfRenderSize(
              pageWidth = page.width,
              pageHeight = page.height,
              targetDpiScale = ReaderImagePipeline.PDF_TARGET_DPI_SCALE,
              maxWidthPx = maxWidthPx,
              maxHeightPx = ReaderImagePipeline.PDF_MAX_HEIGHT_PX,
            )
            val bitmap = Bitmap.createBitmap(
              renderSize.width,
              renderSize.height,
              Bitmap.Config.ARGB_8888,
            )
            try {
              val canvas = Canvas(bitmap)
              canvas.drawColor(Color.WHITE)
              page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              FileOutputStream(tmpFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
              }
            } finally {
              bitmap.recycle()
            }
          }
          if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
          }
          targetFile
        }.getOrNull()
      }
    }

  /**
   * Returns aspect ratio (width / height) of a PDF page without rendering a bitmap.
   */
  suspend fun getPdfPageAspectRatio(pageIndex: Int): Float? = withContext(Dispatchers.IO) {
    if (closed.get()) return@withContext null
    val renderer = pdfRenderer ?: return@withContext null
    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null
    pdfMutex.withLock {
      if (closed.get()) return@withLock null
      runCatching {
        renderer.openPage(pageIndex).use { page ->
          if (page.width > 0 && page.height > 0) {
            page.width.toFloat() / page.height.toFloat()
          } else null
        }
      }.getOrNull()
    }
  }

  override fun close() {
    if (!closed.compareAndSet(false, true)) return
    val activeZip = zipFile
    zipFile = null
    if (activeZip != null) {
      synchronized(activeZip) {
        runCatching { activeZip.close() }
      }
    }
    runCatching { zipBitmapCache.evictAll() }
    runCatching { pdfRenderer?.close() }
    runCatching { pdfPfd?.close() }
    runCatching { onSessionClosed?.invoke() }
  }

  companion object {
    const val MAX_ZIP_BITMAP_DIM_PX = 2560
  }
}

class ComicReaderEngine(private val context: Context) {

  private val readerArchivesRoot: File
    get() = File(context.filesDir, "reader_archives").apply { mkdirs() }

  private val readerCbrRoot: File
    get() = File(context.filesDir, "reader_cbr").apply { mkdirs() }

  private val readerPdfCacheRoot: File
    get() = File(context.cacheDir, "reader_pdf_cache").apply { mkdirs() }

  private val coversDir: File
    get() = File(context.cacheDir, "covers").apply { mkdirs() }

  private val comicMutexes = ConcurrentHashMap<String, Mutex>()
  private val activeArchiveHashes = ConcurrentHashMap.newKeySet<String>()
  private val activeCbrHashes = ConcurrentHashMap.newKeySet<String>()
  private val activePdfHashes = ConcurrentHashMap.newKeySet<String>()

  private fun mutexFor(hash: String): Mutex =
    comicMutexes.computeIfAbsent(hash) { Mutex() }

  /**
   * Scans an imported SAF folder tree for images (as a single DIR comic) and nested
   * CBZ/CBR/ZIP/PDF chapter archives, grouping them by parent folder series name.
   */
  suspend fun scanDocumentTree(treeUri: Uri): List<LocalComicEntity> = withContext(Dispatchers.IO) {
    val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
    val results = mutableListOf<LocalComicEntity>()
    val rootSeries = root.name?.trim().orEmpty().ifEmpty { "Local Folder" }
    scanFolderRecursive(
      folder = root,
      seriesName = rootSeries,
      depth = 0,
      results = results,
    )
    results.sortedWith(compareBy(NaturalOrderComparator) { it.title })
  }

  private fun scanFolderRecursive(
    folder: DocumentFile,
    seriesName: String,
    depth: Int,
    results: MutableList<LocalComicEntity>,
  ) {
    if (depth > 3) return
    val children = folder.listFiles()
    val directImages = children
      .filter { it.isFile && isImageFilename(it.name) }
      .sortedWith(compareBy(NaturalOrderComparator.PageNameComparator) { it.name.orEmpty() })

    if (directImages.isNotEmpty()) {
      val title = folder.name?.trim().orEmpty().ifEmpty { seriesName }
      val coverPath = generateCoverFromUri(
        key = folder.uri.toString(),
        imageUri = directImages.first().uri,
      )
      results += LocalComicEntity(
        title = title,
        uriString = folder.uri.toString(),
        format = "DIR",
        seriesName = seriesName,
        coverPath = coverPath,
        totalPages = directImages.size,
      )
    }

    children
      .filter { it.isFile && detectArchiveFormat(it.name.orEmpty()) != null }
      .sortedWith(compareBy(NaturalOrderComparator) { it.name.orEmpty() })
      .forEach { fileDoc ->
        createEntityFromDocumentUri(
          uri = fileDoc.uri,
          fallbackName = fileDoc.name,
          seriesName = folder.name?.trim().orEmpty().ifEmpty { seriesName },
        )?.let { results += it }
      }

    children
      .filter { it.isDirectory }
      .sortedWith(compareBy(NaturalOrderComparator) { it.name.orEmpty() })
      .forEach { subDir ->
        scanFolderRecursive(
          folder = subDir,
          seriesName = subDir.name?.trim().orEmpty().ifEmpty { seriesName },
          depth = depth + 1,
          results = results,
        )
      }
  }

  /**
   * Builds a LocalComicEntity for an individually picked or ACTION_VIEW-opened file URI.
   */
  suspend fun importSingleFile(uri: Uri): LocalComicEntity? = withContext(Dispatchers.IO) {
    createEntityFromDocumentUri(uri = uri, fallbackName = null, seriesName = "Imported")
  }

  /**
   * Imports or refreshes a durable translated .cbz file received from KomaTL, clearing any
   * stale cached archive copy and cover thumbnail so updated pages display immediately.
   */
  suspend fun importTranslatedArchiveFile(
    file: File,
    cleanTitle: String,
    seriesName: String,
  ): LocalComicEntity? = withContext(Dispatchers.IO) {
    if (!file.exists() || !file.isFile) return@withContext null
    val uri = Uri.fromFile(file)
    val uriString = uri.toString()
    val hash = sha1Hex(uriString)

    // Invalidate stale stable archive copy & cover when a chapter is re-imported from KomaTL
    if (hash !in activeArchiveHashes) {
      mutexFor(hash).withLock {
        runCatching { File(readerArchivesRoot, "$hash.cbz").delete() }
        runCatching { File(readerArchivesRoot, "$hash.cbz.tmp").delete() }
      }
    }
    runCatching { File(coversDir, "$hash.jpg").delete() }

    val (coverPath, pageCount) = extractZipCoverAndCount(uri)
    LocalComicEntity(
      title = cleanTitle.ifBlank { file.nameWithoutExtension.ifBlank { "Translated Chapter" } },
      uriString = uriString,
      format = "CBZ",
      seriesName = seriesName,
      coverPath = coverPath,
      totalPages = pageCount,
    )
  }

  private fun createEntityFromDocumentUri(
    uri: Uri,
    fallbackName: String?,
    seriesName: String,
  ): LocalComicEntity? {
    val displayName = fallbackName?.takeIf { it.isNotBlank() }
      ?: queryDisplayName(uri)
      ?: uri.lastPathSegment?.substringAfterLast("/")
      ?: "Untitled Comic"
    val format = detectArchiveFormat(displayName, context.contentResolver.getType(uri))
      ?: return null
    val cleanTitle = displayName.substringBeforeLast(".").ifBlank { displayName }

    val (coverPath, pageCount) = when (format) {
      "PDF" -> extractPdfCoverAndCount(uri)
      "CBZ", "ZIP" -> extractZipCoverAndCount(uri)
      "CBR" -> extractCbrCoverSafely(uri)
      else -> null to 0
    }

    return LocalComicEntity(
      title = cleanTitle,
      uriString = uri.toString(),
      format = format,
      seriesName = seriesName,
      coverPath = coverPath,
      totalPages = pageCount,
    )
  }

  /**
   * Opens any supported LocalComicEntity for zero-OOM, ENOENT-free random-access reading.
   */
  suspend fun openComic(comic: LocalComicEntity): ComicOpenResult = withContext(Dispatchers.IO) {
    cleanupLegacyCacheDirs()
    val uri = runCatching { Uri.parse(comic.uriString) }.getOrNull()
      ?: return@withContext ComicOpenResult.Error(
        title = "Invalid File Reference",
        message = "Could not parse the saved location for ${comic.title}.",
      )

    when (comic.format.uppercase(Locale.US)) {
      "DIR" -> openImageFolder(comic, uri)
      "CBZ", "ZIP" -> openZipArchive(comic, uri)
      "CBR" -> openRarArchive(comic, uri)
      "PDF" -> openPdfDocument(comic, uri)
      else -> ComicOpenResult.Error(
        title = "Unsupported Format",
        message = "Format '${comic.format}' is not supported. Supported formats: CBZ, CBR, ZIP, PDF, and image folders.",
      )
    }
  }

  private fun openImageFolder(comic: LocalComicEntity, uri: Uri): ComicOpenResult {
    if (uri.scheme.equals("file", ignoreCase = true)) {
      val dir = uri.path?.let { File(it) }?.takeIf { it.exists() && it.isDirectory }
        ?: return ComicOpenResult.Error(
          title = "Folder Not Found",
          message = "This folder could not be accessed. Please re-import it in the Local tab.",
        )
      val filePages = dir.listFiles()
        ?.filter { it.isFile && isImageFilename(it.name) }
        ?.sortedWith(compareBy(NaturalOrderComparator.PageNameComparator) { it.name })
        ?.map { ComicPageSource.FilePage(it) }
        .orEmpty()
      if (filePages.isEmpty()) {
        return ComicOpenResult.Error(
          title = "No Images Found",
          message = "This folder does not contain any .jpg, .png, or .webp pages.",
        )
      }
      return ComicOpenResult.Ready(ComicReaderSession(comic = comic, pages = filePages))
    }

    val doc = DocumentFile.fromTreeUri(context, uri)
      ?: return ComicOpenResult.Error(
        title = "Folder Permission Expired",
        message = "Please re-import this folder in the Local tab to restore access.",
      )

    val images = doc.listFiles()
      .filter { it.isFile && isImageFilename(it.name) }
      .sortedWith(compareBy(NaturalOrderComparator.PageNameComparator) { it.name.orEmpty() })
      .map { ComicPageSource.UriPage(it.uri) }

    if (images.isEmpty()) {
      return ComicOpenResult.Error(
        title = "No Images Found",
        message = "This folder does not contain any .jpg, .png, or .webp pages.",
      )
    }

    return ComicOpenResult.Ready(ComicReaderSession(comic = comic, pages = images))
  }

  /**
   * Copies a .cbz/.zip atomically into filesDir/reader_archives/<hash>.cbz (guarded by per-comic
   * Mutex), indexes all image entries directly via ZipFile sorted with NaturalOrderComparator,
   * and decodes pages on-demand without extracting individual JPGs to cacheDir.
   */
  private suspend fun openZipArchive(comic: LocalComicEntity, uri: Uri): ComicOpenResult {
    val hash = sha1Hex(comic.uriString)
    activeArchiveHashes.add(hash)
    return try {
      var archiveFile = ensureStableZipArchive(comic.uriString, uri, forceRecopy = false)
        ?: return ComicOpenResult.Error(
          title = "Cannot Open Archive",
          message = "The file may have been moved or storage permission expired. Try importing it again.",
        ).also { activeArchiveHashes.remove(hash) }

      var zipFile = runCatching { ZipFile(archiveFile) }.getOrNull()
      if (zipFile == null) {
        archiveFile = ensureStableZipArchive(comic.uriString, uri, forceRecopy = true)
          ?: return ComicOpenResult.Error(
            title = "Cannot Open Archive",
            message = "Unable to read ${comic.title}. Try importing it again.",
          ).also { activeArchiveHashes.remove(hash) }
        zipFile = ZipFile(archiveFile)
      }

      val sortedEntryNames = indexZipImageEntries(zipFile)
      if (sortedEntryNames.isEmpty()) {
        runCatching { zipFile.close() }
        activeArchiveHashes.remove(hash)
        return ComicOpenResult.Error(
          title = "No Pages Found",
          message = "No readable image pages (.jpg, .png, .webp) were found inside ${comic.title}.",
        )
      }

      archiveFile.setLastModified(System.currentTimeMillis())
      pruneReaderArchives(protectedHash = hash)

      val pages = sortedEntryNames.mapIndexed { index, entryName ->
        ComicPageSource.ZipEntryPage(pageIndex = index, entryName = entryName)
      }

      ComicOpenResult.Ready(
        ComicReaderSession(
          comic = comic,
          pages = pages,
          zipArchiveFile = archiveFile,
          initialZipFile = zipFile,
          ensureZipArchive = {
            runCatching {
              val current = File(readerArchivesRoot, "$hash.cbz")
              val needsRecopy = !current.exists() || current.length() == 0L || !isValidZipArchive(current)
              ensureStableZipArchive(comic.uriString, uri, forceRecopy = needsRecopy)
            }.getOrNull()
          },
          onSessionClosed = {
            activeArchiveHashes.remove(hash)
          },
        )
      )
    } catch (error: Exception) {
      activeArchiveHashes.remove(hash)
      ComicOpenResult.Error(
        title = "Archive Read Failed",
        message = error.message ?: "Unable to read ${comic.title}.",
      )
    }
  }

  private suspend fun ensureStableZipArchive(
    uriString: String,
    uri: Uri,
    forceRecopy: Boolean,
  ): File? {
    val hash = sha1Hex(uriString)
    return mutexFor(hash).withLock {
      val root = readerArchivesRoot
      val targetFile = File(root, "$hash.cbz")
      if (!forceRecopy && targetFile.exists() && targetFile.isFile && targetFile.length() > 0L) {
        targetFile.setLastModified(System.currentTimeMillis())
        return@withLock targetFile
      }

      val tmpFile = File(root, "$hash.cbz.tmp")
      try {
        if (tmpFile.exists()) tmpFile.delete()
        val inputStream = openUriInputStream(uri) ?: return@withLock null
        inputStream.use { input ->
          FileOutputStream(tmpFile).use { output ->
            input.copyTo(output, bufferSize = 32 * 1024)
            output.flush()
          }
        }
        if (!tmpFile.exists() || tmpFile.length() == 0L) {
          tmpFile.delete()
          return@withLock null
        }

        if (!tmpFile.renameTo(targetFile)) {
          if (targetFile.exists()) targetFile.delete()
          if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
          }
        }
        targetFile.setLastModified(System.currentTimeMillis())
        targetFile
      } catch (e: Exception) {
        tmpFile.delete()
        throw e
      }
    }
  }

  private fun isValidZipArchive(file: File): Boolean = runCatching {
    ZipFile(file).use { zf -> zf.size() > 0 }
  }.getOrDefault(false)

  /**
   * Atomically extracts .cbr archives into filesDir/reader_cbr/<hash>.tmp, writes a .complete
   * marker ONLY after 100% of entries finish extracting, and atomically renames to <hash>.
   * Never returns an incomplete folder and never prunes the currently open comic's folder.
   */
  private suspend fun openRarArchive(comic: LocalComicEntity, uri: Uri): ComicOpenResult {
    val hash = sha1Hex(comic.uriString)
    activeCbrHashes.add(hash)
    return mutexFor(hash).withLock {
      val finalDir = File(readerCbrRoot, hash)
      val completeMarker = File(finalDir, CBR_COMPLETE_MARKER)

      if (finalDir.isDirectory && completeMarker.isFile) {
        val existing = listCachedImageFiles(finalDir)
        if (existing.isNotEmpty()) {
          finalDir.setLastModified(System.currentTimeMillis())
          pruneCbrDirs(protectedHash = hash)
          return@withLock ComicOpenResult.Ready(
            ComicReaderSession(
              comic = comic,
              pages = existing.map { ComicPageSource.FilePage(it) },
              onSessionClosed = { activeCbrHashes.remove(hash) },
            )
          )
        }
      }

      // Never trust or return a folder without a valid .complete marker
      if (finalDir.exists()) {
        finalDir.deleteRecursively()
      }

      val tmpDir = File(readerCbrRoot, "$hash.tmp")
      val tempRar = File(readerCbrRoot, "$hash.cbr.tmp")
      try {
        tmpDir.deleteRecursively()
        tmpDir.mkdirs()
        val canonicalBase = tmpDir.canonicalPath + File.separator

        val inputStream = openUriInputStream(uri)
          ?: return@withLock ComicOpenResult.Error(
            title = "Cannot Open CBR",
            message = "Unable to open file stream for ${comic.title}. Try importing it again.",
          ).also {
            tmpDir.deleteRecursively()
            activeCbrHashes.remove(hash)
          }

        inputStream.use { input ->
          FileOutputStream(tempRar).use { output ->
            input.copyTo(output, bufferSize = 32 * 1024)
            output.flush()
          }
        }

        var extractedCount = 0
        Archive(tempRar).use { archive ->
          if (archive.isEncrypted) {
            tmpDir.deleteRecursively()
            activeCbrHashes.remove(hash)
            return@withLock ComicOpenResult.Error(
              title = "Password-Protected CBR",
              message = "This CBR archive is password-protected. Please unpack it into a folder or convert it to an unencrypted .cbz file.",
              isRar5Unsupported = true,
            )
          }

          val headers = archive.fileHeaders
            .filter { !it.isDirectory && isValidArchiveImageEntry(it.fileName) }
            .sortedWith(compareBy(NaturalOrderComparator.PageNameComparator) { it.fileName })

          for (header in headers) {
            if (extractedCount >= MAX_CBR_PAGES) break
            if (header.isEncrypted) {
              tmpDir.deleteRecursively()
              activeCbrHashes.remove(hash)
              return@withLock ComicOpenResult.Error(
                title = "Password-Protected CBR",
                message = "Encrypted CBR pages cannot be unpacked automatically. Please convert to .cbz or import an unpacked folder.",
                isRar5Unsupported = true,
              )
            }
            val safeName = sanitizeArchiveEntryName(header.fileName, extractedCount)
            val outFile = File(tmpDir, safeName)
            // Strict path traversal confinement check
            if (outFile.canonicalPath.startsWith(canonicalBase)) {
              FileOutputStream(outFile).use { fos ->
                archive.extractFile(header, fos)
                fos.flush()
              }
              extractedCount++
            }
          }
        }

        val extractedPages = listCachedImageFiles(tmpDir)
        if (extractedPages.isEmpty()) {
          tmpDir.deleteRecursively()
          activeCbrHashes.remove(hash)
          return@withLock ComicOpenResult.Error(
            title = "No Pages Found in CBR",
            message = "No image pages were found in ${comic.title}. If this file uses RAR5 compression, please convert it to .cbz or extract it into an image folder.",
            isRar5Unsupported = true,
          )
        }

        // Write .complete marker ONLY after 100% of entries finish extracting
        File(tmpDir, CBR_COMPLETE_MARKER).writeText("${extractedPages.size}\n")

        // Atomically rename <hash>.tmp -> <hash>
        if (finalDir.exists()) finalDir.deleteRecursively()
        if (!tmpDir.renameTo(finalDir)) {
          tmpDir.copyRecursively(finalDir, overwrite = true)
          tmpDir.deleteRecursively()
        }

        val finalPages = if (File(finalDir, CBR_COMPLETE_MARKER).isFile) {
          listCachedImageFiles(finalDir)
        } else {
          emptyList()
        }
        if (finalPages.isEmpty()) {
          finalDir.deleteRecursively()
          activeCbrHashes.remove(hash)
          return@withLock ComicOpenResult.Error(
            title = "Could Not Open CBR",
            message = "Extraction did not finalize cleanly for ${comic.title}. Please try again.",
          )
        }

        finalDir.setLastModified(System.currentTimeMillis())
        pruneCbrDirs(protectedHash = hash)

        ComicOpenResult.Ready(
          ComicReaderSession(
            comic = comic,
            pages = finalPages.map { ComicPageSource.FilePage(it) },
            onSessionClosed = { activeCbrHashes.remove(hash) },
          )
        )
      } catch (_: UnsupportedRarV5Exception) {
        tmpDir.deleteRecursively()
        activeCbrHashes.remove(hash)
        ComicOpenResult.Error(
          title = "RAR5 Archive Detected",
          message = "${comic.title} uses the newer RAR5 format, which cannot be extracted natively. Please convert it to .cbz or unpack it into a folder and import via Local -> Import Folder.",
          isRar5Unsupported = true,
        )
      } catch (e: Exception) {
        tmpDir.deleteRecursively()
        activeCbrHashes.remove(hash)
        val msg = e.message.orEmpty()
        val looksLikeRar5 = msg.contains("RAR5", ignoreCase = true) ||
          msg.contains("v5", ignoreCase = true) ||
          msg.contains("not rar", ignoreCase = true)
        ComicOpenResult.Error(
          title = if (looksLikeRar5) "RAR5 / Unsupported CBR" else "Could Not Open CBR",
          message = if (looksLikeRar5) {
            "This archive appears to use RAR5 or an unsupported variant. Convert it to .cbz or unpack into a local folder to read seamlessly."
          } else {
            msg.ifBlank { "Unable to extract ${comic.title}. Try converting it to .cbz or importing an unpacked folder." }
          },
          isRar5Unsupported = looksLikeRar5,
        )
      } finally {
        tempRar.delete()
      }
    }
  }

  private fun openPdfDocument(comic: LocalComicEntity, uri: Uri): ComicOpenResult {
    val hash = sha1Hex(comic.uriString)
    activePdfHashes.add(hash)
    return runCatching {
      val pfd = context.contentResolver.openFileDescriptor(uri, "r")
        ?: return ComicOpenResult.Error(
          title = "Cannot Open PDF",
          message = "The PDF file could not be accessed. Please re-import it from Local.",
        ).also { activePdfHashes.remove(hash) }
      val renderer = PdfRenderer(pfd)
      val count = renderer.pageCount
      if (count <= 0) {
        renderer.close()
        pfd.close()
        activePdfHashes.remove(hash)
        return ComicOpenResult.Error(
          title = "Empty PDF",
          message = "${comic.title} has no pages.",
        )
      }
      val pdfCacheDir = File(readerPdfCacheRoot, hash).apply {
        mkdirs()
        setLastModified(System.currentTimeMillis())
      }
      prunePdfCacheDirs(protectedHash = hash)
      val pages = (0 until count).map { ComicPageSource.PdfPage(it) }
      ComicOpenResult.Ready(
        ComicReaderSession(
          comic = comic,
          pages = pages,
          pdfRenderer = renderer,
          pdfPfd = pfd,
          pdfCacheDir = pdfCacheDir,
          onSessionClosed = { activePdfHashes.remove(hash) },
        )
      )
    }.getOrElse { error ->
      activePdfHashes.remove(hash)
      ComicOpenResult.Error(
        title = "PDF Read Error",
        message = error.message ?: "Unable to render ${comic.title}. The file may be encrypted or damaged.",
      )
    }
  }

  private fun extractPdfCoverAndCount(uri: Uri): Pair<String?, Int> = runCatching {
    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        val count = renderer.pageCount
        if (count <= 0) return@use null to 0
        val coverFile = File(coversDir, "${sha1Hex(uri.toString())}.jpg")
        if (!coverFile.exists()) {
          renderer.openPage(0).use { page ->
            val targetW = 360
            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW)
              .toInt().coerceIn(240, 640)
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            try {
              Canvas(bitmap).drawColor(Color.WHITE)
              page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              FileOutputStream(coverFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
              }
            } finally {
              bitmap.recycle()
            }
          }
        }
        coverFile.absolutePath to count
      }
    } ?: (null to 0)
  }.getOrDefault(null to 0)

  private fun extractZipCoverAndCount(uri: Uri): Pair<String?, Int> = runCatching {
    val coverFile = File(coversDir, "${sha1Hex(uri.toString())}.jpg")

    // Fast random-access path when reading a direct file:// URI
    if (uri.scheme.equals("file", ignoreCase = true)) {
      val localFile = uri.path?.let { File(it) }?.takeIf { it.exists() && it.isFile }
      if (localFile != null) {
        ZipFile(localFile).use { zf ->
          val sorted = indexZipImageEntries(zf)
          if (sorted.isNotEmpty() && !coverFile.exists()) {
            val firstEntry = zf.getEntry(sorted.first())
            if (firstEntry != null) {
              val coverBytes = zf.getInputStream(firstEntry).use { it.readBytes() }
              saveDownsampledCover(coverBytes, coverFile)
            }
          }
          return@runCatching coverFile.takeIf { it.exists() }?.absolutePath to sorted.size
        }
      }
    }

    var pageCount = 0
    var firstCoverBytes: ByteArray? = null
    var firstEntryName: String? = null

    openUriInputStream(uri)?.use { raw ->
      ZipInputStream(raw.buffered()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          val name = entry.name
          if (!entry.isDirectory && isValidArchiveImageEntry(name)) {
            pageCount++
            if (!coverFile.exists() &&
              (firstEntryName == null || NaturalOrderComparator.PageNameComparator.compare(name, firstEntryName) < 0)
            ) {
              firstEntryName = name
              firstCoverBytes = zis.readBytes()
            }
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
    }

    if (!coverFile.exists() && firstCoverBytes != null) {
      saveDownsampledCover(firstCoverBytes!!, coverFile)
    }
    coverFile.takeIf { it.exists() }?.absolutePath to pageCount
  }.getOrDefault(null to 0)

  private fun extractCbrCoverSafely(uri: Uri): Pair<String?, Int> {
    val hash = sha1Hex(uri.toString())
    val coverFile = File(coversDir, "$hash.jpg")
    val tempRar = File(coversDir, "cover_tmp_$hash.cbr")
    return try {
      openUriInputStream(uri)?.use { input ->
        FileOutputStream(tempRar).use { output -> input.copyTo(output) }
      } ?: return null to 0

      Archive(tempRar).use { archive ->
        if (archive.isEncrypted) return null to 0
        val imageHeaders = archive.fileHeaders
          .filter { !it.isDirectory && isValidArchiveImageEntry(it.fileName) }
          .sortedWith(compareBy(NaturalOrderComparator.PageNameComparator) { it.fileName })
        if (imageHeaders.isEmpty()) return null to 0

        if (!coverFile.exists()) {
          val rawCover = File(coversDir, "raw_cover_$hash")
          try {
            FileOutputStream(rawCover).use { fos ->
              archive.extractFile(imageHeaders.first(), fos)
            }
            saveDownsampledCover(rawCover.readBytes(), coverFile)
          } finally {
            rawCover.delete()
          }
        }
        coverFile.takeIf { it.exists() }?.absolutePath to imageHeaders.size
      }
    } catch (_: Throwable) {
      null to 0
    } finally {
      tempRar.delete()
    }
  }

  private fun generateCoverFromUri(key: String, imageUri: Uri): String? = runCatching {
    val coverFile = File(coversDir, "${sha1Hex(key)}.jpg")
    if (coverFile.exists()) return@runCatching coverFile.absolutePath
    context.contentResolver.openInputStream(imageUri)?.use { input ->
      saveDownsampledCover(input.readBytes(), coverFile)
    }
    coverFile.takeIf { it.exists() }?.absolutePath
  }.getOrNull()

  private fun saveDownsampledCover(bytes: ByteArray, destination: File) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 420) {
      sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return
    try {
      FileOutputStream(destination).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
      }
    } finally {
      bitmap.recycle()
    }
  }

  /**
   * Keeps the 3 most recently opened .cbz/.zip archives in filesDir/reader_archives/
   * and NEVER deletes the currently active archive or in-progress .tmp files.
   */
  private fun pruneReaderArchives(protectedHash: String) {
    val files = readerArchivesRoot.listFiles()
      ?.filter { it.isFile && it.name.endsWith(".cbz") }
      ?: return
    if (files.size <= MAX_STORED_ARCHIVES) return
    files.sortedByDescending { it.lastModified() }
      .drop(MAX_STORED_ARCHIVES)
      .forEach { candidate ->
        val candidateHash = candidate.name.removeSuffix(".cbz")
        if (candidateHash != protectedHash && candidateHash !in activeArchiveHashes) {
          runCatching { candidate.delete() }
        }
      }
  }

  /**
   * Keeps the 3 most recently opened .cbr folders in filesDir/reader_cbr/
   * and NEVER prunes the currently active comic folder or in-progress .tmp folders.
   */
  private fun pruneCbrDirs(protectedHash: String) {
    val dirs = readerCbrRoot.listFiles()
      ?.filter { it.isDirectory && !it.name.endsWith(".tmp") }
      ?: return
    if (dirs.size <= MAX_STORED_CBR_DIRS) return
    dirs.sortedByDescending { it.lastModified() }
      .drop(MAX_STORED_CBR_DIRS)
      .forEach { candidate ->
        if (candidate.name != protectedHash && candidate.name !in activeCbrHashes) {
          runCatching { candidate.deleteRecursively() }
        }
      }
  }

  private fun prunePdfCacheDirs(protectedHash: String) {
    val dirs = readerPdfCacheRoot.listFiles()?.filter { it.isDirectory } ?: return
    if (dirs.size <= MAX_STORED_ARCHIVES) return
    dirs.sortedByDescending { it.lastModified() }
      .drop(MAX_STORED_ARCHIVES)
      .forEach { candidate ->
        if (candidate.name != protectedHash && candidate.name !in activePdfHashes) {
          runCatching { candidate.deleteRecursively() }
        }
      }
  }

  /**
   * Removes legacy extracted-JPG cache directories from prior versions to free storage.
   */
  private fun cleanupLegacyCacheDirs() {
    runCatching {
      val legacyV1 = File(context.cacheDir, "reader_cache")
      if (legacyV1.exists()) legacyV1.deleteRecursively()
      val legacyV2 = File(context.cacheDir, "reader_cache_v2")
      if (legacyV2.exists()) legacyV2.deleteRecursively()
    }
  }

  private fun openUriInputStream(uri: Uri): InputStream? =
    if (uri.scheme.equals("file", ignoreCase = true)) {
      uri.path?.let { File(it).takeIf { f -> f.exists() && f.isFile }?.inputStream() }
    } else {
      context.contentResolver.openInputStream(uri)
    }

  private fun listCachedImageFiles(dir: File): List<File> =
    dir.listFiles()
      ?.filter { it.isFile && isImageFilename(it.name) }
      ?.sortedWith(compareBy(NaturalOrderComparator.PageNameComparator) { it.name })
      .orEmpty()

  private fun queryDisplayName(uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
      }
  }.getOrNull()

  private fun sanitizeArchiveEntryName(entryName: String, index: Int): String {
    val leaf = entryName.replace('\\', '/').substringAfterLast('/')
    val ext = leaf.substringAfterLast('.', "jpg").lowercase(Locale.US)
      .takeIf { it in IMAGE_EXTENSIONS } ?: "jpg"
    val safeStem = leaf.substringBeforeLast('.')
      .replace(Regex("[^A-Za-z0-9._-]"), "_")
      .take(48)
      .ifBlank { "page" }
    return "${String.format(Locale.US, "%05d", index)}_${safeStem}.$ext"
  }

  private fun sha1Hex(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
    return bytes.joinToString("") { "%02x".format(it) }.take(24)
  }

  companion object {
    private const val MAX_STORED_ARCHIVES = 3
    private const val MAX_STORED_CBR_DIRS = 3
    private const val MAX_CBR_PAGES = 5000
    private const val CBR_COMPLETE_MARKER = ".complete"
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

    fun indexZipImageEntries(zipFile: ZipFile): List<String> {
      val names = ArrayList<String>()
      val entries = zipFile.entries()
      while (entries.hasMoreElements()) {
        val entry = entries.nextElement()
        val name = entry.name
        if (!entry.isDirectory && isValidArchiveImageEntry(name)) {
          names.add(name)
        }
      }
      names.sortWith(NaturalOrderComparator.PageNameComparator)
      return names
    }

    fun isValidArchiveImageEntry(name: String?): Boolean {
      if (name.isNullOrBlank()) return false
      val normalized = name.replace('\\', '/')
      val segments = normalized.split('/')
      if (segments.any { seg -> seg.equals("__MACOSX", ignoreCase = true) || seg.startsWith(".") }) {
        return false
      }
      return isImageFilename(normalized)
    }

    fun isImageFilename(name: String?): Boolean {
      if (name.isNullOrBlank()) return false
      val leaf = name.replace('\\', '/').substringAfterLast('/')
      if (leaf.startsWith("._") || leaf.startsWith(".")) return false
      val ext = leaf.substringAfterLast('.', "").lowercase(Locale.US)
      return ext in IMAGE_EXTENSIONS
    }

    fun detectArchiveFormat(fileName: String, mimeType: String? = null): String? {
      val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
      return when (ext) {
        "cbz" -> "CBZ"
        "cbr" -> "CBR"
        "zip" -> "ZIP"
        "pdf" -> "PDF"
        else -> when (mimeType?.lowercase(Locale.US)) {
          "application/pdf" -> "PDF"
          "application/x-cbz", "application/vnd.comicbook+zip" -> "CBZ"
          "application/zip" -> "ZIP"
          "application/x-cbr", "application/vnd.comicbook-rar",
          "application/x-rar-compressed", "application/vnd.rar" -> "CBR"
          else -> null
        }
      }
    }
  }
}
