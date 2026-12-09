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
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.LocalComicEntity
import com.github.junrar.Archive
import com.github.junrar.exception.UnsupportedRarV5Exception
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ComicPageSource {
  data class FilePage(val file: File) : ComicPageSource
  data class UriPage(val uri: Uri) : ComicPageSource
  data class PdfPage(val pageIndex: Int) : ComicPageSource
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
 * Active open comic session with proper resource cleanup (especially PdfRenderer).
 */
class ComicReaderSession(
  val comic: LocalComicEntity,
  val pages: List<ComicPageSource>,
  private val pdfRenderer: PdfRenderer? = null,
  private val pdfPfd: ParcelFileDescriptor? = null,
  private val pdfCacheDir: File? = null,
) : AutoCloseable {

  private val pdfMutex = Mutex()
  val pageCount: Int get() = pages.size

  /**
   * Lazily renders a PDF page at crisp 2.5x–3.0x DPI scale (capped cleanly at 2400px max width)
   * onto a white ARGB_8888 bitmap on Dispatchers.IO.
   */
  suspend fun renderPdfPageToFile(
    pageIndex: Int,
    maxWidthPx: Int = ReaderImagePipeline.PDF_MAX_WIDTH_PX,
  ): File? =
    withContext(Dispatchers.IO) {
      val renderer = pdfRenderer ?: return@withContext null
      val dir = pdfCacheDir ?: return@withContext null
      if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null

      val targetFile = File(dir, "pdf_hd_page_${String.format(Locale.US, "%05d", pageIndex)}.jpg")
      if (targetFile.exists() && targetFile.length() > 0L) {
        return@withContext targetFile
      }

      pdfMutex.withLock {
        if (targetFile.exists() && targetFile.length() > 0L) {
          return@withLock targetFile
        }
        runCatching {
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
              FileOutputStream(targetFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
              }
            } finally {
              bitmap.recycle()
            }
          }
          targetFile
        }.getOrNull()
      }
    }

  /**
   * Returns aspect ratio (width / height) of a PDF page without rendering a bitmap.
   */
  suspend fun getPdfPageAspectRatio(pageIndex: Int): Float? = withContext(Dispatchers.IO) {
    val renderer = pdfRenderer ?: return@withContext null
    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null
    pdfMutex.withLock {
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
    runCatching { pdfRenderer?.close() }
    runCatching { pdfPfd?.close() }
  }
}

class ComicReaderEngine(private val context: Context) {

  private val readerCacheRoot: File
    get() = File(context.cacheDir, "reader_cache").apply { mkdirs() }

