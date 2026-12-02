package com.example.ui.web

import android.annotation.SuppressLint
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.local.BlockedDomainEntity
import com.example.data.service.AdShieldEngine
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface900
import com.example.ui.theme.Surface950
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebReaderScreen(
  initialUrl: String,
  globalShieldEnabled: Boolean,
  domainRules: List<BlockedDomainEntity>,
  bookmarkedUrls: Set<String>,
  dimmerAlpha: Float,
  onSetDimmerAlpha: (Float) -> Unit,
  onRecordHistory: (url: String, title: String) -> Unit,
  onToggleBookmark: (url: String, title: String) -> Unit,
  onToggleDomainWhitelist: (domain: String, currentlyWhitelisted: Boolean) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var currentUrl by remember { mutableStateOf(initialUrl) }
  var urlBarText by remember { mutableStateOf(initialUrl) }
  var pageTitle by remember { mutableStateOf(AdShieldEngine.extractDomain(initialUrl)) }
  var loadProgress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var desktopMode by remember { mutableStateOf(false) }
  var blockedCount by remember { mutableIntStateOf(0) }
  var toolbarVisible by remember { mutableStateOf(true) }
  var localDimmer by remember(dimmerAlpha) { mutableFloatStateOf(dimmerAlpha) }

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
  val isBookmarked = currentUrl in bookmarkedUrls

  val shieldEffectiveRef by rememberUpdatedState(isShieldEffective)
  val customBlockedRef by rememberUpdatedState(customBlockedSet)
  val whitelistedRef by rememberUpdatedState(whitelistedSet)
  val currentDomainRef by rememberUpdatedState(currentDomain)

  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  BackHandler {
    val wv = webViewRef
    if (wv != null && wv.canGoBack()) {
      wv.goBack()
    } else {
      onClose()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      runCatching { CookieManager.getInstance().flush() }
      webViewRef?.apply {
        stopLoading()
        destroy()
      }
      webViewRef = null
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
    wv.reload()
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Surface950),
  ) {
    AndroidView(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
      factory = { context ->
        WebView(context).apply {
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

          setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val delta = scrollY - oldScrollY
            if (delta > 28 && toolbarVisible && scrollY > 120) {
              toolbarVisible = false
            } else if (delta < -20 && !toolbarVisible) {
              toolbarVisible = true
            }
          }

          webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
              loadProgress = newProgress
              isLoading = newProgress < 100
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
              val clean = title?.trim().orEmpty()
              if (clean.isNotEmpty()) {
                pageTitle = clean
                view?.url?.let { activeUrl -> onRecordHistory(activeUrl, clean) }
              }
            }
          }

          webViewClient = object : WebViewClient() {
            // Layer 1: Network Request Blocker
            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?,
            ): WebResourceResponse? {
              val reqUrl = request?.url?.toString() ?: return null
              if (shieldEffectiveRef &&
                AdShieldEngine.shouldBlockRequest(
                  requestUrl = reqUrl,
                  pageDomain = currentDomainRef,
                  customBlockedDomains = customBlockedRef,
                  whitelistedDomains = whitelistedRef,
                )
              ) {
                blockedCount++
                return AdShieldEngine.emptyBlockedResponse()
              }
              return super.shouldInterceptRequest(view, request)
            }

            // Layer 2: Strict Popup & Redirect Guard (never hand off to Chrome)
            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest?,
            ): Boolean {
              val targetUrl = request?.url?.toString() ?: return true
              val blocked = AdShieldEngine.shouldBlockNavigation(
                targetUrl = targetUrl,
                currentPageDomain = currentDomainRef,
                shieldActive = shieldEffectiveRef,
                customBlockedDomains = customBlockedRef,
                whitelistedDomains = whitelistedRef,
              )
              if (blocked) {
                blockedCount++
                return true
              }
              return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
              super.onPageStarted(view, url, favicon)
              if (!url.isNullOrBlank()) {
                currentUrl = url
                urlBarText = url
              }
              canGoBack = view?.canGoBack() == true
              canGoForward = view?.canGoForward() == true
            }

            // Layer 3: Non-destructive Cosmetic Ad Hider
            override fun onPageFinished(view: WebView?, url: String?) {
              super.onPageFinished(view, url)
              isLoading = false
              canGoBack = view?.canGoBack() == true
              canGoForward = view?.canGoForward() == true
              if (!url.isNullOrBlank()) {
                currentUrl = url
                urlBarText = url
                val title = view?.title?.trim().orEmpty().ifBlank { AdShieldEngine.extractDomain(url) }
                pageTitle = title
                onRecordHistory(url, title)
              }
              if (shieldEffectiveRef) {
                view?.evaluateJavascript(AdShieldEngine.cosmeticAdHiderScript, null)
              }
              runCatching { CookieManager.getInstance().flush() }
            }
          }

          loadUrl(initialUrl)
          webViewRef = this
        }
      },
    )

    // Eye-Care Reader Dimmer overlay (non-blocking touch pass-through via color overlay box?
    // Keep clickable=false so scroll & tap pass straight through to WebView!)
    if (localDimmer > 0.01f) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = localDimmer)),
      )
    }

    // Auto-hiding Top Immersive URL & Shield Toolbar
    AnimatedVisibility(
      visible = toolbarVisible,
      enter = slideInVertically { -it },
      exit = slideOutVertically { -it },
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Surface900.copy(alpha = 0.96f),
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

            // Editable URL bar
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
                    webViewRef?.loadUrl(target)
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
                    webViewRef?.reload()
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

          if (isLoading && loadProgress in 1..99) {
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

    // Auto-hiding Bottom Reader Controls Bar
    AnimatedVisibility(
      visible = toolbarVisible,
      enter = slideInVertically { it },
      exit = slideOutVertically { it },
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Surface900.copy(alpha = 0.96f),
        border = BorderStroke(0.5.dp, Zinc800),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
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
}
