package com.example.data.service

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.LocalComicEntity
import com.example.data.reader.ComicReaderEngine
import com.example.data.reader.NaturalOrderComparator
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class KomaTlHandoffPayload(
  val contentUri: Uri,
  val chapterTitle: String,
  val file: File,
)

/**
 * 2-way integration bridge between KomaVault (com.rahuldebnath.komavault)
 * and KomaTL (com.rahuldebnath.komatl).
 */
object KomaTlBridge {

  const val KOMATL_PACKAGE = "com.rahuldebnath.komatl"
  const val ACTION_IMPORT_FOR_TRANSLATION = "com.rahuldebnath.komatl.ACTION_IMPORT_FOR_TRANSLATION"
  const val EXTRA_CHAPTER_TITLE = "chapter_title"
  const val HANDOFF_CACHE_DIR = "komatl_handoff"
  const val TRANSLATED_FILES_DIR = "komatl_translated"
  const val TRANSLATED_SERIES_TAG = "Translated (KomaTL)"

  private const val MAX_HANDOFF_CACHE_FILES = 4

  /**
   * Prepares a chapter for handoff to KomaTL and returns a FileProvider content:// URI:
   * - If the comic is already a local file inside filesDir or cacheDir, serves it directly via FileProvider.
   * - If the comic is a SAF .cbz/.zip/.cbr/.pdf URI, copies it cleanly into cacheDir/komatl_handoff/.
   * - If the comic is an image folder (DIR), packs its naturally-sorted images into a temporary .cbz in cacheDir/komatl_handoff/.
   */
  suspend fun prepareChapterForTranslation(
    context: Context,
    comic: LocalComicEntity,
  ): Result<KomaTlHandoffPayload> = withContext(Dispatchers.IO) {
    runCatching {
      val sourceUri = Uri.parse(comic.uriString)
      val format = comic.format.uppercase(Locale.US)
      val cleanTitle = comic.title.trim().ifBlank { "Chapter" }

      // Fast path: if comic already points to an app-owned file inside filesDir or cacheDir
      if (sourceUri.scheme.equals("file", ignoreCase = true) && format != "DIR") {
        val localFile = sourceUri.path?.let { File(it) }
        if (localFile != null && localFile.exists() && localFile.isFile && isWithinAppStorage(context, localFile)) {
          val contentUri = fileProviderUriFor(context, localFile)
          return@runCatching KomaTlHandoffPayload(
            contentUri = contentUri,
            chapterTitle = cleanTitle,
            file = localFile,
          )
        }
      }

      val handoffDir = File(context.cacheDir, HANDOFF_CACHE_DIR).apply { mkdirs() }
      pruneHandoffCache(handoffDir)

      val safeStem = sanitizeFileStem(cleanTitle)
      val suffix = shortHash(comic.uriString)

      val handoffFile = if (format == "DIR") {
        val targetCbz = File(handoffDir, "${safeStem}_$suffix.cbz")
        packFolderImagesToCbz(context = context, folderUri = sourceUri, destination = targetCbz)
        targetCbz
      } else {
        val ext = extensionForFormat(format)
        val targetFile = File(handoffDir, "${safeStem}_$suffix.$ext")
        copyUriToFile(context = context, sourceUri = sourceUri, destination = targetFile)
        targetFile
      }

      if (!handoffFile.exists() || handoffFile.length() <= 0L) {
        throw IOException("Could not prepare chapter file for KomaTL.")
      }

      val contentUri = fileProviderUriFor(context, handoffFile)
      KomaTlHandoffPayload(
        contentUri = contentUri,
        chapterTitle = cleanTitle,
        file = handoffFile,
      )
    }
  }