  private val coversDir: File
    get() = File(context.cacheDir, "covers").apply { mkdirs() }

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
      .sortedWith(compareBy(NaturalOrderComparator) { it.name.orEmpty() })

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
   * stale extracted page cache and cover thumbnail so updated pages display immediately.
   */
  suspend fun importTranslatedArchiveFile(
    file: File,
    cleanTitle: String,
    seriesName: String,
  ): LocalComicEntity? = withContext(Dispatchers.IO) {
    if (!file.exists() || !file.isFile) return@withContext null
    val uri = Uri.fromFile(file)
    val uriString = uri.toString()

    // Invalidate stale extracted pages & cover when a chapter is re-imported from KomaTL
    runCatching { cacheDirFor(uriString).deleteRecursively() }
    runCatching { File(coversDir, "${sha1Hex(uriString)}.jpg").delete() }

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
   * Opens any supported LocalComicEntity for zero-OOM random-access reading.
   */
  suspend fun openComic(comic: LocalComicEntity): ComicOpenResult = withContext(Dispatchers.IO) {
    pruneLruCache()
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
    val doc = DocumentFile.fromTreeUri(context, uri)
      ?: return ComicOpenResult.Error(
        title = "Folder Permission Expired",
        message = "Please re-import this folder in the Local tab to restore access.",
      )

    val images = doc.listFiles()
      .filter { it.isFile && isImageFilename(it.name) }
      .sortedWith(compareBy(NaturalOrderComparator) { it.name.orEmpty() })
      .map { ComicPageSource.UriPage(it.uri) }

    if (images.isEmpty()) {
      return ComicOpenResult.Error(
        title = "No Images Found",
        message = "This folder does not contain any .jpg, .png, or .webp pages.",
      )
    }

    return ComicOpenResult.Ready(ComicReaderSession(comic = comic, pages = images))
  }

  private fun openZipArchive(comic: LocalComicEntity, uri: Uri): ComicOpenResult {
    val archiveDir = cacheDirFor(comic.uriString)
    val existing = listCachedImageFiles(archiveDir)
    if (existing.isNotEmpty()) {
      archiveDir.setLastModified(System.currentTimeMillis())
      return ComicOpenResult.Ready(
        ComicReaderSession(comic = comic, pages = existing.map { ComicPageSource.FilePage(it) })
      )
    }

    return runCatching {
      archiveDir.mkdirs()
      val canonicalBase = archiveDir.canonicalPath + File.separator
      val inputStream = openUriInputStream(uri)
        ?: return ComicOpenResult.Error(
          title = "Cannot Open Archive",
          message = "The file may have been moved or storage permission expired. Try importing it again.",
        )

      var extractedCount = 0
      inputStream.use { raw ->
        ZipInputStream(raw.buffered()).use { zis ->
          var entry = zis.nextEntry
          while (entry != null && extractedCount < MAX_ARCHIVE_PAGES) {
            val entryName = entry.name
            if (!entry.isDirectory && isImageFilename(entryName) && !entryName.contains("__MACOSX")) {
              val safeName = sanitizeArchiveEntryName(entryName, extractedCount)
              val outFile = File(archiveDir, safeName)
              // Strict Zip Slip confinement check
              if (outFile.canonicalPath.startsWith(canonicalBase)) {
                FileOutputStream(outFile).use { fos ->
                  zis.copyTo(fos, bufferSize = 8192)
                }
                extractedCount++
              }
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      }

      val pages = listCachedImageFiles(archiveDir)
      if (pages.isEmpty()) {
        ComicOpenResult.Error(
          title = "No Pages Found",
          message = "No readable image pages (.jpg, .png, .webp) were found inside ${comic.title}.",
        )
      } else {
        archiveDir.setLastModified(System.currentTimeMillis())
        ComicOpenResult.Ready(
          ComicReaderSession(comic = comic, pages = pages.map { ComicPageSource.FilePage(it) })
        )
      }
    }.getOrElse { error ->
      ComicOpenResult.Error(
        title = "Archive Read Failed",
        message = error.message ?: "Unable to read ${comic.title}.",
      )
    }
  }

  private fun openRarArchive(comic: LocalComicEntity, uri: Uri): ComicOpenResult {
    val archiveDir = cacheDirFor(comic.uriString)
    val existing = listCachedImageFiles(archiveDir)
    if (existing.isNotEmpty()) {
      archiveDir.setLastModified(System.currentTimeMillis())
      return ComicOpenResult.Ready(
        ComicReaderSession(comic = comic, pages = existing.map { ComicPageSource.FilePage(it) })
      )
    }

    val tempRar = File(readerCacheRoot, "tmp_${sha1Hex(comic.uriString)}.cbr")
    return try {
      archiveDir.mkdirs()
      val canonicalBase = archiveDir.canonicalPath + File.separator
      val inputStream = context.contentResolver.openInputStream(uri)
        ?: return ComicOpenResult.Error(
          title = "Cannot Open CBR",
          message = "Unable to open file stream for ${comic.title}. Try importing it again.",
        )

      inputStream.use { input ->
        FileOutputStream(tempRar).use { output -> input.copyTo(output) }
      }

      var extractedCount = 0
      Archive(tempRar).use { archive ->
        if (archive.isEncrypted) {
          return ComicOpenResult.Error(
            title = "Password-Protected CBR",
            message = "This CBR archive is password-protected. Please unpack it into a folder or convert it to an unencrypted .cbz file.",
            isRar5Unsupported = true,
          )
        }
        val headers = archive.fileHeaders
          .filter { !it.isDirectory && isImageFilename(it.fileName) }
          .sortedWith(compareBy(NaturalOrderComparator) { it.fileName })

        for (header in headers) {
          if (extractedCount >= MAX_ARCHIVE_PAGES) break
          if (header.isEncrypted) {
            return ComicOpenResult.Error(
              title = "Password-Protected CBR",
              message = "Encrypted CBR pages cannot be unpacked automatically. Please convert to .cbz or import an unpacked folder.",
              isRar5Unsupported = true,
            )
          }
          val safeName = sanitizeArchiveEntryName(header.fileName, extractedCount)
          val outFile = File(archiveDir, safeName)
          // Strict path traversal confinement check
          if (outFile.canonicalPath.startsWith(canonicalBase)) {
            FileOutputStream(outFile).use { fos ->
              archive.extractFile(header, fos)
            }
            extractedCount++
          }
        }
      }

      val pages = listCachedImageFiles(archiveDir)
      if (pages.isEmpty()) {
        ComicOpenResult.Error(
          title = "No Pages Found in CBR",
          message = "No image pages were found in ${comic.title}. If this file uses RAR5 compression, please convert it to .cbz or extract it into an image folder.",
          isRar5Unsupported = true,
        )
      } else {
        archiveDir.setLastModified(System.currentTimeMillis())
        ComicOpenResult.Ready(
          ComicReaderSession(comic = comic, pages = pages.map { ComicPageSource.FilePage(it) })
        )
      }
    } catch (_: UnsupportedRarV5Exception) {
      ComicOpenResult.Error(
        title = "RAR5 Archive Detected",
        message = "${comic.title} uses the newer RAR5 format, which cannot be extracted natively. Please convert it to .cbz or unpack it into a folder and import via Local -> Import Folder.",
        isRar5Unsupported = true,
      )
    } catch (e: Exception) {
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

  private fun openPdfDocument(comic: LocalComicEntity, uri: Uri): ComicOpenResult {
    return runCatching {
      val pfd = context.contentResolver.openFileDescriptor(uri, "r")
        ?: return ComicOpenResult.Error(
          title = "Cannot Open PDF",
          message = "The PDF file could not be accessed. Please re-import it from Local.",
        )
      val renderer = PdfRenderer(pfd)
      val count = renderer.pageCount
      if (count <= 0) {
        renderer.close()
        pfd.close()
        return ComicOpenResult.Error(
          title = "Empty PDF",
          message = "${comic.title} has no pages.",
        )
      }
      val pdfCacheDir = cacheDirFor(comic.uriString).apply {
        mkdirs()
        setLastModified(System.currentTimeMillis())
      }
      val pages = (0 until count).map { ComicPageSource.PdfPage(it) }
      ComicOpenResult.Ready(
        ComicReaderSession(
          comic = comic,
          pages = pages,
          pdfRenderer = renderer,
          pdfPfd = pfd,
          pdfCacheDir = pdfCacheDir,
        )
      )
    }.getOrElse { error ->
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
    var pageCount = 0
    var firstCoverBytes: ByteArray? = null
    var firstEntryName: String? = null

    openUriInputStream(uri)?.use { raw ->
      ZipInputStream(raw.buffered()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          val name = entry.name
          if (!entry.isDirectory && isImageFilename(name) && !name.contains("__MACOSX")) {
            pageCount++
            if (!coverFile.exists() &&
              (firstEntryName == null || NaturalOrderComparator.compare(name, firstEntryName) < 0)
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
    val coverFile = File(coversDir, "${sha1Hex(uri.toString())}.jpg")
    val tempRar = File(readerCacheRoot, "cover_tmp_${sha1Hex(uri.toString())}.cbr")
    return try {
      context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(tempRar).use { output -> input.copyTo(output) }
      } ?: return null to 0

      Archive(tempRar).use { archive ->
        if (archive.isEncrypted) return null to 0
        val imageHeaders = archive.fileHeaders
          .filter { !it.isDirectory && isImageFilename(it.fileName) }
          .sortedWith(compareBy(NaturalOrderComparator) { it.fileName })
        if (imageHeaders.isEmpty()) return null to 0

        if (!coverFile.exists()) {
          val rawCover = File(readerCacheRoot, "raw_cover_${sha1Hex(uri.toString())}")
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
   * LRU pruning: keeps the 5 most recently opened archives under cacheDir/reader_cache/.
   */
  private fun pruneLruCache() {
    val dirs = readerCacheRoot.listFiles()?.filter { it.isDirectory } ?: return
    if (dirs.size <= MAX_CACHED_ARCHIVES) return
    dirs.sortedByDescending { it.lastModified() }
      .drop(MAX_CACHED_ARCHIVES)
      .forEach { it.deleteRecursively() }
  }

  private fun openUriInputStream(uri: Uri): InputStream? =
    if (uri.scheme.equals("file", ignoreCase = true)) {
      uri.path?.let { File(it).takeIf { f -> f.exists() && f.isFile }?.inputStream() }
    } else {
      context.contentResolver.openInputStream(uri)
    }

  private fun cacheDirFor(key: String): File = File(readerCacheRoot, sha1Hex(key))

  private fun listCachedImageFiles(dir: File): List<File> =
    dir.listFiles()
      ?.filter { it.isFile && isImageFilename(it.name) }
      ?.sortedWith(compareBy(NaturalOrderComparator) { it.name })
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
    private const val MAX_CACHED_ARCHIVES = 5
    private const val MAX_ARCHIVE_PAGES = 1500
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    fun isImageFilename(name: String?): Boolean {
      if (name.isNullOrBlank()) return false
      val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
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
