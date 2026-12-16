package com.example.data.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class RemoteManifestDto(
  @SerializedName("latestVersion") val latestVersion: String = "",
  @SerializedName("latestVersionCode") val latestVersionCode: Int = 0,
  @SerializedName("releaseNotes") val releaseNotes: String = "",
  @SerializedName("downloadUrl") val downloadUrl: String = "",
  @SerializedName("apkUrl") val apkUrl: String = "",
)

data class GitHubReleaseDto(
  @SerializedName("tag_name") val tagName: String = "",
  @SerializedName("name") val name: String? = null,
  @SerializedName("body") val body: String? = null,
  @SerializedName("html_url") val htmlUrl: String = "",
  @SerializedName("assets") val assets: List<GitHubAssetDto>? = null,
)

data class GitHubAssetDto(
  @SerializedName("name") val name: String = "",
  @SerializedName("browser_download_url") val browserDownloadUrl: String = "",
  @SerializedName("size") val size: Long = 0L,
)

data class AppUpdateInfo(
  val latestVersion: String,
  val latestVersionCode: Int,
  val releaseNotes: String,
  val downloadUrl: String,
  val apkSizeBytes: Long? = null,
  val isUpdateAvailable: Boolean,
)

sealed interface UpdateDownloadState {
  data object Idle : UpdateDownloadState

