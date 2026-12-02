package com.example.data.service

import com.example.BuildConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class RemoteManifestDto(
  @SerializedName("latestVersion") val latestVersion: String = "",
  @SerializedName("latestVersionCode") val latestVersionCode: Int = 0,
  @SerializedName("releaseNotes") val releaseNotes: String = "",
  @SerializedName("downloadUrl") val downloadUrl: String = "",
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

/**
 * In-App GitHub Release Auto-Updater permanently locked to debnathrahul18182112-lab/KomaVault.
 */
class GithubUpdaterService(
  private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
  private val currentVersionName: String = BuildConfig.VERSION_NAME,
  private val client: OkHttpClient = defaultClient(),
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

  private fun fetchRemoteJson(): Result<RemoteManifestDto> = runCatching {
    val request = Request.Builder()
      .url(REMOTE_JSON_URL)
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

  internal fun mergeSources(
    manifest: RemoteManifestDto,
    release: GitHubReleaseDto?,
  ): AppUpdateInfo {
    val apkAsset = release?.assets?.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
    val resolvedDownload = apkAsset?.browserDownloadUrl?.takeIf { isSafeHttpsUrl(it) }
      ?: manifest.downloadUrl.takeIf { isSafeHttpsUrl(it) }
      ?: release?.htmlUrl?.takeIf { isSafeHttpsUrl(it) }
      ?: RELEASES_PAGE_URL

    val cleanVersion = manifest.latestVersion.trim().removePrefix("v").removePrefix("V")
    return AppUpdateInfo(
      latestVersion = cleanVersion.ifEmpty { currentVersionName },
      latestVersionCode = manifest.latestVersionCode,
      releaseNotes = manifest.releaseNotes.trim().ifEmpty {
        release?.body?.trim().orEmpty().ifEmpty { "New KomaVault release available." }
      },
      downloadUrl = resolvedDownload,
      apkSizeBytes = apkAsset?.size?.takeIf { it > 0L },
      isUpdateAvailable = manifest.latestVersionCode > currentVersionCode,
    )
  }

  internal fun fromReleaseOnly(release: GitHubReleaseDto): AppUpdateInfo {
    val cleanVersion = release.tagName.trim().removePrefix("v").removePrefix("V")
    val isNewer = compareSemVer(cleanVersion, currentVersionName) > 0
    val apkAsset = release.assets?.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
    val resolvedDownload = apkAsset?.browserDownloadUrl?.takeIf { isSafeHttpsUrl(it) }
      ?: release.htmlUrl.takeIf { isSafeHttpsUrl(it) }
      ?: RELEASES_PAGE_URL

    return AppUpdateInfo(
      latestVersion = cleanVersion.ifEmpty { currentVersionName },
      latestVersionCode = if (isNewer) currentVersionCode + 1 else currentVersionCode,
      releaseNotes = release.body?.trim().orEmpty().ifEmpty {
        release.name?.trim().orEmpty().ifEmpty { "Latest KomaVault release on GitHub." }
      },
      downloadUrl = resolvedDownload,
      apkSizeBytes = apkAsset?.size?.takeIf { it > 0L },
      isUpdateAvailable = isNewer,
    )
  }

  companion object {
    const val REPO_SLUG = "debnathrahul18182112-lab/KomaVault"
    const val REMOTE_JSON_URL =
      "https://raw.githubusercontent.com/debnathrahul18182112-lab/KomaVault/main/remote.json"
    const val RELEASES_API_URL =
      "https://api.github.com/repos/debnathrahul18182112-lab/KomaVault/releases/latest"
    const val RELEASES_PAGE_URL =
      "https://github.com/debnathrahul18182112-lab/KomaVault/releases/latest"

    fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()

    fun isSafeHttpsUrl(url: String): Boolean {
      val trimmed = url.trim()
      return trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains(" ")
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
