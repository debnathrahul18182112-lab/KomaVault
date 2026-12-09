package com.example.data.service

import com.example.data.local.BlockedDomainEntity
import com.example.data.local.LocalComicEntity
import com.example.data.local.SavedSiteEntity
import com.example.data.local.WebHistoryEntity
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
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
 * Non-destructive Shared Private GitHub Gist Sync & Local JSON Backup serializer.
 * Always fetches existing Gist JSON before pushing and preserves any "komatl_*" keys
 * so KomaVault and KomaTL share one Gist cleanly without overwriting each other.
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
   * Merges KomaVault's backup payload with any existing JSON content from the shared Gist,
   * preserving every top-level `"komatl_*"` key untouched alongside KomaVault's fields.
   */
  fun mergePreservingKomaTlKeys(
    existingJson: String?,
    payload: KomaVaultBackupPayload,
  ): String {
    val merged = gson.toJsonTree(payload).asJsonObject
    if (!existingJson.isNullOrBlank()) {
      val existingObj = runCatching {
        JsonParser.parseString(existingJson).takeIf { it.isJsonObject }?.asJsonObject
      }.getOrNull()

      existingObj?.entrySet()?.forEach { (key, value) ->
        if (key.startsWith(KOMATL_KEY_PREFIX, ignoreCase = true) && value != null) {
          merged.add(key, value.deepCopy())
        }
      }
    }
    return gson.toJson(merged)
  }

  /**
   * Non-destructively pushes KomaVault backup JSON to a shared private Gist (or creates a new one).
   * When updating an existing Gist, ALWAYS fetches the current Gist JSON first and preserves all
   * `"komatl_*"` keys alongside KomaVault's payload.
   */
  suspend fun pushToGist(
    token: String,
    existingGistId: String,
    payload: KomaVaultBackupPayload,
  ): Result<GistSyncOutcome> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanToken = token.trim()
      if (cleanToken.isEmpty()) throw IllegalArgumentException("GitHub Personal Access Token is required.")

      val cleanGistId = existingGistId.trim().replace(Regex("[^A-Za-z0-9_-]"), "")
      val isPatch = cleanGistId.isNotEmpty()

      // Non-destructive fetch before push: preserve any existing "komatl_*" keys in the shared Gist
      val existingContent = if (isPatch) {
        fetchExistingGistFileContent(cleanToken, cleanGistId)
      } else {
        null
      }

      val contentJson = mergePreservingKomaTlKeys(existingContent, payload)
      val fileObj = JsonObject().apply { addProperty("content", contentJson) }
      val filesObj = JsonObject().apply { add(BACKUP_FILENAME, fileObj) }
      val rootBody = JsonObject().apply {
        addProperty("description", "KomaVault & KomaTL Shared Private Cloud Backup")
        addProperty("public", false)
        add("files", filesObj)
      }

      val endpoint = if (isPatch) {
        "https://api.github.com/gists/$cleanGistId"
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
          message = if (isPatch) "Synced to shared private Gist" else "Created private Gist backup",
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

      val rawContent = fetchExistingGistFileContent(cleanToken, cleanGistId)
        ?: throw IOException("No KomaVault backup JSON found inside Gist.")
      deserializeBackup(rawContent).getOrThrow()
    }
  }

  private fun fetchExistingGistFileContent(cleanToken: String, cleanGistId: String): String? {
    val request = Request.Builder()
      .url("https://api.github.com/gists/$cleanGistId")
      .header("Authorization", "Bearer $cleanToken")
      .header("Accept", "application/vnd.github+json")
      .header("User-Agent", "KomaVault-Android")
      .build()

    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        throw IOException("GitHub Gist read failed (HTTP ${response.code}).")
      }
      val root = gson.fromJson(response.body?.string().orEmpty(), JsonObject::class.java)
      val files = root?.getAsJsonObject("files") ?: return null
      val targetFile = files.getAsJsonObject(BACKUP_FILENAME)
        ?: files.entrySet()
          .firstOrNull { it.key.endsWith(".json", ignoreCase = true) }
          ?.value?.asJsonObject
        ?: files.entrySet().firstOrNull()?.value?.asJsonObject
        ?: return null

      val isTruncated = targetFile.get("truncated")?.asBoolean == true
      val rawUrl = targetFile.get("raw_url")?.asString
      if (isTruncated && !rawUrl.isNullOrBlank() && rawUrl.startsWith("https://", ignoreCase = true)) {
        val rawReq = Request.Builder()
          .url(rawUrl)
          .header("Authorization", "Bearer $cleanToken")
          .header("User-Agent", "KomaVault-Android")
          .build()
        client.newCall(rawReq).execute().use { rawResp ->
          if (rawResp.isSuccessful) {
            return rawResp.body?.string()
          }
        }
      }
      return targetFile.get("content")?.asString
    }
  }

  companion object {
    const val BACKUP_FILENAME = "komavault_backup.json"
    const val KOMATL_KEY_PREFIX = "komatl_"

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