  data class Downloading(
    val bytesDownloaded: Long,
    val totalBytes: Long,
  ) : UpdateDownloadState {
    val progressFraction: Float?
      get() = if (totalBytes > 0L) {
        (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
      } else {
        null
      }

    val percent: Int?
      get() = progressFraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
  }

  data class ReadyToInstall(
    val apkFile: File,
    val totalBytes: Long,
    val needsInstallPermission: Boolean = false,
  ) : UpdateDownloadState

  data class Error(
    val message: String,
  ) : UpdateDownloadState
}

/**
 * In-App GitHub Release Auto-Updater permanently locked to eclipse-lab-dev/KomaVault.
 * Supports direct in-app streaming APK download with live progress and Package Installer handoff.
 */
class GithubUpdaterService(
  private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
  private val currentVersionName: String = BuildConfig.VERSION_NAME,
  private val client: OkHttpClient = defaultClient(),
  private val downloadClient: OkHttpClient = defaultDownloadClient(),
  private val gson: Gson = Gson(),
) {

  suspend fun checkForUpdates(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
    coroutineScope {
      val manifestDeferred = async { fetchRemoteJson() }
      val releaseDeferred = async { fetchLatestReleaseApi() }

      val manifestResult = manifestDeferred.await()
      val releaseResult = releaseDeferred.await()

      val manifest = manifestResult.getOrNull()
      val release = releaseResult.getOrNull()

      when {
        manifest != null -> Result.success(mergeSources(manifest, release))
        release != null -> Result.success(fromReleaseOnly(release))
        else -> Result.failure(
          IOException(
            manifestResult.exceptionOrNull()?.message
              ?: releaseResult.exceptionOrNull()?.message
              ?: "Unable to reach GitHub update servers."
          )
        )
      }
    }
  }

  /**
   * Streams the release APK directly into app cache (`cacheDir/updates/`) with real-time progress
   * callbacks and cooperative coroutine cancellation, avoiding Chrome/external browser redirects.
   */
  suspend fun downloadApk(
    context: Context,
    updateInfo: AppUpdateInfo,
    onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
  ): Result<File> = withContext(Dispatchers.IO) {
    val downloadUrl = resolveDirectApkDownloadUrl(updateInfo.downloadUrl)
    if (!isTrustedGithubDownloadUrl(downloadUrl)) {
      return@withContext Result.failure(IOException("Blocked untrusted update download URL."))
    }

    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val safeVersion = updateInfo.latestVersion.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "latest" }
    val finalFile = File(updatesDir, "Yomi-v$safeVersion.apk")
    val tempFile = File(updatesDir, "Yomi-v$safeVersion.apk.tmp")

    // Clean up any stale older update APKs before writing
    updatesDir.listFiles()?.forEach { existing ->
      if (existing.name != tempFile.name && existing.name != finalFile.name) {
        existing.delete()
      }
    }
    if (tempFile.exists()) tempFile.delete()

    val request = Request.Builder()
      .url(downloadUrl)
      .header("Accept", "application/octet-stream, application/vnd.android.package-archive, */*")
      .header("User-Agent", "KomaVault-Android/$currentVersionName")
      .build()

    val call = downloadClient.newCall(request)
    try {
      call.execute().use { response ->
        if (!response.isSuccessful) {
          throw IOException("Download failed (HTTP ${response.code}). Please try again.")
        }

        val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
        if (contentType.contains("text/html")) {
          throw IOException("Release APK is not ready yet on GitHub. Please try again in a minute.")
        }

        val body = response.body ?: throw IOException("Empty download response from server.")
        val headerLength = body.contentLength()
        val expectedTotal = when {
          headerLength > 0L -> headerLength
          (updateInfo.apkSizeBytes ?: 0L) > 0L -> updateInfo.apkSizeBytes!!
          else -> -1L
        }

        var downloaded = 0L
        var lastEmitTimeMs = 0L
        var verifiedApkHeader = false

        onProgress(0L, expectedTotal)

        body.byteStream().use { input ->
          FileOutputStream(tempFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
              currentCoroutineContext().ensureActive()
              val read = input.read(buffer)
              if (read == -1) break
              if (!verifiedApkHeader) {
                if (read < 2 || buffer[0] != 0x50.toByte() || buffer[1] != 0x4B.toByte()) {
                  throw IOException("Downloaded file is not a valid APK package.")
                }
                verifiedApkHeader = true
              }
              output.write(buffer, 0, read)
              downloaded += read

              val now = System.currentTimeMillis()
              if (now - lastEmitTimeMs >= 65L || (expectedTotal > 0L && downloaded >= expectedTotal)) {
                lastEmitTimeMs = now
                onProgress(downloaded, expectedTotal.coerceAtLeast(downloaded))
              }
            }
            output.flush()
          }
        }

        if (downloaded <= 0L || !verifiedApkHeader) {
          throw IOException("Downloaded APK file was incomplete.")
        }

        if (finalFile.exists()) finalFile.delete()
        if (!tempFile.renameTo(finalFile)) {
          tempFile.copyTo(finalFile, overwrite = true)
          tempFile.delete()
        }

        onProgress(downloaded, downloaded)
        Result.success(finalFile)
      }
    } catch (ce: CancellationException) {
      call.cancel()
      tempFile.delete()
      throw ce
    } catch (e: Exception) {
      call.cancel()
      tempFile.delete()
      Result.failure(e)
    }
  }

  private fun fetchRemoteJson(): Result<RemoteManifestDto> = runCatching {
    val manifestOverride = getRemoteUpdateUrlOverride().takeIf {
      isSafeHttpsUrl(it) && it.substringBefore("?").endsWith(".json", ignoreCase = true)
    }
    val request = Request.Builder()
      .url(manifestOverride ?: REMOTE_JSON_URL)
      .header("Accept", "application/json")
      .header("Cache-Control", "no-cache")
      .header("User-Agent", "KomaVault-Android/$currentVersionName")
      .build()

    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) throw IOException("remote.json HTTP ${response.code}")
      val body = response.body?.string().orEmpty()
      gson.fromJson(body, RemoteManifestDto::class.java)
        ?: throw IOException("Empty remote.json payload")
    }
  }

  private fun fetchLatestReleaseApi(): Result<GitHubReleaseDto> = runCatching {
    val request = Request.Builder()
      .url(RELEASES_API_URL)
      .header("Accept", "application/vnd.github+json")
      .header("User-Agent", "KomaVault-Android/$currentVersionName")
      .build()

    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) throw IOException("GitHub API HTTP ${response.code}")
      val body = response.body?.string().orEmpty()
      gson.fromJson(body, GitHubReleaseDto::class.java)
        ?: throw IOException("Empty GitHub release payload")
    }
  }

  private fun getRemoteUpdateUrlOverride(): String {
    return runCatching {
      EclipseRemoteManager.getVar("update_url", "").trim()
    }.getOrDefault("")
  }

  internal fun mergeSources(
    manifest: RemoteManifestDto,
    release: GitHubReleaseDto?,
  ): AppUpdateInfo {
    val cleanVersion = manifest.latestVersion.trim().removePrefix("v").removePrefix("V")
    val apkAsset = pickBestApkAsset(release?.assets, cleanVersion)
    val remoteOverrideApk = getRemoteUpdateUrlOverride().takeIf {
      isDirectApkUrl(it) && isTrustedGithubDownloadUrl(it)
    }
    val resolvedDownload = remoteOverrideApk
      ?: apkAsset?.browserDownloadUrl?.takeIf { isSafeHttpsUrl(it) }
      ?: manifest.apkUrl.takeIf { isDirectApkUrl(it) }
      ?: manifest.downloadUrl.takeIf { isDirectApkUrl(it) }
      ?: DIRECT_LATEST_APK_URL

    return AppUpdateInfo(
      latestVersion = cleanVersion.ifEmpty { currentVersionName },
      latestVersionCode = manifest.latestVersionCode,
      releaseNotes = manifest.releaseNotes.trim().ifEmpty {
        release?.body?.trim().orEmpty().ifEmpty { "New Yomi release available." }
      },
      downloadUrl = resolvedDownload,
      apkSizeBytes = apkAsset?.size?.takeIf { it > 0L },
      isUpdateAvailable = manifest.latestVersionCode > currentVersionCode,
    )
  }

  internal fun fromReleaseOnly(release: GitHubReleaseDto): AppUpdateInfo {
    val cleanVersion = release.tagName.trim().removePrefix("v").removePrefix("V")
    val isNewer = compareSemVer(cleanVersion, currentVersionName) > 0
    val apkAsset = pickBestApkAsset(release.assets, cleanVersion)
    val remoteOverrideApk = getRemoteUpdateUrlOverride().takeIf {
      isDirectApkUrl(it) && isTrustedGithubDownloadUrl(it)
    }
    val resolvedDownload = remoteOverrideApk
      ?: apkAsset?.browserDownloadUrl?.takeIf { isSafeHttpsUrl(it) }
      ?: DIRECT_LATEST_APK_URL

    return AppUpdateInfo(
      latestVersion = cleanVersion.ifEmpty { currentVersionName },
      latestVersionCode = if (isNewer) currentVersionCode + 1 else currentVersionCode,
      releaseNotes = release.body?.trim().orEmpty().ifEmpty {
        release.name?.trim().orEmpty().ifEmpty { "Latest Yomi release on GitHub." }
      },
      downloadUrl = resolvedDownload,
      apkSizeBytes = apkAsset?.size?.takeIf { it > 0L },
      isUpdateAvailable = isNewer,
    )
  }

  private fun pickBestApkAsset(assets: List<GitHubAssetDto>?, version: String): GitHubAssetDto? {
    val apkAssets = assets?.filter { it.name.endsWith(".apk", ignoreCase = true) }.orEmpty()
    if (apkAssets.isEmpty()) return null
    return apkAssets.firstOrNull { it.name.contains("v$version", ignoreCase = true) }
      ?: apkAssets.firstOrNull { it.name.contains("latest", ignoreCase = true) }
      ?: apkAssets.first()
  }

  companion object {
    const val REPO_SLUG = "eclipse-lab-dev/KomaVault"
    const val REMOTE_JSON_URL =
      "https://raw.githubusercontent.com/eclipse-lab-dev/KomaVault/main/remote.json"
    const val RELEASES_API_URL =
      "https://api.github.com/repos/eclipse-lab-dev/KomaVault/releases/latest"
    const val RELEASES_PAGE_URL =
      "https://github.com/eclipse-lab-dev/KomaVault/releases/latest"
    const val DIRECT_LATEST_APK_URL =
      "https://github.com/eclipse-lab-dev/KomaVault/releases/latest/download/Yomi-latest.apk"

    fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()

    fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

    fun isSafeHttpsUrl(url: String): Boolean {
      val trimmed = url.trim()
      return trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains(" ")
    }

    fun isDirectApkUrl(url: String): Boolean {
      val trimmed = url.trim()
      return isSafeHttpsUrl(trimmed) && trimmed.substringBefore("?").endsWith(".apk", ignoreCase = true)
    }

    fun resolveDirectApkDownloadUrl(rawUrl: String): String {
      return if (isDirectApkUrl(rawUrl)) rawUrl.trim() else DIRECT_LATEST_APK_URL
    }

    fun isTrustedGithubDownloadUrl(url: String): Boolean {
      if (!isSafeHttpsUrl(url)) return false
      val host = url.removePrefix("https://").substringBefore("/").lowercase(Locale.US)
      return host == "github.com" ||
        host.endsWith(".github.com") ||
        host == "githubusercontent.com" ||
        host.endsWith(".githubusercontent.com")
    }

    fun formatMegabytes(bytes: Long): String {
      val mb = bytes.coerceAtLeast(0L).toDouble() / (1024.0 * 1024.0)
      return String.format(Locale.US, "%.1f MB", mb)
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
      val apkUri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile,
      )
      return Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(apkUri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }

    fun buildInstallPermissionSettingsIntent(context: Context): Intent {
      return Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
      )
    }

    fun compareSemVer(remote: String, local: String): Int {
      val rParts = remote.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
      val lParts = local.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
      val max = maxOf(rParts.size, lParts.size)
      for (i in 0 until max) {
        val diff = rParts.getOrElse(i) { 0 }.compareTo(lParts.getOrElse(i) { 0 })
        if (diff != 0) return diff
      }
      return 0
    }
  }
}

