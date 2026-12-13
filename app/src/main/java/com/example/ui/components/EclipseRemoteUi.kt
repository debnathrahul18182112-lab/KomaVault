package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.service.DynamicModule
import com.example.data.service.EclipseRemoteConfigParser
import com.example.data.service.EclipseRemoteManager
import com.example.data.service.RemoteBanner
import com.example.ui.theme.Amber400
import com.example.ui.theme.Red400

/**
 * Sleek, session-dismissible remote banner card rendered at the top of the home screen
 * when `banner.enabled == true`. Supports severity accent tints (`info`, `warning`, `critical`)
 * and an optional validated action URL.
 */
@Composable
fun RemoteBannerCard(
  banner: RemoteBanner,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!banner.enabled) return
  if (banner.title.isBlank() && banner.message.isBlank()) return

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val severity = banner.severity.lowercase()

  val accentColor = when (severity) {
    "critical" -> Red400
    "warning" -> Amber400
    else -> colorScheme.primary
  }
  val icon = when (severity) {
    "critical" -> Icons.Filled.ErrorOutline
    "warning" -> Icons.Filled.WarningAmber
    else -> Icons.Filled.Info
  }
  val hasSafeActionUrl = EclipseRemoteConfigParser.isSafeWebUrl(banner.actionUrl)

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("eclipse_remote_banner_card"),
    color = colorScheme.surface,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(accentColor.copy(alpha = 0.08f))
        .padding(start = 14.dp, top = 12.dp, end = 6.dp, bottom = 12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .padding(top = 2.dp)
            .size(34.dp)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp),
          )
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .padding(top = 2.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (banner.title.isNotBlank()) {
            Text(
              text = banner.title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (banner.message.isNotBlank()) {
            Text(
              text = banner.message,
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
          if (hasSafeActionUrl) {
            TextButton(
              onClick = {
                val safeUrl = banner.actionUrl.trim()
                if (EclipseRemoteConfigParser.isSafeWebUrl(safeUrl)) {
                  runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                  }
                }
              },
              contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("eclipse_remote_banner_action"),
            ) {
              Text(
                text = stringResource(R.string.remote_banner_open_link),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(15.dp),
              )
            }
          }
        }

        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("eclipse_remote_banner_dismiss"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = stringResource(R.string.cd_close),
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

/**
 * Full-screen opaque dark maintenance overlay wrapping root app content.
 * Blocks interaction when `maintenanceMode == true` and allows retrying via
 * [EclipseRemoteManager.refresh].
 */
@Composable
fun MaintenanceGate(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val remoteConfig by EclipseRemoteManager.config.collectAsStateWithLifecycle()
  val isRefreshing by EclipseRemoteManager.isRefreshing.collectAsStateWithLifecycle()
  val colorScheme = MaterialTheme.colorScheme

  Box(modifier = modifier.fillMaxSize()) {
    content()

    if (remoteConfig.maintenanceMode) {
      BackHandler(enabled = true) {
        // Prevent dismissing maintenance mode via back gesture
      }

      val blockClicks = remember { MutableInteractionSource() }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(colorScheme.background)
          .clickable(
            interactionSource = blockClicks,
            indication = null,
            onClick = {},
          )
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp)
          .testTag("eclipse_maintenance_gate"),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
          color = colorScheme.surface,
          shape = RoundedCornerShape(26.dp),
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
          shadowElevation = 18.dp,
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
                .size(58.dp)
                .clip(CircleShape)
                .background(colorScheme.primary.copy(alpha = 0.16f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.Build,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(28.dp),
              )
            }

            Text(
              text = stringResource(R.string.remote_maintenance_title),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
              color = colorScheme.onSurface,
              textAlign = TextAlign.Center,
            )

            Text(
              text = remoteConfig.maintenanceMessage.ifBlank {
                stringResource(R.string.remote_maintenance_default_message)
              },
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
              onClick = { EclipseRemoteManager.refresh(context) },
              enabled = !isRefreshing,
              shape = CircleShape,
              colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("eclipse_maintenance_retry_button"),
            ) {
              if (isRefreshing) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = stringResource(R.string.remote_maintenance_checking),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.Refresh,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = stringResource(R.string.remote_maintenance_retry),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Dynamic Labs screen listing enabled remote mini-modules from Eclipse Core.
 * Tapping any module opens a sandboxed in-app WebView with a clean top bar and back navigation.
 */
@Composable
fun DynamicLabsScreen(
  modules: List<DynamicModule>,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val enabledModules = remember(modules) { modules.filter { it.enabled } }
  var activeModule by remember { mutableStateOf<DynamicModule?>(null) }

  val currentModule = activeModule
  if (currentModule != null) {
    DynamicModuleWebViewScreen(
      module = currentModule,
      onBack = { activeModule = null },
      modifier = modifier,
    )
    return
  }

  BackHandler { onClose() }

  val colorScheme = MaterialTheme.colorScheme
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colorScheme.background)
      .testTag("eclipse_dynamic_labs_screen"),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = colorScheme.surface,
      border = BorderStroke(0.5.dp, colorScheme.outlineVariant),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(
          onClick = onClose,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("dynamic_labs_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            tint = colorScheme.onSurface,
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.settings_labs_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.settings_labs_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .navigationBarsPadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (enabledModules.isEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            imageVector = Icons.Filled.Science,
            contentDescription = null,
            tint = colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(44.dp),
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = stringResource(R.string.labs_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.labs_empty_desc),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(enabledModules, key = { it.id }) { module ->
            DynamicModuleCard(
              module = module,
              onClick = { activeModule = module },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DynamicModuleCard(
  module: DynamicModule,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isInlineHtml = module.mode.equals("inline_html", ignoreCase = true)

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .testTag("dynamic_module_card_${module.id}"),
    color = colorScheme.surface,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (isInlineHtml) Icons.Filled.Code else Icons.Filled.Public,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = module.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            color = colorScheme.surfaceVariant,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
          ) {
            Text(
              text = if (isInlineHtml) {
                stringResource(R.string.labs_mode_inline)
              } else {
                stringResource(R.string.labs_mode_url)
              },
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
        if (module.description.isNotBlank()) {
          Text(
            text = module.description,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DynamicModuleWebViewScreen(
  module: DynamicModule,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isInlineHtml = module.mode.equals("inline_html", ignoreCase = true)
  val isContentValid = isInlineHtml || EclipseRemoteConfigParser.isSafeWebUrl(module.content)

  var progress by remember(module.id) { mutableIntStateOf(0) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  BackHandler {
    val wv = webViewRef
    if (wv != null && wv.canGoBack()) {
      wv.goBack()
    } else {
      onBack()
    }
  }

  DisposableEffect(module.id) {
    onDispose {
      webViewRef?.let { wv ->
        runCatching {
          wv.stopLoading()
          wv.loadUrl("about:blank")
          wv.clearHistory()
          wv.destroy()
        }
      }
      webViewRef = null
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colorScheme.background)
      .testTag("dynamic_module_webview_screen"),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = colorScheme.surface,
      border = BorderStroke(0.5.dp, colorScheme.outlineVariant),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(
          onClick = {
            val wv = webViewRef
            if (wv != null && wv.canGoBack()) {
              wv.goBack()
            } else {
              onBack()
            }
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("dynamic_module_webview_back"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            tint = colorScheme.onSurface,
          )
        }

        Text(
          text = module.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )

        if (isContentValid) {
          IconButton(
            onClick = { webViewRef?.reload() },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("dynamic_module_webview_reload"),
          ) {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = stringResource(R.string.remote_maintenance_retry),
              tint = colorScheme.onSurface,
            )
          }
        }
      }
    }

    if (isContentValid && progress in 1..99) {
      LinearProgressIndicator(
        progress = { progress / 100f },
        modifier = Modifier
          .fillMaxWidth()
          .height(2.5.dp),
        color = colorScheme.primary,
        trackColor = Color.Transparent,
      )
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .navigationBarsPadding(),
      contentAlignment = Alignment.Center,
    ) {
      if (!isContentValid) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = Red400,
            modifier = Modifier.size(36.dp),
          )
          Text(
            text = stringResource(R.string.labs_invalid_url),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { ctx ->
            WebView(ctx).apply {
              setBackgroundColor(android.graphics.Color.TRANSPARENT)
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              settings.allowFileAccess = false
              settings.allowContentAccess = false
              @Suppress("DEPRECATION")
              settings.allowFileAccessFromFileURLs = false
              @Suppress("DEPRECATION")
              settings.allowUniversalAccessFromFileURLs = false
              settings.setSupportMultipleWindows(false)
              settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
              settings.builtInZoomControls = false
              settings.displayZoomControls = false

              webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                  progress = newProgress
                }
              }

              webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                  view: WebView?,
                  request: WebResourceRequest?,
                ): Boolean {
                  val target = request?.url?.toString().orEmpty()
                  // Block non-HTTP(S) schemes so sandboxed modules cannot access files or intents
                  return !EclipseRemoteConfigParser.isSafeWebUrl(target)
                }
              }

              if (isInlineHtml) {
                loadDataWithBaseURL(null, module.content, "text/html", "UTF-8", null)
              } else {
                loadUrl(module.content)
              }
              webViewRef = this
            }
          },
        )
      }
    }
  }
}