  /**
   * Builds the explicit KomaTL import intent matching the 2-way handoff contract.
   */
  fun buildImportIntent(contentUri: Uri, chapterTitle: String): Intent {
    return Intent(ACTION_IMPORT_FOR_TRANSLATION).apply {
      setPackage(KOMATL_PACKAGE)
      setDataAndType(contentUri, "application/zip")
      putExtra(Intent.EXTRA_STREAM, contentUri)
      putExtra(EXTRA_CHAPTER_TITLE, chapterTitle)
      clipData = ClipData.newRawUri(chapterTitle, contentUri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  /**
   * Grants explicit read URI permission to KomaTL and starts the import intent.
   */
  fun launchKomaTlImport(context: Context, payload: KomaTlHandoffPayload) {
    runCatching {
      context.grantUriPermission(
        KOMATL_PACKAGE,
        payload.contentUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
    val intent = buildImportIntent(payload.contentUri, payload.chapterTitle)
    context.startActivity(intent)
  }

  /**
   * Copies an incoming translated .cbz/.zip (e.g., from KomaTL's temporary FileProvider URI)
   * into durable app storage (`filesDir/komatl_translated/`) with a deterministic filename
   * derived from the chapter title so re-imports update cleanly without creating duplicates.
   */
  suspend fun persistIncomingTranslatedArchive(
    context: Context,
    sourceUri: Uri,
    titleHint: String?,
  ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
    runCatching {
      val displayName = titleHint?.trim()?.takeIf { it.isNotBlank() }
        ?: queryDisplayName(context, sourceUri)
        ?: sourceUri.lastPathSegment?.substringAfterLast("/")
        ?: "Translated Chapter"
      val cleanTitle = displayName
        .substringBeforeLast(".")
        .ifBlank { displayName }
        .trim()

      val destDir = File(context.filesDir, TRANSLATED_FILES_DIR).apply { mkdirs() }
      val deterministicName = buildDeterministicTranslatedFilename(cleanTitle)
      val destFile = File(destDir, deterministicName)
      val tempFile = File(destDir, "$deterministicName.tmp")

      try {
        copyUriToFile(context = context, sourceUri = sourceUri, destination = tempFile)
        if (!tempFile.exists() || tempFile.length() <= 0L) {
          throw IOException("Received empty archive from KomaTL.")
        }
        if (destFile.exists()) destFile.delete()
        if (!tempFile.renameTo(destFile)) {
          tempFile.copyTo(destFile, overwrite = true)
          tempFile.delete()
        }
      } finally {
        if (tempFile.exists()) tempFile.delete()
      }

      destFile to cleanTitle
    }
  }

  /**
   * Returns true if an incoming Intent URI appears to originate from KomaTL or a temporary
   * FileProvider/share stream that should be durably copied into KomaVault's library.
   */
  fun isKomaTlOrTemporaryUri(
    uri: Uri,
    action: String?,
    referrerPackage: String?,
    titleExtra: String?,
  ): Boolean {
    if (action == Intent.ACTION_SEND) return true
    if (referrerPackage?.equals(KOMATL_PACKAGE, ignoreCase = true) == true) return true
    val authority = uri.authority.orEmpty().lowercase(Locale.US)
    if (authority.contains("komatl") || authority.endsWith(".fileprovider")) return true
    if (!titleExtra.isNullOrBlank()) return true
    return false
  }

  fun buildDeterministicTranslatedFilename(cleanTitle: String): String {
    val safeStem = sanitizeFileStem(cleanTitle).lowercase(Locale.US)
    val hash = shortHash(cleanTitle.lowercase(Locale.US))
    return "komatl_${safeStem}_$hash.cbz"
  }

  fun sanitizeFileStem(raw: String): String =
    raw.trim()
      .replace(Regex("[^A-Za-z0-9._-]+"), "_")
      .trim('_')
      .take(48)
      .ifBlank { "chapter" }

  private fun extensionForFormat(format: String): String = when (format.uppercase(Locale.US)) {
    "CBZ" -> "cbz"
    "ZIP" -> "zip"
    "CBR" -> "cbr"
    "PDF" -> "pdf"
    else -> "cbz"
  }

  private fun fileProviderUriFor(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

  private fun isWithinAppStorage(context: Context, file: File): Boolean {
    val canonicalPath = runCatching { file.canonicalPath }.getOrNull() ?: return false
    val filesBase = runCatching { context.filesDir.canonicalPath + File.separator }.getOrNull()
    val cacheBase = runCatching { context.cacheDir.canonicalPath + File.separator }.getOrNull()
    return (filesBase != null && canonicalPath.startsWith(filesBase)) ||
      (cacheBase != null && canonicalPath.startsWith(cacheBase))
  }

  private fun packFolderImagesToCbz(context: Context, folderUri: Uri, destination: File) {
    val folder = DocumentFile.fromTreeUri(context, folderUri)
      ?: throw IOException("Folder permission expired. Please re-import this folder in Local.")

    val imageDocs = folder.listFiles()
      .filter { it.isFile && ComicReaderEngine.isImageFilename(it.name) }
      .sortedWith(compareBy(NaturalOrderComparator.PageNameComparator) { it.name.orEmpty() })

    if (imageDocs.isEmpty()) {
      throw IOException("No image pages found in this folder to send to KomaTL.")
    }

    val tempZip = File(destination.parentFile, "${destination.name}.tmp")
    try {
      FileOutputStream(tempZip).use { fos ->
        ZipOutputStream(fos.buffered()).use { zos ->
          imageDocs.forEachIndexed { index, doc ->
            val rawName = doc.name.orEmpty()
            val ext = rawName.substringAfterLast('.', "jpg").lowercase(Locale.US)
              .takeIf { it in setOf("jpg", "jpeg", "png", "webp") } ?: "jpg"
            val entryName = "${String.format(Locale.US, "%05d", index)}.$ext"
            context.contentResolver.openInputStream(doc.uri)?.use { input ->
              zos.putNextEntry(ZipEntry(entryName))
              input.copyTo(zos, bufferSize = 16 * 1024)
              zos.closeEntry()
            }
          }
        }
      }
      if (destination.exists()) destination.delete()
      if (!tempZip.renameTo(destination)) {
        tempZip.copyTo(destination, overwrite = true)
        tempZip.delete()
      }
    } finally {
      if (tempZip.exists()) tempZip.delete()
    }
  }

  private fun copyUriToFile(context: Context, sourceUri: Uri, destination: File) {
    val inputStream = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
      sourceUri.path?.let { File(it).takeIf { f -> f.exists() }?.inputStream() }
    } else {
      context.contentResolver.openInputStream(sourceUri)
    } ?: throw IOException("Unable to read source chapter file.")

    val tempFile = File(destination.parentFile, "${destination.name}.copy.tmp")
    try {
      inputStream.use { input ->
        FileOutputStream(tempFile).use { output ->
          input.copyTo(output, bufferSize = 16 * 1024)
          output.flush()
        }
      }
      if (destination.exists()) destination.delete()
      if (!tempFile.renameTo(destination)) {
        tempFile.copyTo(destination, overwrite = true)
        tempFile.delete()
      }
    } finally {
      if (tempFile.exists()) tempFile.delete()
    }
  }

  private fun pruneHandoffCache(dir: File) {
    val files = dir.listFiles()?.filter { it.isFile } ?: return
    if (files.size <= MAX_HANDOFF_CACHE_FILES) return
    files.sortedByDescending { it.lastModified() }
      .drop(MAX_HANDOFF_CACHE_FILES)
      .forEach { it.delete() }
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
      }
  }.getOrNull()

  private fun shortHash(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
    return bytes.joinToString("") { "%02x".format(it) }.take(8)
  }
}
