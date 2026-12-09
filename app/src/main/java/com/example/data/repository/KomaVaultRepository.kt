package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.BlockedDomainEntity
import com.example.data.local.KomaVaultDatabase
import com.example.data.local.LocalComicEntity
import com.example.data.local.SavedSiteEntity
import com.example.data.local.WebHistoryEntity
import com.example.data.prefs.AppPreferencesState
import com.example.data.prefs.KomaVaultPreferences
import com.example.data.reader.ComicOpenResult
import com.example.data.reader.ComicReaderEngine
import com.example.data.service.AdShieldEngine
import com.example.data.service.AppUpdateInfo
import com.example.data.service.GistSyncOutcome
import com.example.data.service.GistSyncService
import com.example.data.service.GithubUpdaterService
import com.example.data.service.KomaTlBridge
import com.example.data.service.KomaTlHandoffPayload
import com.example.data.service.KomaVaultBackupPayload
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class KomaVaultRepository(private val appContext: Context) {

  private val db = KomaVaultDatabase.getInstance(appContext)
  private val savedSiteDao = db.savedSiteDao()
  private val webHistoryDao = db.webHistoryDao()
  private val localComicDao = db.localComicDao()
  private val blockedDomainDao = db.blockedDomainDao()

  val preferences = KomaVaultPreferences(appContext)
  val comicEngine = ComicReaderEngine(appContext)
  val updaterService = GithubUpdaterService()
  val gistSyncService = GistSyncService()

  val savedSites: Flow<List<SavedSiteEntity>> = savedSiteDao.observeAll()
  val webHistory: Flow<List<WebHistoryEntity>> = webHistoryDao.observeAll()
  val bookmarkedHistory: Flow<List<WebHistoryEntity>> = webHistoryDao.observeBookmarked()
  val latestWebVisit: Flow<WebHistoryEntity?> = webHistoryDao.observeLatest()
  val localComics: Flow<List<LocalComicEntity>> = localComicDao.observeAll()
  val continueReadingComics: Flow<List<LocalComicEntity>> = localComicDao.observeContinueReading()
  val blockedDomains: Flow<List<BlockedDomainEntity>> = blockedDomainDao.observeAll()
  val prefsFlow: Flow<AppPreferencesState> = preferences.stateFlow

  suspend fun ensureDefaultSeeded() {
    if (savedSiteDao.count() == 0) {
      savedSiteDao.upsert(
        SavedSiteEntity(
          name = "Comix",
          url = "https://comix.to",
          category = "Manga",
          isPinned = true,
          isDefault = true,
        )
      )
    }
  }

  suspend fun saveSite(
    id: Long = 0,
    name: String,
    rawUrl: String,
    category: String,
    isPinned: Boolean = false,
  ) {
    val cleanUrl = AdShieldEngine.resolveUserInputToUrl(rawUrl)
    val cleanName = name.trim().ifBlank { AdShieldEngine.extractDomain(cleanUrl).ifBlank { "Reader" } }
    savedSiteDao.upsert(
      SavedSiteEntity(
        id = id,
        name = cleanName,
        url = cleanUrl,
        category = category,
        isPinned = isPinned,
      )
    )
  }

  suspend fun togglePinSite(site: SavedSiteEntity) {
    savedSiteDao.setPinned(site.id, !site.isPinned)
  }

  suspend fun deleteSite(site: SavedSiteEntity) {
    savedSiteDao.delete(site)
  }

  suspend fun recordWebVisit(url: String, title: String) {
    val trimmedUrl = url.trim()
    if (!trimmedUrl.startsWith("http://", true) && !trimmedUrl.startsWith("https://", true)) return
    val domain = AdShieldEngine.extractDomain(trimmedUrl)
    val existing = webHistoryDao.findByUrl(trimmedUrl)
    val cleanTitle = title.trim().ifBlank { domain.ifBlank { trimmedUrl } }

    webHistoryDao.upsert(
      WebHistoryEntity(
        id = existing?.id ?: 0,
        title = cleanTitle,
        url = trimmedUrl,
        domain = domain,
        lastVisitedAt = System.currentTimeMillis(),
        isBookmarked = existing?.isBookmarked ?: false,
      )
    )
    preferences.saveLastWebVisit(trimmedUrl, cleanTitle)
  }

  suspend fun toggleBookmark(url: String, title: String): Boolean {
    val trimmedUrl = url.trim()
    val existing = webHistoryDao.findByUrl(trimmedUrl)
    val nextState = !(existing?.isBookmarked ?: false)
    val domain = AdShieldEngine.extractDomain(trimmedUrl)
    webHistoryDao.upsert(
      WebHistoryEntity(
        id = existing?.id ?: 0,
        title = title.trim().ifBlank { existing?.title ?: domain },
        url = trimmedUrl,
        domain = domain,
        lastVisitedAt = System.currentTimeMillis(),
        isBookmarked = nextState,
      )
    )
    return nextState
  }

  suspend fun deleteHistoryItem(id: Long) = webHistoryDao.deleteById(id)

  suspend fun clearUnbookmarkedHistory() = webHistoryDao.clearUnbookmarkedHistory()

  suspend fun addBlockedDomain(rawDomain: String) {
    val normalized = normalizeDomainInput(rawDomain) ?: return
    blockedDomainDao.upsert(
      BlockedDomainEntity(domain = normalized, isCustom = true, isWhitelisted = false)
    )
  }

  suspend fun toggleDomainWhitelist(domain: String, currentlyWhitelisted: Boolean) {
    val normalized = normalizeDomainInput(domain) ?: return
    if (currentlyWhitelisted) {
      blockedDomainDao.delete(normalized)
    } else {
      blockedDomainDao.upsert(
        BlockedDomainEntity(domain = normalized, isCustom = false, isWhitelisted = true)
      )
    }
  }

  suspend fun removeDomainRule(domain: String) = blockedDomainDao.delete(domain)

  suspend fun importFolderTree(treeUri: Uri): Int {
    val scanned = comicEngine.scanDocumentTree(treeUri)
    var imported = 0
    for (item in scanned) {
      val existing = localComicDao.findByUri(item.uriString)
      if (existing == null) {
        if (localComicDao.insertIgnore(item) != -1L) imported++
      } else {
        localComicDao.updateMetadata(
          id = existing.id,
          coverPath = existing.coverPath ?: item.coverPath,
          totalPages = if (item.totalPages > 0) item.totalPages else existing.totalPages,
        )
      }
    }
    return imported
  }

  suspend fun importFiles(uris: List<Uri>): List<LocalComicEntity> {
    val imported = mutableListOf<LocalComicEntity>()
    for (uri in uris) {
      val existing = localComicDao.findByUri(uri.toString())
      if (existing != null) {
        imported += existing
        continue
      }
      val parsed = comicEngine.importSingleFile(uri) ?: continue
      val newId = localComicDao.upsert(parsed)
      imported += parsed.copy(id = newId)
    }
    return imported
  }

  /**
   * Imports an incoming external archive URI (ACTION_VIEW / ACTION_SEND).
   * Translated .cbz files from KomaTL are persisted cleanly in filesDir/komatl_translated/
   * with a deterministic filename and deduplicated by URI on re-import.
   */
  suspend fun importIncomingArchive(
    uri: Uri,
    titleHint: String?,
    isFromKomaTl: Boolean,
  ): LocalComicEntity? {
    if (!isFromKomaTl) {
      return importFiles(listOf(uri)).firstOrNull()
    }

    val (persistedFile, cleanTitle) = KomaTlBridge.persistIncomingTranslatedArchive(
      context = appContext,
      sourceUri = uri,
      titleHint = titleHint,
    ).getOrElse { return null }

    val parsed = comicEngine.importTranslatedArchiveFile(
      file = persistedFile,
      cleanTitle = cleanTitle,
      seriesName = KomaTlBridge.TRANSLATED_SERIES_TAG,
    ) ?: return null

    val existing = localComicDao.findByUri(parsed.uriString)
    return if (existing != null) {
      val updated = existing.copy(
        title = parsed.title,
        format = parsed.format,
        seriesName = parsed.seriesName,
        coverPath = parsed.coverPath ?: existing.coverPath,
        totalPages = if (parsed.totalPages > 0) parsed.totalPages else existing.totalPages,
        currentPage = 0,
        lastReadAt = System.currentTimeMillis(),
      )
      localComicDao.upsert(updated)
      updated
    } else {
      val newId = localComicDao.upsert(parsed)
      parsed.copy(id = newId)
    }
  }

  suspend fun prepareChapterForKomaTl(comic: LocalComicEntity): Result<KomaTlHandoffPayload> =
    KomaTlBridge.prepareChapterForTranslation(appContext, comic)

  suspend fun openComic(comic: LocalComicEntity): ComicOpenResult = comicEngine.openComic(comic)

  suspend fun saveComicProgress(
    comicId: Long,
    currentPage: Int,
    totalPages: Int,
    readingMode: String,
  ) {
    localComicDao.updateProgress(
      id = comicId,
      currentPage = currentPage,
      totalPages = totalPages,
      readingMode = readingMode,
      lastReadAt = System.currentTimeMillis(),
    )
  }

  suspend fun deleteLocalComic(comicId: Long) = localComicDao.deleteById(comicId)

  suspend fun buildBackupPayload(): KomaVaultBackupPayload = KomaVaultBackupPayload(
    savedSites = savedSiteDao.getAllSnapshot(),
    webHistory = webHistoryDao.getAllSnapshot(),
    localProgress = GistSyncService.fromComics(localComicDao.getAllSnapshot()),
    blockedDomains = blockedDomainDao.getAllSnapshot(),
  )

  suspend fun mergeBackupPayload(payload: KomaVaultBackupPayload) {
    payload.savedSites.forEach { site ->
      if (site.url.startsWith("http://", true) || site.url.startsWith("https://", true)) {
        savedSiteDao.upsert(site.copy(id = 0))
      }
    }
    payload.webHistory.forEach { item ->
      if (item.url.startsWith("http://", true) || item.url.startsWith("https://", true)) {
        val existing = webHistoryDao.findByUrl(item.url)
        webHistoryDao.upsert(
          item.copy(
            id = existing?.id ?: 0,
            isBookmarked = item.isBookmarked || (existing?.isBookmarked == true),
            lastVisitedAt = maxOf(item.lastVisitedAt, existing?.lastVisitedAt ?: 0L),
          )
        )
      }
    }
    payload.localProgress.forEach { progress ->
      val existing = localComicDao.findByUri(progress.uriString)
      if (existing != null && progress.lastReadAt >= existing.lastReadAt) {
        localComicDao.updateProgress(
          id = existing.id,
          currentPage = progress.currentPage,
          totalPages = maxOf(progress.totalPages, existing.totalPages),
          readingMode = progress.readingMode,
          lastReadAt = progress.lastReadAt,
        )
      }
    }
    payload.blockedDomains.forEach { rule ->
      blockedDomainDao.upsert(rule)
    }
  }

  suspend fun exportBackupToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val json = gistSyncService.serializeBackup(buildBackupPayload())
      appContext.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(json.toByteArray(Charsets.UTF_8))
      } ?: throw IllegalStateException("Could not write to selected backup file.")
    }
  }

  suspend fun importBackupFromUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val json = appContext.contentResolver.openInputStream(uri)?.use { input ->
        input.bufferedReader().readText()
      } ?: throw IllegalStateException("Could not read selected backup file.")
      val payload = gistSyncService.deserializeBackup(json).getOrThrow()
      mergeBackupPayload(payload)
      payload.savedSites.size + payload.webHistory.size
    }
  }

  suspend fun pushGistSync(): Result<GistSyncOutcome> {
    val prefs = preferences.current()
    val payload = buildBackupPayload()
    val result = gistSyncService.pushToGist(prefs.gistToken, prefs.gistId, payload)
    result.onSuccess { outcome ->
      preferences.saveGistConfig(prefs.gistToken, outcome.gistId)
      preferences.updateLastSyncAt(outcome.syncedAt)
    }
    return result
  }

  suspend fun pullGistSync(): Result<Int> {
    val prefs = preferences.current()
    val result = gistSyncService.pullFromGist(prefs.gistToken, prefs.gistId)
    return result.map { payload ->
      mergeBackupPayload(payload)
      preferences.updateLastSyncAt(System.currentTimeMillis())
      payload.savedSites.size + payload.webHistory.size
    }
  }

  suspend fun checkForAppUpdates(): Result<AppUpdateInfo> = updaterService.checkForUpdates()

  suspend fun downloadUpdateApk(
    updateInfo: AppUpdateInfo,
    onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
  ): Result<File> = updaterService.downloadApk(
    context = appContext,
    updateInfo = updateInfo,
    onProgress = onProgress,
  )

  private fun normalizeDomainInput(raw: String): String? {
    val cleaned = raw.trim()
      .lowercase()
      .removePrefix("https://")
      .removePrefix("http://")
      .substringBefore("/")
      .removePrefix("www.")
    return cleaned.takeIf { it.contains(".") && !it.contains(" ") }
  }
}
