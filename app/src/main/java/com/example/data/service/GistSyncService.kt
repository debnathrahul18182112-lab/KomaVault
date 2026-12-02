package com.example.data.service

import com.example.data.local.BlockedDomainEntity
import com.example.data.local.LocalComicEntity
import com.example.data.local.SavedSiteEntity
import com.example.data.local.WebHistoryEntity
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class LocalProgressBackupItem(
  @SerializedName("title") val title: String = "",
  @SerializedName("uriString") val uriString: String = "",
  @SerializedName("format") val format: String = "CBZ",
  @SerializedName("seriesName") val seriesName: String = "",
  @SerializedName("currentPage") val currentPage: Int = 0,
  @SerializedName("totalPages") val totalPages: Int = 0,
  @SerializedName("readingMode") val readingMode: String = "WEBTOON",
  @SerializedName("lastReadAt") val lastReadAt: Long = 0L,
)

data class KomaVaultBackupPayload(
  @SerializedName("schemaVersion") val schemaVersion: Int = 1,
  @SerializedName("exportedAt") val exportedAt: Long = System.currentTimeMillis(),
  @SerializedName("savedSites") val savedSites: List<SavedSiteEntity> = emptyList(),
  @SerializedName("webHistory") val webHistory: List<WebHistoryEntity> = emptyList(),
  @SerializedName("localProgress") val localProgress: List<LocalProgressBackupItem> = emptyList(),
  @SerializedName("blockedDomains") val blockedDomains: List<BlockedDomainEntity> = emptyList(),
)

data class GistSyncOutcome(
  val gistId: String,
  val syncedAt: Long,
  val message: String,
)

/**
 * Private GitHub Gist Sync & Local JSON Backup serializer (works 100% on Build 1).
 */
class GistSyncService(
  private val client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .build(),
  private val gson: Gson = GsonBuilder().setPrettyPrinting().create(),
) {

  fun serializeBackup(payload: KomaVaultBackupPayload): String = gson.toJson(payload)

  fun deserializeBackup(json: String): Result<KomaVaultBackupPayload> = runCatching {
    gson.fromJson(json, KomaVaultBackupPayload::class.java)
      ?: throw IOException("Backup file did not contain valid KomaVault JSON.")
  }

  /**
   * Pushes KomaVault backup JSON to an existing private Gist or creates a new private Gist.
   */
  suspend fun pushToGist(
    token: String,
    existingGistId: String,
    payload: KomaVaultBackupPayload,
  ): Result<GistSyncOutcome> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanToken = token.trim()
      if (cleanToken.isEmpty()) throw IllegalArgumentException("GitHub Personal Access Token is required.")

      val contentJson = serializeBackup(payload)
      val fileObj = JsonObject().apply { addProperty("content", contentJson) }
      val filesObj = JsonObject().apply { add(BACKUP_FILENAME, fileObj) }
      val rootBody = JsonObject().apply {
        addProperty("description", "KomaVault Encrypted-Free Private Cloud Backup")
        addProperty("public", false)
        add("files", filesObj)
      }

      val cleanGistId = existingGistId.trim()
      val isPatch = cleanGistId.isNotEmpty()
      val endpoint = if (isPatch) {
        "https://api.github.com/gists/${cleanGistId.replace(Regex("[^A-Za-z0-9_-]"), "")}"
      } else {
        "https://api.github.com/gists"
      }

      val body = gson.toJson(rootBody).toRequestBody("application/json; charset=utf-8".toMediaType())
      val requestBuilder = Request.Builder()
        .url(endpoint)
        .header("Authorization", "Bearer $cleanToken")
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "KomaVault-Android")

      val request = if (isPatch) requestBuilder.patch(body).build() else requestBuilder.post(body).build()

      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          throw IOException("GitHub Gist push failed (HTTP ${response.code}). Verify your token has 'gist' scope.")
        }
        val respJson = gson.fromJson(response.body?.string().orEmpty(), JsonObject::class.java)
        val returnedId = respJson?.get("id")?.asString ?: cleanGistId
        GistSyncOutcome(
          gistId = returnedId,
          syncedAt = System.currentTimeMillis(),
          message = if (isPatch) "Synced to private Gist" else "Created private Gist backup",
        )
      }
    }
  }

  /**
   * Pulls and parses KomaVault backup JSON from a private GitHub Gist.
   */
  suspend fun pullFromGist(
    token: String,
    gistId: String,
  ): Result<KomaVaultBackupPayload> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanToken = token.trim()
      val cleanGistId = gistId.trim().replace(Regex("[^A-Za-z0-9_-]"), "")
      if (cleanToken.isEmpty() || cleanGistId.isEmpty()) {
        throw IllegalArgumentException("Both GitHub Token and Gist ID are required to restore.")
      }

      val request = Request.Builder()
        .url("https://api.github.com/gists/$cleanGistId")
        .header("Authorization", "Bearer $cleanToken")
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "KomaVault-Android")
        .build()

      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          throw IOException("GitHub Gist pull failed (HTTP ${response.code}).")
        }
        val root = gson.fromJson(response.body?.string().orEmpty(), JsonObject::class.java)
        val files = root?.getAsJsonObject("files")
          ?: throw IOException("Gist contains no files.")
        val targetFile = files.getAsJsonObject(BACKUP_FILENAME)
          ?: files.entrySet().firstOrNull()?.value?.asJsonObject
          ?: throw IOException("No KomaVault backup JSON found inside Gist.")
        val rawContent = targetFile.get("content")?.asString
          ?: throw IOException("Backup file content was empty.")
        deserializeBackup(rawContent).getOrThrow()
      }
    }
  }

  companion object {
    const val BACKUP_FILENAME = "komavault_backup.json"

    fun fromComics(comics: List<LocalComicEntity>): List<LocalProgressBackupItem> =
      comics.map {
        LocalProgressBackupItem(
          title = it.title,
          uriString = it.uriString,
          format = it.format,
          seriesName = it.seriesName,
          currentPage = it.currentPage,
          totalPages = it.totalPages,
          readingMode = it.readingMode,
          lastReadAt = it.lastReadAt,
        )
      }
  }
}
