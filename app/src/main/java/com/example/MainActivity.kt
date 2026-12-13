package com.example

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.core.content.IntentCompat
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.service.AdShieldEngine
import com.example.data.service.EclipseRemoteManager
import com.example.data.service.GithubUpdaterService
import com.example.data.service.KomaTlBridge
import com.example.ui.ActiveReader
import com.example.ui.KomaTab
import com.example.ui.KomaVaultViewModel
import com.example.ui.components.DynamicLabsScreen
import com.example.ui.components.KomaVaultFloatingDock
import com.example.ui.components.KomaVaultNavigationRail
import com.example.ui.components.KomaVaultTopBar
import com.example.ui.components.KomaVaultUpdateDialog
import com.example.ui.components.MaintenanceGate
import com.example.ui.history.HistoriesScreen
import com.example.ui.history.SavedScreen
import com.example.ui.local.LocalLibraryScreen
import com.example.ui.reader.OfflineReaderScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.splash.KomaVaultSplashScreen
import com.example.ui.theme.Indigo400
import com.example.ui.theme.KomaVaultTheme
import com.example.ui.theme.Surface800
import com.example.ui.theme.Surface950
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.web.WebHubScreen
import com.example.ui.web.WebReaderScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private val viewModel: KomaVaultViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    EclipseRemoteManager.refresh(applicationContext)
    handleIncomingIntent(intent)

    setContent {
      val prefs by viewModel.prefs.collectAsStateWithLifecycle()
      KomaVaultTheme(themePreset = prefs.themePreset) {
        MaintenanceGate {
          KomaVaultApp(viewModel = viewModel)
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    EclipseRemoteManager.refresh(
      context = applicationContext,
      minIntervalMs = EclipseRemoteManager.RESUME_THROTTLE_MS,
    )
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleIncomingIntent(intent)
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    return when (keyCode) {
      KeyEvent.KEYCODE_VOLUME_DOWN -> {
        if (viewModel.dispatchVolumeKeyStep(1)) true else super.onKeyDown(keyCode, event)
      }
      KeyEvent.KEYCODE_VOLUME_UP -> {
        if (viewModel.dispatchVolumeKeyStep(-1)) true else super.onKeyDown(keyCode, event)
      }
      else -> super.onKeyDown(keyCode, event)
    }
  }

  private fun handleIncomingIntent(intent: Intent?) {
    val action = intent?.action ?: return
    if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND) return

    val uri: Uri = when (action) {
      Intent.ACTION_SEND -> {
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
          ?: intent.data
          ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
      }
      else -> {
        intent.data
          ?: IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
          ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
      }
    } ?: return

    val titleHint = intent.getStringExtra(KomaTlBridge.EXTRA_CHAPTER_TITLE)
      ?: intent.getStringExtra(Intent.EXTRA_TITLE)
      ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)

    val isFromKomaTl = KomaTlBridge.isKomaTlOrTemporaryUri(
      uri = uri,
      action = action,
      referrerPackage = referrer?.host,
      titleExtra = titleHint,
    )

    if (!isFromKomaTl) {
      runCatching {
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }

    viewModel.selectTab(KomaTab.LOCAL)
    viewModel.importIncomingArchiveAndOpen(
      uri = uri,
      titleHint = titleHint,
      isFromKomaTl = isFromKomaTl,
    )
  }
}

