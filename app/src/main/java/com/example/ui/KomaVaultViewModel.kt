package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BlockedDomainEntity
import com.example.data.local.LocalComicEntity
import com.example.data.local.SavedSiteEntity
import com.example.data.local.WebHistoryEntity
import com.example.data.prefs.AppPreferencesState
import com.example.data.prefs.AppThemePreset
import com.example.data.reader.ComicOpenResult
import com.example.data.reader.ComicReaderSession
import com.example.data.repository.KomaVaultRepository
import com.example.data.service.AdShieldEngine
import com.example.data.service.AppUpdateInfo
import com.example.data.service.GoogleAccountSyncHelper
import com.example.data.service.KomaTlHandoffPayload
import com.example.data.service.UpdateDownloadState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class KomaTab {
  WEB,
  LOCAL,
  HISTORIES,
  SAVED,
  SETTINGS,
}

sealed interface ActiveReader {
  data object None : ActiveReader
  data class Web(val initialUrl: String) : ActiveReader
  data class Offline(val comic: LocalComicEntity) : ActiveReader
}

data class ReaderErrorDialogState(
  val title: String,
  val message: String,
)

class KomaVaultViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = KomaVaultRepository(application.applicationContext)

  val savedSites: StateFlow<List<SavedSiteEntity>> = repository.savedSites
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val webHistory: StateFlow<List<WebHistoryEntity>> = repository.webHistory
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val bookmarkedHistory: StateFlow<List<WebHistoryEntity>> = repository.bookmarkedHistory
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val latestWebVisit: StateFlow<WebHistoryEntity?> = repository.latestWebVisit
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val localComics: StateFlow<List<LocalComicEntity>> = repository.localComics
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val continueReadingComics: StateFlow<List<LocalComicEntity>> = repository.continueReadingComics
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val blockedDomains: StateFlow<List<BlockedDomainEntity>> = repository.blockedDomains
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val prefs: StateFlow<AppPreferencesState> = repository.prefsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())

  private val _selectedTab = MutableStateFlow(KomaTab.WEB)
  val selectedTab: StateFlow<KomaTab> = _selectedTab.asStateFlow()

  private val _activeReader = MutableStateFlow<ActiveReader>(ActiveReader.None)
  val activeReader: StateFlow<ActiveReader> = _activeReader.asStateFlow()

  private val _offlineSession = MutableStateFlow<ComicReaderSession?>(null)
  val offlineSession: StateFlow<ComicReaderSession?> = _offlineSession.asStateFlow()

  private val _isLoadingComic = MutableStateFlow(false)
  val isLoadingComic: StateFlow<Boolean> = _isLoadingComic.asStateFlow()

  private val _isImporting = MutableStateFlow(false)
  val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

  private val _isSyncing = MutableStateFlow(false)
  val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

  private val _isCheckingUpdate = MutableStateFlow(false)
  val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

  private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
  val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

  private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
  val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

  private val _installApkEvents = MutableSharedFlow<File>(extraBufferCapacity = 2)
  val installApkEvents: SharedFlow<File> = _installApkEvents.asSharedFlow()

  private val _sendToKomaTlEvents = MutableSharedFlow<KomaTlHandoffPayload>(extraBufferCapacity = 2)
  val sendToKomaTlEvents: SharedFlow<KomaTlHandoffPayload> = _sendToKomaTlEvents.asSharedFlow()

  private var updateDownloadJob: Job? = null

  private val _readerErrorDialog = MutableStateFlow<ReaderErrorDialogState?>(null)
  val readerErrorDialog: StateFlow<ReaderErrorDialogState?> = _readerErrorDialog.asStateFlow()

  private val _volumeKeyStep = MutableSharedFlow<Int>(extraBufferCapacity = 4)
  val volumeKeyStep: SharedFlow<Int> = _volumeKeyStep.asSharedFlow()

  private val _snackbars = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbars: SharedFlow<String> = _snackbars.asSharedFlow()

  init {
    viewModelScope.launch {
      repository.ensureDefaultSeeded()
    }
    checkForUpdates(silent = true)
  }

  fun selectTab(tab: KomaTab) {
    _selectedTab.value = tab
  }

  fun openWebUrl(rawInput: String) {
    val resolved = AdShieldEngine.resolveUserInputToUrl(rawInput)
    _activeReader.value = ActiveReader.Web(resolved)
  }

  fun closeActiveReader() {
    _offlineSession.value?.close()
    _offlineSession.value = null
    _activeReader.value = ActiveReader.None
  }

  fun saveSite(
    id: Long = 0,
    name: String,
    url: String,
    category: String,
    isPinned: Boolean = false,
  ) {
    viewModelScope.launch {
      repository.saveSite(id = id, name = name, rawUrl = url, category = category, isPinned = isPinned)
      _snackbars.tryEmit("Saved \"$name\" to Installed readers")
    }
  }

  fun togglePinSite(site: SavedSiteEntity) {
    viewModelScope.launch { repository.togglePinSite(site) }
  }

  fun deleteSite(site: SavedSiteEntity) {
    viewModelScope.launch {
      repository.deleteSite(site)
      _snackbars.tryEmit("Removed ${site.name}")
    }
  }

  fun recordWebVisit(url: String, title: String) {
    viewModelScope.launch { repository.recordWebVisit(url, title) }
  }

  fun toggleBookmark(url: String, title: String) {
    viewModelScope.launch {
      val bookmarked = repository.toggleBookmark(url, title)
      _snackbars.tryEmit(if (bookmarked) "Chapter saved to Bookmarks" else "Removed from Bookmarks")
    }
  }

  fun deleteHistoryItem(id: Long) {
    viewModelScope.launch { repository.deleteHistoryItem(id) }
  }

  fun clearUnbookmarkedHistory() {
    viewModelScope.launch {
      repository.clearUnbookmarkedHistory()
      _snackbars.tryEmit("Reading history cleared (bookmarks preserved)")
    }
  }

  fun addCustomBlockedDomain(domain: String) {
    viewModelScope.launch {
      repository.addBlockedDomain(domain)
      _snackbars.tryEmit("Added $domain to Ad Shield blocklist")
    }
  }

  fun toggleDomainWhitelist(domain: String, currentlyWhitelisted: Boolean) {
    viewModelScope.launch {
      repository.toggleDomainWhitelist(domain, currentlyWhitelisted)
      val msg = if (currentlyWhitelisted) {
        "Re-enabled Ad Shield for $domain"
      } else {
        "Paused Ad Shield for $domain"
      }
      _snackbars.tryEmit(msg)
    }
  }

  fun removeDomainRule(domain: String) {
    viewModelScope.launch { repository.removeDomainRule(domain) }
  }

  fun importFolder(treeUri: Uri) {
    viewModelScope.launch {
      _isImporting.value = true
      val count = runCatching { repository.importFolderTree(treeUri) }.getOrDefault(0)
      _isImporting.value = false
      if (count > 0) {
        _snackbars.tryEmit("Imported $count comic(s) into Local Vault")
      } else {
        _snackbars.tryEmit("Folder scanned — library is up to date")
      }
    }
  }

  fun importFiles(uris: List<Uri>, openFirstImmediately: Boolean = false) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      _isImporting.value = true
      val imported = runCatching { repository.importFiles(uris) }.getOrDefault(emptyList())
      _isImporting.value = false
      if (imported.isEmpty()) {
        _snackbars.tryEmit("No supported CBZ, CBR, ZIP, or PDF files found")
      } else {
        if (openFirstImmediately) {
          openLocalComic(imported.first())
        } else {
          _snackbars.tryEmit("Imported ${imported.size} file(s) into Local Vault")
        }
      }
    }
  }

  fun importIncomingArchiveAndOpen(
    uri: Uri,
    titleHint: String?,
    isFromKomaTl: Boolean,
  ) {
    viewModelScope.launch {
      _isImporting.value = true
      val comic = runCatching {
        repository.importIncomingArchive(
          uri = uri,
          titleHint = titleHint,
          isFromKomaTl = isFromKomaTl,
        )
      }.getOrNull()
      _isImporting.value = false
      if (comic == null) {
        _snackbars.tryEmit("Could not import incoming archive file")
      } else {
        if (isFromKomaTl) {
          _snackbars.tryEmit("Imported translated chapter: ${comic.title}")
        }
        openLocalComic(comic)
      }
    }
  }

  fun sendComicToKomaTl(comic: LocalComicEntity) {
    viewModelScope.launch {
      _snackbars.tryEmit("Preparing \"${comic.title}\" for KomaTL…")
      val result = repository.prepareChapterForKomaTl(comic)
      result.fold(
        onSuccess = { payload -> _sendToKomaTlEvents.tryEmit(payload) },
        onFailure = { err ->
          _snackbars.tryEmit(err.message ?: "Could not prepare chapter for KomaTL")
        },
      )
    }
  }

  fun showSnackbar(message: String) {
    _snackbars.tryEmit(message)
  }

  fun openLocalComic(comic: LocalComicEntity) {
    viewModelScope.launch {
      _offlineSession.value?.close()
      _offlineSession.value = null
      _isLoadingComic.value = true
      val result = repository.openComic(comic)
      _isLoadingComic.value = false
      when (result) {
        is ComicOpenResult.Ready -> {
          _offlineSession.value = result.session
          _activeReader.value = ActiveReader.Offline(
            comic.copy(totalPages = result.session.pageCount)
          )
          repository.saveComicProgress(
            comicId = comic.id,
            currentPage = comic.currentPage.coerceIn(0, (result.session.pageCount - 1).coerceAtLeast(0)),
            totalPages = result.session.pageCount,
            readingMode = comic.readingMode,
          )
        }
        is ComicOpenResult.Error -> {
          _readerErrorDialog.value = ReaderErrorDialogState(
            title = result.title,
            message = result.message,
          )
        }
      }
    }
  }

  fun dismissReaderErrorDialog() {
    _readerErrorDialog.value = null
  }

  fun updateComicProgress(comicId: Long, page: Int, totalPages: Int, readingMode: String) {
    viewModelScope.launch {
      repository.saveComicProgress(comicId, page, totalPages, readingMode)
    }
  }

  fun deleteLocalComic(comic: LocalComicEntity) {
    viewModelScope.launch {
      repository.deleteLocalComic(comic.id)
      _snackbars.tryEmit("Removed ${comic.title} from Local Vault")
    }
  }

  fun dispatchVolumeKeyStep(delta: Int): Boolean {
    if (_activeReader.value is ActiveReader.Offline && prefs.value.volumeKeyNavigation) {
      _volumeKeyStep.tryEmit(delta)
      return true
    }
    return false
  }

  // Preferences & Settings
  fun setThemePreset(preset: AppThemePreset) {
    viewModelScope.launch { repository.preferences.setThemePreset(preset) }
  }

  fun setAdShieldEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.preferences.setAdShieldEnabled(enabled) }
  }

  fun setKeepScreenOn(enabled: Boolean) {
    viewModelScope.launch { repository.preferences.setKeepScreenOn(enabled) }
  }

  fun setVolumeKeyNavigation(enabled: Boolean) {
    viewModelScope.launch { repository.preferences.setVolumeKeyNavigation(enabled) }
  }

  fun setAutoCropBorders(enabled: Boolean) {
    viewModelScope.launch { repository.preferences.setAutoCropBorders(enabled) }
  }

  fun setDualPageInLandscape(enabled: Boolean) {
    viewModelScope.launch { repository.preferences.setDualPageInLandscape(enabled) }
  }

  fun setOffsetCoverPage(enabled: Boolean) {
    viewModelScope.launch { repository.preferences.setOffsetCoverPage(enabled) }
  }

  fun setReaderDimmerAlpha(alpha: Float) {
    viewModelScope.launch { repository.preferences.setReaderDimmerAlpha(alpha) }
  }

  fun signInWithGoogle(activityContext: Context) {
    viewModelScope.launch {
      _isSyncing.value = true
      val result = GoogleAccountSyncHelper.signInWithGoogle(activityContext)
      _isSyncing.value = false
      result.fold(
        onSuccess = { account ->
          repository.preferences.saveGoogleAccount(
            email = account.email,
            displayName = account.displayName,
            photoUrl = account.photoUrl,
          )
          _snackbars.tryEmit("Signed in as ${account.email}")
        },
        onFailure = { error ->
          _snackbars.tryEmit(error.message ?: "Google Sign-In unavailable")
        },
      )
    }
  }

  fun syncNow() {
    viewModelScope.launch {
      _isSyncing.value = true
      val currentPrefs = repository.preferences.current()
      if (currentPrefs.hasGistConfig) {
        val result = repository.pushGistSync()
        _isSyncing.value = false
        result.fold(
          onSuccess = { outcome ->
            _snackbars.tryEmit("Synced ${currentPrefs.signedInEmail.ifBlank { "account" }} to Gist (${outcome.gistId.take(8)}…)")
          },
          onFailure = { err -> _snackbars.tryEmit(err.message ?: "Sync failed") },
        )
      } else {
        val payload = runCatching { repository.buildBackupPayload() }.getOrNull()
        val now = System.currentTimeMillis()
        repository.preferences.updateLastSyncAt(now)
        _isSyncing.value = false
        if (payload != null) {
          _snackbars.tryEmit(
            "Synced ${payload.savedSites.size} source(s), ${payload.webHistory.size} history item(s), and ${payload.localProgress.size} comic(s)"
          )
        } else {
          _snackbars.tryEmit("Account sync timestamp updated")
        }
      }
    }
  }

  fun signOutGoogle() {
    viewModelScope.launch {
      GoogleAccountSyncHelper.signOut(getApplication())
      repository.preferences.clearGoogleAccount()
      _snackbars.tryEmit("Logged out of Google account")
    }
  }

  fun saveGistConfig(token: String, gistId: String) {
    viewModelScope.launch {
      repository.preferences.saveGistConfig(token, gistId)
      _snackbars.tryEmit("GitHub Gist sync configuration saved")
    }
  }

  fun pushGistBackup() {
    viewModelScope.launch {
      _isSyncing.value = true
      val result = repository.pushGistSync()
      _isSyncing.value = false
      result.fold(
        onSuccess = { outcome -> _snackbars.tryEmit("${outcome.message} (${outcome.gistId.take(8)}…)") },
        onFailure = { err -> _snackbars.tryEmit(err.message ?: "Gist push failed") },
      )
    }
  }

  fun pullGistBackup() {
    viewModelScope.launch {
      _isSyncing.value = true
      val result = repository.pullGistSync()
      _isSyncing.value = false
      result.fold(
        onSuccess = { count -> _snackbars.tryEmit("Restored & merged $count record(s) from Gist") },
        onFailure = { err -> _snackbars.tryEmit(err.message ?: "Gist restore failed") },
      )
    }
  }

  fun exportJsonBackup(uri: Uri) {
    viewModelScope.launch {
      val result = repository.exportBackupToUri(uri)
      result.fold(
        onSuccess = { _snackbars.tryEmit("Exported KomaVault backup JSON") },
        onFailure = { err -> _snackbars.tryEmit(err.message ?: "Export failed") },
      )
    }
  }

  fun importJsonBackup(uri: Uri) {
    viewModelScope.launch {
      val result = repository.importBackupFromUri(uri)
      result.fold(
        onSuccess = { count -> _snackbars.tryEmit("Imported & merged $count record(s) from backup") },
        onFailure = { err -> _snackbars.tryEmit(err.message ?: "Import failed") },
      )
    }
  }

  fun checkForUpdates(silent: Boolean = false) {
    viewModelScope.launch {
      _isCheckingUpdate.value = true
      val result = repository.checkForAppUpdates()
      _isCheckingUpdate.value = false
      result.fold(
        onSuccess = { info ->
          if (info.isUpdateAvailable) {
            if (_availableUpdate.value?.latestVersionCode != info.latestVersionCode) {
              _updateDownloadState.value = UpdateDownloadState.Idle
            }
            _availableUpdate.value = info
          } else if (!silent) {
            _snackbars.tryEmit("KomaVault is up to date (v${info.latestVersion})")
          }
        },
        onFailure = { err ->
          if (!silent) {
            _snackbars.tryEmit(err.message ?: "Could not check GitHub releases")
          }
        },
      )
    }
  }

  fun startInAppUpdateDownload(updateInfo: AppUpdateInfo) {
    if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
    updateDownloadJob?.cancel()
    _updateDownloadState.value = UpdateDownloadState.Downloading(
      bytesDownloaded = 0L,
      totalBytes = updateInfo.apkSizeBytes ?: -1L,
    )
    updateDownloadJob = viewModelScope.launch {
      try {
        val result = repository.downloadUpdateApk(updateInfo) { downloaded, total ->
          _updateDownloadState.value = UpdateDownloadState.Downloading(
            bytesDownloaded = downloaded,
            totalBytes = total,
          )
        }
        result.fold(
          onSuccess = { apkFile ->
            val size = apkFile.length().coerceAtLeast(updateInfo.apkSizeBytes ?: 0L)
            _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(
              apkFile = apkFile,
              totalBytes = size,
              needsInstallPermission = false,
            )
            _installApkEvents.tryEmit(apkFile)
          },
          onFailure = { err ->
            _updateDownloadState.value = UpdateDownloadState.Error(
              err.message ?: "Download failed. Please try again."
            )
          },
        )
      } catch (_: CancellationException) {
        _updateDownloadState.value = UpdateDownloadState.Idle
      }
    }
  }

  fun cancelInAppUpdateDownload() {
    updateDownloadJob?.cancel()
    updateDownloadJob = null
    _updateDownloadState.value = UpdateDownloadState.Idle
  }

  fun setInstallPermissionRequired(required: Boolean) {
    val current = _updateDownloadState.value
    if (current is UpdateDownloadState.ReadyToInstall) {
      _updateDownloadState.value = current.copy(needsInstallPermission = required)
    }
  }

  fun dismissUpdateDialog() {
    cancelInAppUpdateDownload()
    _availableUpdate.value = null
  }

  override fun onCleared() {
    updateDownloadJob?.cancel()
    _offlineSession.value?.close()
    super.onCleared()
  }
}
