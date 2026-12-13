package com.example.ui.web

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PublicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.R
import com.example.data.local.BlockedDomainEntity
import com.example.data.service.AdShieldEngine
import com.example.data.service.AnimeMangaSiteFilter
import com.example.data.service.EclipseRemoteManager
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo600
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface800
import com.example.ui.theme.Surface900
import com.example.ui.theme.Surface950
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc700
import com.example.ui.theme.Zinc800

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebReaderScreen(
  initialUrl: String,
  globalShieldEnabled: Boolean,
  domainRules: List<BlockedDomainEntity>,
  savedSiteDomains: Set<String>,
  bookmarkedUrls: Set<String>,
  dimmerAlpha: Float,
  onSetDimmerAlpha: (Float) -> Unit,
  onRecordHistory: (url: String, title: String) -> Unit,
  onToggleBookmark: (url: String, title: String) -> Unit,
  onToggleDomainWhitelist: (domain: String, currentlyWhitelisted: Boolean) -> Unit,
  onAllowSite: (name: String, originUrl: String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var sessionAllowedDomains by remember { mutableStateOf<Set<String>>(emptySet()) }
  val sessionAllowedImmediate = remember { java.util.concurrent.CopyOnWriteArraySet<String>() }
  val allowedUserDomains = remember(savedSiteDomains, sessionAllowedDomains) {
    savedSiteDomains + sessionAllowedDomains
  }

  var currentUrl by remember { mutableStateOf(initialUrl) }
  var urlBarText by remember { mutableStateOf(initialUrl) }
  var pageTitle by remember { mutableStateOf(AdShieldEngine.extractDomain(initialUrl)) }
  var loadProgress by remember { mutableIntStateOf(0) }
  var blockedNonAnimeUrl by remember {
    mutableStateOf(
      if (AnimeMangaSiteFilter.isAllowedUrl(initialUrl, savedSiteDomains)) null else initialUrl
    )
  }
  var isLoading by remember { mutableStateOf(blockedNonAnimeUrl == null) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val hostView = LocalView.current

  var desktopMode by remember { mutableStateOf(false) }
  var blockedCount by remember { mutableIntStateOf(0) }
  var isFullScreen by remember { mutableStateOf(false) }
  var localDimmer by remember(dimmerAlpha) { mutableFloatStateOf(dimmerAlpha) }

  val effectiveFullScreen = isFullScreen && blockedNonAnimeUrl == null

  val remoteConfig by EclipseRemoteManager.config.collectAsStateWithLifecycle()
  val remoteStrictAdblockEnabled = remember(remoteConfig) {
    EclipseRemoteManager.isFeatureEnabled("enable_adblock_strict", true)
  }

  val customBlockedSet = remember(domainRules) {
    domainRules.filter { !it.isWhitelisted }.map { it.domain }.toHashSet()
  }
  val whitelistedSet = remember(domainRules) {
    domainRules.filter { it.isWhitelisted }.map { it.domain }.toHashSet()
  }
  val currentDomain = remember(currentUrl) { AdShieldEngine.extractDomain(currentUrl) }
  val isCurrentDomainWhitelisted = remember(currentDomain, whitelistedSet) {
    AdShieldEngine.isDomainWhitelisted(currentDomain, whitelistedSet)
  }
  val isShieldEffective = globalShieldEnabled && !isCurrentDomainWhitelisted
  val isStrictJsShieldEffective = isShieldEffective && remoteStrictAdblockEnabled
  val isBookmarked = currentUrl in bookmarkedUrls

  val shieldEffectiveRef by rememberUpdatedState(isShieldEffective)
  val customBlockedRef by rememberUpdatedState(customBlockedSet)
  val remoteStrictRef by rememberUpdatedState(remoteStrictAdblockEnabled)
  val whitelistedRef by rememberUpdatedState(whitelistedSet)
  val currentDomainRef by rememberUpdatedState(currentDomain)
  val allowedUserDomainsRef by rememberUpdatedState(allowedUserDomains)

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var docStartScriptHandler by remember { mutableStateOf<ScriptHandler?>(null) }
  var docStartShieldActive by remember { mutableStateOf(false) }

  BackHandler {
    val wv = webViewRef
    if (blockedNonAnimeUrl != null) {
      val activeWebUrl = wv?.url.orEmpty()
      if (wv != null && activeWebUrl.isNotBlank() && activeWebUrl != "about:blank" &&
        AnimeMangaSiteFilter.isAllowedUrl(activeWebUrl, allowedUserDomains)
      ) {
        blockedNonAnimeUrl = null
        currentUrl = activeWebUrl
        urlBarText = activeWebUrl
      } else {
        onClose()
      }
    } else if (wv != null && wv.canGoBack()) {
      wv.goBack()
    } else if (isFullScreen) {
      isFullScreen = false
    } else {
      onClose()
    }
  }

  LaunchedEffect(effectiveFullScreen) {
    val window = context.findActivity()?.window ?: return@LaunchedEffect
    val controller = WindowCompat.getInsetsController(window, hostView)
    if (effectiveFullScreen) {
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      context.findActivity()?.window?.let { window ->
        runCatching {
          WindowCompat.getInsetsController(window, hostView)
            .show(WindowInsetsCompat.Type.systemBars())
        }
      }
      docStartScriptHandler?.let { handler -> runCatching { handler.remove() } }
      docStartScriptHandler = null
      runCatching { CookieManager.getInstance().flush() }
      webViewRef?.apply {
        stopLoading()
        destroy()
      }
      webViewRef = null
    }
  }

  // Keep zero-flash document-start JS shield in sync with global/per-domain shield & Eclipse remote strict flag
  LaunchedEffect(webViewRef, isStrictJsShieldEffective) {
    val wv = webViewRef ?: return@LaunchedEffect
    if (isStrictJsShieldEffective == docStartShieldActive) return@LaunchedEffect
    docStartScriptHandler?.let { handler ->
      runCatching { handler.remove() }
      docStartScriptHandler = null
    }
    if (isStrictJsShieldEffective &&
      WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    ) {
      docStartScriptHandler = runCatching {
        WebViewCompat.addDocumentStartJavaScript(
          wv,
          AdShieldEngine.documentStartAdShieldScript,
          setOf("*"),
        )
      }.getOrNull()
      docStartShieldActive = docStartScriptHandler != null
    } else {
      docStartShieldActive = false
    }
  }

  LaunchedEffect(desktopMode) {
    val wv = webViewRef ?: return@LaunchedEffect
    wv.settings.userAgentString = if (desktopMode) {
      AdShieldEngine.DESKTOP_CHROME_USER_AGENT
    } else {
      AdShieldEngine.MOBILE_CHROME_USER_AGENT
    }
    wv.settings.useWideViewPort = true
    wv.settings.loadWithOverviewMode = true
    if (blockedNonAnimeUrl == null) {
      wv.reload()
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Surface950),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Steady Top URL & Shield Toolbar (hidden only in Full-Screen Mode)
      if (!effectiveFullScreen) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = Surface900,
          border = BorderStroke(0.5.dp, Zinc800),
        ) {
          Column(modifier = Modifier.statusBarsPadding()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("web_reader_close_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = stringResource(R.string.cd_close),
                  tint = Zinc100,
                )
              }

              // Editable URL bar (supports direct URLs & Brave Search safesearch=off)
              Surface(
                modifier = Modifier.weight(1f),
                color = Surface700,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Zinc800),
              ) {
                BasicTextField(
                  value = urlBarText,
                  onValueChange = { urlBarText = it },
                  singleLine = true,
                  textStyle = MaterialTheme.typography.labelMedium.copy(color = Zinc100),
                  cursorBrush = SolidColor(Indigo400),
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                  keyboardActions = KeyboardActions(
                    onGo = {
                      val target = AdShieldEngine.resolveUserInputToUrl(urlBarText)
                      currentUrl = target
                      urlBarText = target
                      if (AnimeMangaSiteFilter.isAllowedUrl(target, allowedUserDomains)) {
                        blockedNonAnimeUrl = null
                        isLoading = true
                        webViewRef?.loadUrl(target)
                      } else {
                        blockedNonAnimeUrl = target
                        isLoading = false
                      }
                    }
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("web_reader_url_bar"),
                )
              }

              // 1-tap Shield Toggle Chip (pauses/whitelists current domain e.g. for Cloudflare)
              Surface(
                color = if (isShieldEffective) Emerald500.copy(alpha = 0.18f) else Surface700,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                  1.dp,
                  if (isShieldEffective) Emerald500.copy(alpha = 0.45f) else Zinc800,
                ),
                modifier = Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    if (currentDomain.isNotBlank()) {
                      onToggleDomainWhitelist(currentDomain, isCurrentDomainWhitelisted)
                      if (blockedNonAnimeUrl == null) {
                        webViewRef?.reload()
                      }
                    }
                  }
                  .testTag("web_reader_shield_chip"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "Toggle Ad Shield",
                    tint = if (isShieldEffective) Emerald400 else Zinc500,
                    modifier = Modifier.size(15.dp),
                  )
                  Text(
                    text = if (isShieldEffective) {
                      stringResource(R.string.reader_shield_label, blockedCount)
                    } else {
                      stringResource(R.string.reader_shield_paused)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isShieldEffective) Emerald400 else Zinc400,
                  )
                }
              }
            }

            if (isLoading && loadProgress in 1..99 && blockedNonAnimeUrl == null) {
              LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(2.dp),
                color = Indigo400,
                trackColor = Surface700,
              )
            }
          }
        }
      }

      // Main WebView Viewport — completely steady in normal mode, 100% full-screen when toggled ON
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
      ) {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { ctx ->
            WebView(ctx).apply {
              layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
              setBackgroundColor(android.graphics.Color.parseColor("#09090B"))

              settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                allowFileAccess = false
                allowContentAccess = false
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = AdShieldEngine.MOBILE_CHROME_USER_AGENT
              }

              val webViewInstance = this
              CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webViewInstance, true)
              }

              // Layer 1: Zero-flash document-start JavaScript registered BEFORE first loadUrl
              if (isStrictJsShieldEffective &&
                WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
              ) {
                val handler = runCatching {
                  WebViewCompat.addDocumentStartJavaScript(
                    webViewInstance,
                    AdShieldEngine.documentStartAdShieldScript,
                    setOf("*"),
                  )
                }.getOrNull()
                docStartScriptHandler = handler
                docStartShieldActive = handler != null
              }

          webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
              loadProgress = newProgress
              isLoading = newProgress < 100
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
              if (blockedNonAnimeUrl != null) return
              val clean = title?.trim().orEmpty()
              val activeUrl = view?.url.orEmpty()
              if (clean.isNotEmpty() &&
                activeUrl.isNotBlank() &&
                AnimeMangaSiteFilter.isAllowedUrl(activeUrl, allowedUserDomainsRef)
              ) {
                pageTitle = clean
                onRecordHistory(activeUrl, clean)
              }
            }
          }

          webViewClient = object : WebViewClient() {
            // Layer 2: Network Request Blocker (Built-in + User + Live Eclipse Remote Domains)
            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?,
            ): WebResourceResponse? {
              val reqUrl = request?.url?.toString() ?: return null
              val liveStrictEnabled = EclipseRemoteManager.isFeatureEnabled("enable_adblock_strict", true)
              val liveRemoteDomains = AdShieldEngine.getCachedRemoteBlockedDomains(
                EclipseRemoteManager.getVar("blocked_ad_domains", ""),
              )
              if (shieldEffectiveRef &&
                AdShieldEngine.shouldBlockRequest(
                  requestUrl = reqUrl,
                  pageDomain = currentDomainRef,
                  customBlockedDomains = customBlockedRef,
                  whitelistedDomains = whitelistedRef,
                  remoteBlockedDomains = liveRemoteDomains,
                  strictBlockingEnabled = liveStrictEnabled,
                )
              ) {
                view?.post { blockedCount++ }
                return AdShieldEngine.emptyBlockedResponse()
              }
              return super.shouldInterceptRequest(view, request)
            }

            // Layer 3: Strict Popup/Redirect Guard + Live Eclipse Remote Domains + Anime/Manga-Only Filter
            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest?,
            ): Boolean {
              val targetUrl = request?.url?.toString() ?: return true
              val liveStrictEnabled = EclipseRemoteManager.isFeatureEnabled("enable_adblock_strict", true)
              val liveRemoteDomains = AdShieldEngine.getCachedRemoteBlockedDomains(
                EclipseRemoteManager.getVar("blocked_ad_domains", ""),
              )
              val adBlocked = AdShieldEngine.shouldBlockNavigation(
                targetUrl = targetUrl,
                currentPageDomain = currentDomainRef,
                shieldActive = shieldEffectiveRef,
                customBlockedDomains = customBlockedRef,
                whitelistedDomains = whitelistedRef,
                remoteBlockedDomains = liveRemoteDomains,
                strictBlockingEnabled = liveStrictEnabled,
              )
              if (adBlocked) {
                blockedCount++
                return true
              }

              val isMainFrame = request.isForMainFrame
              if (isMainFrame &&
                !AnimeMangaSiteFilter.isAllowedUrl(targetUrl, allowedUserDomainsRef + sessionAllowedImmediate)
              ) {
                blockedNonAnimeUrl = targetUrl
                currentUrl = targetUrl
                urlBarText = targetUrl
                isLoading = false
                return true
              }

              blockedNonAnimeUrl = null
              return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
              super.onPageStarted(view, url, favicon)
              if (!url.isNullOrBlank()) {
                if (!AnimeMangaSiteFilter.isAllowedUrl(url, allowedUserDomainsRef + sessionAllowedImmediate)) {
                  view?.stopLoading()
                  blockedNonAnimeUrl = url
                  currentUrl = url
                  urlBarText = url
                  isLoading = false
                  return
                }
                blockedNonAnimeUrl = null
                currentUrl = url
                urlBarText = url
              }
              canGoBack = view?.canGoBack() == true
              canGoForward = view?.canGoForward() == true
            }

            // Layer 4: Fallback Non-destructive Cosmetic Ad Hider
            override fun onPageFinished(view: WebView?, url: String?) {
              super.onPageFinished(view, url)
              isLoading = false
              canGoBack = view?.canGoBack() == true
              canGoForward = view?.canGoForward() == true
              if (blockedNonAnimeUrl != null) return
              if (!url.isNullOrBlank() &&
                AnimeMangaSiteFilter.isAllowedUrl(url, allowedUserDomainsRef)
              ) {
                currentUrl = url
                urlBarText = url
                val title = view?.title?.trim().orEmpty().ifBlank { AdShieldEngine.extractDomain(url) }
                pageTitle = title
                onRecordHistory(url, title)
              }
              if (shieldEffectiveRef && remoteStrictRef) {
                view?.evaluateJavascript(AdShieldEngine.cosmeticAdHiderScript, null)
              }
              runCatching { CookieManager.getInstance().flush() }
            }
          }

          if (blockedNonAnimeUrl == null) {
            loadUrl(initialUrl)
          }
          webViewRef = this
        }
      },
    )

        // Eye-Care Reader Dimmer overlay (non-blocking touch pass-through)
        if (localDimmer > 0.01f && blockedNonAnimeUrl == null) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = localDimmer)),
          )
        }

        // Clean #09090B "Anime & Manga Only" Screen when a non-anime/manga website is blocked
        blockedNonAnimeUrl?.let { blockedUrl ->
          val blockedDomain = remember(blockedUrl) {
            AdShieldEngine.extractDomain(blockedUrl).ifBlank { blockedUrl }
          }
          AnimeMangaOnlyBlockedOverlay(
            blockedDomain = blockedDomain,
            onBackToSources = onClose,
            onAllowThisSite = {
              val domain = AdShieldEngine.extractDomain(blockedUrl)
              val originUrl = AnimeMangaSiteFilter.extractOriginUrl(blockedUrl)
              val siteName = AnimeMangaSiteFilter.suggestedSiteName(blockedUrl)
              if (domain.isNotBlank()) {
                sessionAllowedImmediate.add(domain)
                sessionAllowedDomains = sessionAllowedDomains + domain
              }
              onAllowSite(siteName, originUrl)
              blockedNonAnimeUrl = null
              isLoading = true
              currentUrl = blockedUrl
              urlBarText = blockedUrl
              webViewRef?.loadUrl(blockedUrl)
            },
          )
        }
      }

      // Steady Bottom Reader Controls Bar (hidden in Full-Screen Mode or while blocked screen is active)
      if (!effectiveFullScreen && blockedNonAnimeUrl == null) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = Surface900,
          border = BorderStroke(0.5.dp, Zinc800),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { webViewRef?.goBack() },
              enabled = canGoBack,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = if (canGoBack) Zinc100 else Zinc500,
              )
            }
            IconButton(
              onClick = { webViewRef?.goForward() },
              enabled = canGoForward,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Forward",
                tint = if (canGoForward) Zinc100 else Zinc500,
              )
            }
            IconButton(
              onClick = { onToggleBookmark(currentUrl, pageTitle) },
              modifier = Modifier.testTag("web_reader_bookmark_button"),
            ) {
              Icon(
                imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                contentDescription = "Bookmark Chapter",
                tint = if (isBookmarked) Amber400 else Zinc100,
              )
            }
            IconButton(
              onClick = {
                val next = when {
                  localDimmer < 0.1f -> 0.25f
                  localDimmer < 0.35f -> 0.45f
                  else -> 0f
                }
                localDimmer = next
                onSetDimmerAlpha(next)
              },
              modifier = Modifier.testTag("web_reader_dimmer_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.BrightnessLow,
                contentDescription = stringResource(R.string.reader_dimmer),
                tint = if (localDimmer > 0.05f) Amber400 else Zinc100,
              )
            }
            IconButton(
              onClick = { desktopMode = !desktopMode },
              modifier = Modifier.testTag("web_reader_desktop_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Computer,
                contentDescription = stringResource(R.string.reader_desktop_mode),
                tint = if (desktopMode) Sky400 else Zinc100,
              )
            }
            IconButton(
              onClick = { isFullScreen = true },
              modifier = Modifier.testTag("web_reader_fullscreen_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Fullscreen,
                contentDescription = "Full-Screen Mode",
                tint = Zinc100,
              )
            }
            IconButton(
              onClick = { webViewRef?.reload() },
              modifier = Modifier.testTag("web_reader_reload_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Reload",
                tint = Zinc100,
              )
            }
          }
        }
      }
    }

    // Subtle floating 38dp Exit Full-Screen circle in bottom-right corner when Full-Screen Mode is ON
    AnimatedVisibility(
      visible = effectiveFullScreen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 16.dp, bottom = 20.dp),
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .clickable { isFullScreen = false }
          .testTag("web_reader_exit_fullscreen_button"),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          modifier = Modifier.size(38.dp),
          shape = CircleShape,
          color = Color(0xFF18181E).copy(alpha = 0.65f),
          border = BorderStroke(1.dp, Zinc700.copy(alpha = 0.55f)),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.FullscreenExit,
              contentDescription = "Exit Full-Screen",
              tint = Zinc100.copy(alpha = 0.92f),
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@Composable
private fun AnimeMangaOnlyBlockedOverlay(
  blockedDomain: String,
  onBackToSources: () -> Unit,
  onAllowThisSite: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Surface950)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 24.dp, vertical = 32.dp)
      .testTag("anime_manga_only_blocked_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 440.dp),
      color = Surface800,
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(1.dp, Zinc800),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(Indigo600.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.PublicOff,
            contentDescription = stringResource(R.string.blocked_site_title),
            tint = Indigo400,
            modifier = Modifier.size(30.dp),
          )
        }

        Text(
          text = stringResource(R.string.blocked_site_title),
          style = MaterialTheme.typography.headlineSmall,
          color = Zinc100,
          textAlign = TextAlign.Center,
        )

        Surface(
          color = Surface700,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, Zinc700),
        ) {
          Text(
            text = blockedDomain,
            style = MaterialTheme.typography.labelMedium,
            color = Sky400,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }

        Text(
          text = stringResource(R.string.blocked_site_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = Zinc300,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Button(
          onClick = onBackToSources,
          colors = ButtonDefaults.buttonColors(
            containerColor = Indigo600,
            contentColor = Zinc100,
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("blocked_site_back_to_sources_button"),
        ) {
          Text(
            text = stringResource(R.string.blocked_site_back_to_sources),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        OutlinedButton(
          onClick = onAllowThisSite,
          border = BorderStroke(1.dp, Zinc700),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("blocked_site_allow_button"),
        ) {
          Text(
            text = stringResource(R.string.blocked_site_allow_site),
            style = MaterialTheme.typography.labelLarge,
            color = Zinc100,
          )
        }
      }
    }
  }
}