@Composable
fun KomaVaultApp(viewModel: KomaVaultViewModel) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var showSplash by rememberSaveable { mutableStateOf(true) }
  var showDynamicLabs by rememberSaveable { mutableStateOf(false) }

  val remoteConfig by EclipseRemoteManager.config.collectAsStateWithLifecycle()
  val enabledLabsCount = remember(remoteConfig.dynamicModules) {
    remoteConfig.dynamicModules.count { it.enabled }
  }
  val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
  val activeReader by viewModel.activeReader.collectAsStateWithLifecycle()
  val offlineSession by viewModel.offlineSession.collectAsStateWithLifecycle()
  val savedSites by viewModel.savedSites.collectAsStateWithLifecycle()
  val webHistory by viewModel.webHistory.collectAsStateWithLifecycle()
  val bookmarkedHistory by viewModel.bookmarkedHistory.collectAsStateWithLifecycle()
  val latestWebVisit by viewModel.latestWebVisit.collectAsStateWithLifecycle()
  val localComics by viewModel.localComics.collectAsStateWithLifecycle()
  val continueReading by viewModel.continueReadingComics.collectAsStateWithLifecycle()
  val blockedDomains by viewModel.blockedDomains.collectAsStateWithLifecycle()
  val prefs by viewModel.prefs.collectAsStateWithLifecycle()
  val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
  val isLoadingComic by viewModel.isLoadingComic.collectAsStateWithLifecycle()
  val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
  val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
  val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
  val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
  val readerErrorDialog by viewModel.readerErrorDialog.collectAsStateWithLifecycle()

  var pendingInstallApk by remember { mutableStateOf<File?>(null) }

  val bookmarkedUrlSet = remember(bookmarkedHistory) {
    bookmarkedHistory.map { it.url }.toHashSet()
  }
  val savedSiteDomainSet = remember(savedSites) {
    savedSites.map { AdShieldEngine.extractDomain(it.url) }.filter { it.isNotBlank() }.toHashSet()
  }
  val pinnedSites = remember(savedSites) { savedSites.filter { it.isPinned } }

  fun launchApkInstaller(apkFile: File) {
    try {
      val installIntent = GithubUpdaterService.buildInstallApkIntent(context, apkFile)
      context.startActivity(installIntent)
    } catch (_: ActivityNotFoundException) {
      scope.launch {
        snackbarHostState.showSnackbar("No Android Package Installer found on this device")
      }
    } catch (e: Exception) {
      scope.launch {
        snackbarHostState.showSnackbar(e.message ?: "Could not launch update installer")
      }
    }
  }

  val installPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) {
    val apk = pendingInstallApk
    if (context.packageManager.canRequestPackageInstalls()) {
      viewModel.setInstallPermissionRequired(false)
      if (apk != null && apk.exists()) {
        pendingInstallApk = null
        launchApkInstaller(apk)
      }
    } else {
      viewModel.setInstallPermissionRequired(true)
    }
  }

  fun requestInstallApk(apkFile: File) {
    if (!apkFile.exists()) {
      scope.launch { snackbarHostState.showSnackbar("Downloaded APK not found — please tap Retry") }
      return
    }
    if (context.packageManager.canRequestPackageInstalls()) {
      viewModel.setInstallPermissionRequired(false)
      launchApkInstaller(apkFile)
    } else {
      pendingInstallApk = apkFile
      viewModel.setInstallPermissionRequired(true)
      try {
        installPermissionLauncher.launch(
          GithubUpdaterService.buildInstallPermissionSettingsIntent(context)
        )
      } catch (_: ActivityNotFoundException) {
        scope.launch {
          snackbarHostState.showSnackbar("Enable 'Install unknown apps' for Yomi in Android Settings")
        }
      }
    }
  }

  LaunchedEffect(Unit) {
    viewModel.snackbars.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  LaunchedEffect(Unit) {
    viewModel.installApkEvents.collect { apkFile ->
      requestInstallApk(apkFile)
    }
  }

  LaunchedEffect(Unit) {
    viewModel.sendToKomaTlEvents.collect { payload ->
      try {
        KomaTlBridge.launchKomaTlImport(context, payload)
      } catch (_: ActivityNotFoundException) {
        snackbarHostState.showSnackbar(context.getString(R.string.komatl_not_installed))
      } catch (e: Exception) {
        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.komatl_not_installed))
      }
    }
  }

  // Scoped-storage SAF launchers
  val folderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree()
  ) { treeUri ->
    if (treeUri != null) {
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          treeUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      }
      viewModel.importFolder(treeUri)
    }
  }

  val filePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments()
  ) { uris ->
    if (uris.isNotEmpty()) {
      uris.forEach { uri ->
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
      }
      viewModel.importFiles(uris)
    }
  }

  val exportBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    if (uri != null) viewModel.exportJsonBackup(uri)
  }

  val importBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) viewModel.importJsonBackup(uri)
  }

  BackHandler(enabled = activeReader is ActiveReader.None && selectedTab != KomaTab.WEB) {
    viewModel.selectTab(KomaTab.WEB)
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    when (val reader = activeReader) {
      is ActiveReader.Web -> {
        WebReaderScreen(
          initialUrl = reader.initialUrl,
          globalShieldEnabled = prefs.adShieldEnabled,
          domainRules = blockedDomains,
          savedSiteDomains = savedSiteDomainSet,
          bookmarkedUrls = bookmarkedUrlSet,
          dimmerAlpha = prefs.readerDimmerAlpha,
          onSetDimmerAlpha = { viewModel.setReaderDimmerAlpha(it) },
          onRecordHistory = { url, title -> viewModel.recordWebVisit(url, title) },
          onToggleBookmark = { url, title -> viewModel.toggleBookmark(url, title) },
          onToggleDomainWhitelist = { domain, whitelisted ->
            viewModel.toggleDomainWhitelist(domain, whitelisted)
          },
          onAllowSite = { name, originUrl ->
            viewModel.saveSite(name = name, url = originUrl, category = "Other")
          },
          onClose = { viewModel.closeActiveReader() },
        )
      }

      is ActiveReader.Offline -> {
        val session = offlineSession
        if (session != null) {
          OfflineReaderScreen(
            session = session,
            keepScreenOn = prefs.keepScreenOn,
            volumeKeyNavEnabled = prefs.volumeKeyNavigation,
            autoCropBorders = prefs.autoCropBorders,
            dualPageInLandscape = prefs.dualPageInLandscape,
            offsetCoverPage = prefs.offsetCoverPage,
            volumeKeySteps = viewModel.volumeKeyStep,
            onToggleKeepScreenOn = { viewModel.setKeepScreenOn(it) },
            onToggleVolumeKeyNav = { viewModel.setVolumeKeyNavigation(it) },
            onToggleAutoCropBorders = { viewModel.setAutoCropBorders(it) },
            onToggleDualPageInLandscape = { viewModel.setDualPageInLandscape(it) },
            onToggleOffsetCoverPage = { viewModel.setOffsetCoverPage(it) },
            onProgressChanged = { page, total, mode ->
              viewModel.updateComicProgress(session.comic.id, page, total, mode)
            },
            onTranslateInKomaTl = { comic -> viewModel.sendComicToKomaTl(comic) },
            onClose = { viewModel.closeActiveReader() },
          )
        }
      }

      ActiveReader.None -> {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val useRail = maxWidth >= 600.dp

          Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
              KomaVaultTopBar(
                onSearchClick = {
                  if (selectedTab != KomaTab.LOCAL) {
                    viewModel.selectTab(KomaTab.WEB)
                  }
                },
                onSettingsClick = { viewModel.selectTab(KomaTab.SETTINGS) },
              )
            },
            snackbarHost = {
              SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (useRail) 12.dp else 88.dp),
              )
            },
          ) { innerPadding ->
            Row(
              modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            ) {
              if (useRail) {
                KomaVaultNavigationRail(
                  selectedTab = selectedTab,
                  onSelectTab = { viewModel.selectTab(it) },
                )
              }

              Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                  KomaTab.WEB -> WebHubScreen(
                    savedSites = savedSites,
                    bookmarkedChapters = bookmarkedHistory,
                    latestWebVisit = latestWebVisit,
                    adShieldEnabled = prefs.adShieldEnabled,
                    onOpenUrl = { viewModel.openWebUrl(it) },
                    onSaveSite = { id, name, url, cat, pinned ->
                      viewModel.saveSite(id, name, url, cat, pinned)
                    },
                    onTogglePinSite = { viewModel.togglePinSite(it) },
                    onDeleteSite = { viewModel.deleteSite(it) },
                    onJumpToLocalFolders = { viewModel.selectTab(KomaTab.LOCAL) },
                    onOpenSavedTab = { viewModel.selectTab(KomaTab.SAVED) },
                  )

                  KomaTab.LOCAL -> LocalLibraryScreen(
                    allComics = localComics,
                    continueReading = continueReading,
                    isImporting = isImporting,
                    isOpeningComic = isLoadingComic,
                    onImportFolderClick = { folderPickerLauncher.launch(null) },
                    onImportFilesClick = {
                      filePickerLauncher.launch(
                        arrayOf(
                          "application/pdf",
                          "application/zip",
                          "application/x-cbz",
                          "application/vnd.comicbook+zip",
                          "application/x-cbr",
                          "application/vnd.comicbook-rar",
                          "application/x-rar-compressed",
                          "application/octet-stream",
                          "*/*",
                        )
                      )
                    },
                    onOpenComic = { viewModel.openLocalComic(it) },
                    onTranslateInKomaTl = { viewModel.sendComicToKomaTl(it) },
                    onDeleteComic = { viewModel.deleteLocalComic(it) },
                  )

                  KomaTab.HISTORIES -> HistoriesScreen(
                    webHistory = webHistory,
                    recentLocalComics = continueReading,
                    onOpenWebUrl = { viewModel.openWebUrl(it) },
                    onOpenLocalComic = { viewModel.openLocalComic(it) },
                    onToggleBookmark = { url, title -> viewModel.toggleBookmark(url, title) },
                    onDeleteHistoryItem = { viewModel.deleteHistoryItem(it) },
                    onClearHistory = { viewModel.clearUnbookmarkedHistory() },
                  )

                  KomaTab.SAVED -> SavedScreen(
                    bookmarkedChapters = bookmarkedHistory,
                    pinnedSites = pinnedSites,
                    onOpenWebUrl = { viewModel.openWebUrl(it) },
                    onToggleBookmark = { url, title -> viewModel.toggleBookmark(url, title) },
                  )

                  KomaTab.SETTINGS -> SettingsScreen(
                    prefs = prefs,
                    domainRules = blockedDomains,
                    isSyncing = isSyncing,
                    isCheckingUpdate = isCheckingUpdate,
                    onSelectTheme = { viewModel.setThemePreset(it) },
                    onSignInGoogle = { viewModel.signInWithGoogle(context) },
                    onSyncNow = { viewModel.syncNow() },
                    onSignOutGoogle = { viewModel.signOutGoogle() },
                    onSaveGistConfig = { token, id -> viewModel.saveGistConfig(token, id) },
                    onPushGist = { viewModel.pushGistBackup() },
                    onPullGist = { viewModel.pullGistBackup() },
                    onExportJsonClick = { exportBackupLauncher.launch("komavault_backup.json") },
                    onImportJsonClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                    onToggleAdShield = { viewModel.setAdShieldEnabled(it) },
                    onAddBlockedDomain = { viewModel.addCustomBlockedDomain(it) },
                    onRemoveDomainRule = { viewModel.removeDomainRule(it) },
                    onToggleKeepScreenOn = { viewModel.setKeepScreenOn(it) },
                    onToggleVolumeKeys = { viewModel.setVolumeKeyNavigation(it) },
                    onToggleAutoCropBorders = { viewModel.setAutoCropBorders(it) },
                    onToggleDualPageInLandscape = { viewModel.setDualPageInLandscape(it) },
                    onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                    enabledLabsCount = enabledLabsCount,
                    onOpenDynamicLabs = { showDynamicLabs = true },
                  )
                }

                if (!useRail) {
                  KomaVaultFloatingDock(
                    selectedTab = selectedTab,
                    onSelectTab = { viewModel.selectTab(it) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                  )
                }
              }
            }
          }
        }
      }
    }

    if (activeReader !is ActiveReader.None) {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 20.dp),
      )
    }

    // Non-crashing RAR5 / file open info dialog
    readerErrorDialog?.let { err ->
      AlertDialog(
        onDismissRequest = { viewModel.dismissReaderErrorDialog() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(err.title, color = MaterialTheme.colorScheme.onSurface) },
        text = { Text(err.message, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
          TextButton(onClick = { viewModel.dismissReaderErrorDialog() }) {
            Text("OK", color = MaterialTheme.colorScheme.primary)
          }
        },
      )
    }

    // Global In-App GitHub Release Auto-Updater Dialog (Direct APK Download + Install)
    availableUpdate?.let { update ->
      KomaVaultUpdateDialog(
        updateInfo = update,
        downloadState = updateDownloadState,
        onStartDownload = { viewModel.startInAppUpdateDownload(update) },
        onInstallApk = { apkFile -> requestInstallApk(apkFile) },
        onCancelDownload = { viewModel.cancelInAppUpdateDownload() },
        onDismiss = { viewModel.dismissUpdateDialog() },
      )
    }

    if (showDynamicLabs && activeReader is ActiveReader.None) {
      DynamicLabsScreen(
        modules = remoteConfig.dynamicModules,
        onClose = { showDynamicLabs = false },
      )
    }

    if (showSplash) {
      KomaVaultSplashScreen(
        onFinished = { showSplash = false },
      )
    }
  }
}
