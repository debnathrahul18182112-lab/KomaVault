package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.BuildConfig
import com.example.R
import com.example.data.local.SiteCategories
import com.example.data.service.AppUpdateInfo
import com.example.data.service.GithubUpdaterService
import com.example.data.service.UpdateDownloadState
import com.example.ui.KomaTab
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Pink500
import com.example.ui.theme.Red400
import com.example.ui.theme.Sky400
import java.io.File
import java.util.Locale

private data class DockItemSpec(
  val tab: KomaTab,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
)

private val dockItems = listOf(
  DockItemSpec(KomaTab.WEB, R.string.nav_web, Icons.Filled.Language, Icons.Outlined.Language, "dock_web"),
  DockItemSpec(KomaTab.LOCAL, R.string.nav_local, Icons.Filled.Folder, Icons.Outlined.Folder, "dock_local"),
  DockItemSpec(KomaTab.HISTORIES, R.string.nav_histories, Icons.Filled.History, Icons.Outlined.History, "dock_histories"),
  DockItemSpec(KomaTab.SAVED, R.string.nav_saved, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "dock_saved"),
  DockItemSpec(KomaTab.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "dock_settings"),
)

/**
 * Parses markdown/bulleted release notes into clean individual bullet lines,
 * stripping leading `- `, `* `, `• `, `– `, or `— ` markers.
 */
fun parseReleaseNoteBullets(releaseNotes: String): List<String> {
  val lines = releaseNotes
    .lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .map { line ->
      line.replaceFirst(Regex("^[-*•–—]+\\s*"), "").trim()
    }
    .filter { it.isNotEmpty() }
    .toList()
  return if (lines.isEmpty()) listOf("Performance improvements and bug fixes.") else lines
}

/**
 * Sleek Top Header with Two-Tone ExtraBold Wordmark:
 * "Koma" (onBackground) + "Vault" (primary) dynamically tinted from active theme.
 */
@Composable
fun KomaVaultTopBar(
  onSearchClick: () -> Unit,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = colorScheme.surface,
    border = BorderStroke(0.5.dp, colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = buildAnnotatedString {
          withStyle(SpanStyle(color = colorScheme.onBackground, fontWeight = FontWeight.ExtraBold)) {
            append("Koma")
          }
          withStyle(SpanStyle(color = colorScheme.primary, fontWeight = FontWeight.ExtraBold)) {
            append("Vault")
          }
        },
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.testTag("komavault_wordmark"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(
          onClick = onSearchClick,
          modifier = Modifier.testTag("topbar_search_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = stringResource(R.string.cd_search),
            tint = colorScheme.onSurface,
          )
        }
        IconButton(
          onClick = onSettingsClick,
          modifier = Modifier.testTag("topbar_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = stringResource(R.string.cd_settings),
            tint = colorScheme.onSurface,
          )
        }
      }
    }
  }
}

/**
 * Floating dark bottom dock strictly respecting WindowInsets.navigationBars
 * and dynamically accented from the active theme.
 */
@Composable
fun KomaVaultFloatingDock(
  selectedTab: KomaTab,
  onSelectTab: (KomaTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Box(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 14.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = colorScheme.surface,
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
      shadowElevation = 10.dp,
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        dockItems.forEach { item ->
          val selected = selectedTab == item.tab
          Column(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(16.dp))
              .clickable { onSelectTab(item.tab) }
              .minimumInteractiveComponentSize()
              .background(if (selected) colorScheme.surfaceVariant else Color.Transparent)
              .padding(vertical = 6.dp)
              .testTag(item.tag),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (selected) colorScheme.primary.copy(alpha = 0.20f) else Color.Transparent),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = stringResource(item.labelRes),
                tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
            Text(
              text = stringResource(item.labelRes),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
              color = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
fun KomaVaultNavigationRail(
  selectedTab: KomaTab,
  onSelectTab: (KomaTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  NavigationRail(
    modifier = modifier,
    containerColor = colorScheme.surface,
  ) {
    dockItems.forEach { item ->
      val selected = selectedTab == item.tab
      NavigationRailItem(
        selected = selected,
        onClick = { onSelectTab(item.tab) },
        icon = {
          Icon(
            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
            contentDescription = stringResource(item.labelRes),
          )
        },
        label = { Text(stringResource(item.labelRes), style = MaterialTheme.typography.labelSmall) },
        colors = NavigationRailItemDefaults.colors(
          selectedIconColor = colorScheme.primary,
          selectedTextColor = colorScheme.onSurface,
          indicatorColor = colorScheme.surfaceVariant,
          unselectedIconColor = colorScheme.onSurfaceVariant,
          unselectedTextColor = colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.testTag(item.tag),
      )
    }
  }
}

@Composable
fun CategoryBadge(category: String, modifier: Modifier = Modifier) {
  val colorScheme = MaterialTheme.colorScheme
  val categories = SiteCategories.parse(category)
  val isAll = SiteCategories.isAllSelected(categories)
  val primaryLabel = if (isAll) SiteCategories.ALL else categories.first()
  val extraCount = if (isAll) 0 else (categories.size - 1).coerceAtLeast(0)

  val accent = when (primaryLabel.lowercase(Locale.US)) {
    "all" -> Indigo400
    "anime" -> Indigo400
    "manga" -> Emerald500
    "manhwa" -> Amber400
    "manhua" -> Pink500
    else -> Sky400
  }

  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Surface(
      color = accent.copy(alpha = 0.16f),
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
      Text(
        text = primaryLabel,
        style = MaterialTheme.typography.labelSmall,
        color = accent,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      )
    }
    if (extraCount > 0) {
      Surface(
        color = colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
      ) {
        Text(
          text = "+$extraCount",
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurface,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
      }
    }
  }
}

private enum class UpdateActionVisualState {
  IDLE,
  DOWNLOADING,
  READY,
  ERROR,
}

/**
 * 100% Solid Opaque Material 3 In-App Update Ready Dialog matching KomaTL's modern aesthetic:
 * - Rich dimmed black scrim (alpha = 0.72f) + 100% opaque themed surface (alpha = 1f)
 * - Circular accent badge + "Update Ready" header + version transition pill & "In-place • Keeps all data" badge
 * - Clean bulleted scrollable changelog inside solid surfaceVariant card (heightIn max 220dp)
 * - Animated 8dp capsule progress bar (animateFloatAsState tween 250ms), live percentage badge, MB readout
 * - Side-by-side pill action buttons with AnimatedContent state transitions
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KomaVaultUpdateDialog(
  updateInfo: AppUpdateInfo,
  downloadState: UpdateDownloadState,
  onStartDownload: () -> Unit,
  onInstallApk: (File) -> Unit,
  onCancelDownload: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isDownloading = downloadState is UpdateDownloadState.Downloading
  val bullets = remember(updateInfo.releaseNotes) {
    parseReleaseNoteBullets(updateInfo.releaseNotes)
  }

  val targetProgress = when (downloadState) {
    is UpdateDownloadState.Downloading -> downloadState.progressFraction ?: 0f
    is UpdateDownloadState.ReadyToInstall -> 1f
    else -> 0f
  }
  val animatedProgress by animateFloatAsState(
    targetValue = targetProgress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 250),
    label = "update_capsule_progress",
  )

  val actionState = when (downloadState) {
    UpdateDownloadState.Idle -> UpdateActionVisualState.IDLE
    is UpdateDownloadState.Downloading -> UpdateActionVisualState.DOWNLOADING
    is UpdateDownloadState.ReadyToInstall -> UpdateActionVisualState.READY
    is UpdateDownloadState.Error -> UpdateActionVisualState.ERROR
  }

  val solidSurface = colorScheme.surface.copy(alpha = 1f)
  val solidSurfaceVariant = colorScheme.surfaceVariant.copy(alpha = 1f)
  val scrimInteraction = remember { MutableInteractionSource() }
  val cardInteraction = remember { MutableInteractionSource() }

  Dialog(
    onDismissRequest = {
      if (!isDownloading) onDismiss()
    },
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
      dismissOnBackPress = !isDownloading,
      dismissOnClickOutside = !isDownloading,
    ),
  ) {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
      runCatching { dialogWindow?.setDimAmount(0f) }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.72f))
        .clickable(
          interactionSource = scrimInteraction,
          indication = null,
          enabled = !isDownloading,
          onClick = onDismiss,
        )
        .padding(horizontal = 20.dp, vertical = 24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 420.dp)
          .clickable(
            interactionSource = cardInteraction,
            indication = null,
            onClick = {},
          )
          .testTag("komavault_update_dialog"),
        shape = RoundedCornerShape(28.dp),
        color = solidSurface,
        tonalElevation = 0.dp,
        shadowElevation = 24.dp,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.42f)),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        ) {
          // Unique Header: Circular accent badge + "Update Ready" title
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Box(
              modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(colorScheme.primary.copy(alpha = 0.16f)),
              contentAlignment = Alignment.Center,
            ) {
              Surface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.40f)),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.update_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
              )
              val apkSize = updateInfo.apkSizeBytes
              if (apkSize != null && apkSize > 0L) {
                Text(
                  text = "Release package • ${GithubUpdaterService.formatMegabytes(apkSize)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Version Transition Pill + In-place badge
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = colorScheme.primary.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
            ) {
              Text(
                text = "v${BuildConfig.VERSION_NAME} → v${updateInfo.latestVersion}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }

            Surface(
              shape = RoundedCornerShape(999.dp),
              color = solidSurfaceVariant,
              border = BorderStroke(1.dp, colorScheme.outlineVariant),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.VerifiedUser,
                  contentDescription = null,
                  tint = Emerald400,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text = stringResource(R.string.update_inplace_badge),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Medium,
                  color = colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          // Clean Scrollable Bulleted Changelog Card (solid opaque surfaceVariant)
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 60.dp, max = 220.dp),
            color = solidSurfaceVariant,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            tonalElevation = 0.dp,
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = stringResource(R.string.update_changelog_header),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurfaceVariant,
              )

              bullets.forEach { entry ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .padding(top = 7.dp)
                      .size(6.dp)
                      .clip(CircleShape)
                      .background(colorScheme.primary),
                  )
                  Text(
                    text = entry,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          // Animated Download Progress / Status Section (keyed by actionState so progress ticks glide smoothly)
          AnimatedContent(
            targetState = actionState,
            transitionSpec = {
              fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
            },
            label = "update_status_section",
          ) { visualState ->
            when (visualState) {
              UpdateActionVisualState.IDLE -> {
                Spacer(modifier = Modifier.height(12.dp))
              }

              UpdateActionVisualState.DOWNLOADING -> {
                val downloading = downloadState as? UpdateDownloadState.Downloading
                val fraction = downloading?.progressFraction
                val percent = downloading?.percent
                val downloadedBytes = downloading?.bytesDownloaded ?: 0L
                val totalBytes = downloading?.totalBytes ?: -1L

                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = stringResource(R.string.update_downloading_status),
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      color = colorScheme.onSurface,
                    )
                    if (percent != null) {
                      Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colorScheme.primary.copy(alpha = 0.16f),
                      ) {
                        Text(
                          text = "$percent%",
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                          color = colorScheme.primary,
                          modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .testTag("update_download_percent"),
                        )
                      }
                    }
                  }

                  Spacer(modifier = Modifier.height(10.dp))

                  if (fraction != null) {
                    LinearProgressIndicator(
                      progress = { animatedProgress },
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .testTag("update_download_progress_bar"),
                      color = colorScheme.primary,
                      trackColor = solidSurfaceVariant,
                      strokeCap = StrokeCap.Round,
                    )
                  } else {
                    LinearProgressIndicator(
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .testTag("update_download_progress_bar"),
                      color = colorScheme.primary,
                      trackColor = solidSurfaceVariant,
                      strokeCap = StrokeCap.Round,
                    )
                  }

                  Spacer(modifier = Modifier.height(8.dp))

                  val sizeProgressText = if (totalBytes > 0L) {
                    "${GithubUpdaterService.formatMegabytes(downloadedBytes)} / ${GithubUpdaterService.formatMegabytes(totalBytes)}"
                  } else {
                    "${GithubUpdaterService.formatMegabytes(downloadedBytes)} downloaded"
                  }
                  Text(
                    text = sizeProgressText,
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("update_download_size_text"),
                  )
                }
              }

              UpdateActionVisualState.READY -> {
                val ready = downloadState as? UpdateDownloadState.ReadyToInstall
                val totalBytes = ready?.totalBytes ?: 0L
                val needsPermission = ready?.needsInstallPermission == true

                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = stringResource(R.string.update_ready_status),
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      color = Emerald400,
                    )
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = Emerald500.copy(alpha = 0.18f),
                    ) {
                      Text(
                        text = "100%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Emerald400,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                      )
                    }
                  }

                  Spacer(modifier = Modifier.height(10.dp))

                  LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(8.dp)
                      .clip(RoundedCornerShape(999.dp)),
                    color = Emerald400,
                    trackColor = solidSurfaceVariant,
                    strokeCap = StrokeCap.Round,
                  )

                  if (totalBytes > 0L) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val formattedSize = GithubUpdaterService.formatMegabytes(totalBytes)
                    Text(
                      text = "$formattedSize / $formattedSize",
                      style = MaterialTheme.typography.labelMedium,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }

                  if (needsPermission) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                      modifier = Modifier.fillMaxWidth(),
                      color = Amber400.copy(alpha = 0.14f),
                      shape = RoundedCornerShape(14.dp),
                      border = BorderStroke(1.dp, Amber400.copy(alpha = 0.38f)),
                    ) {
                      Text(
                        text = stringResource(R.string.update_permission_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Amber400,
                        modifier = Modifier.padding(12.dp),
                      )
                    }
                  }
                }
              }

              UpdateActionVisualState.ERROR -> {
                val errorMessage = (downloadState as? UpdateDownloadState.Error)?.message
                  ?: "Download failed. Please try again."
                Surface(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                  color = Red400.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, Red400.copy(alpha = 0.38f)),
                ) {
                  Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = Red400,
                    modifier = Modifier.padding(12.dp),
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(20.dp))

          // Side-by-side Pill Footer Actions with Smooth AnimatedContent transitions
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            OutlinedButton(
              onClick = {
                if (isDownloading) {
                  onCancelDownload()
                } else {
                  onDismiss()
                }
              },
              shape = CircleShape,
              border = BorderStroke(1.dp, colorScheme.outlineVariant),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = solidSurfaceVariant,
                contentColor = colorScheme.onSurface,
              ),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
              modifier = Modifier
                .weight(0.85f)
                .height(48.dp)
                .testTag("update_dismiss_button"),
            ) {
              Text(
                text = if (isDownloading) {
                  stringResource(R.string.update_cancel)
                } else {
                  stringResource(R.string.update_later)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
              )
            }

            Box(modifier = Modifier.weight(1.25f)) {
              AnimatedContent(
                targetState = actionState,
                transitionSpec = {
                  fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                },
                label = "update_primary_button_transition",
              ) { visualState ->
                when (visualState) {
                  UpdateActionVisualState.IDLE -> {
                    Button(
                      onClick = onStartDownload,
                      shape = CircleShape,
                      colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                      ),
                      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("update_download_github_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = stringResource(R.string.update_download_github),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                      )
                    }
                  }

                  UpdateActionVisualState.DOWNLOADING -> {
                    Button(
                      onClick = {},
                      enabled = false,
                      shape = CircleShape,
                      colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = colorScheme.primary.copy(alpha = 0.22f),
                        disabledContentColor = colorScheme.onSurface,
                      ),
                      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("update_downloading_button"),
                    ) {
                      CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.primary,
                      )
                      Spacer(modifier = Modifier.width(10.dp))
                      Text(
                        text = stringResource(R.string.update_downloading_button),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                      )
                    }
                  }

                  UpdateActionVisualState.READY -> {
                    val readyState = downloadState as? UpdateDownloadState.ReadyToInstall
                    Button(
                      onClick = { readyState?.let { onInstallApk(it.apkFile) } },
                      shape = CircleShape,
                      colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                      ),
                      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("update_install_now_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = stringResource(R.string.update_install_now),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                      )
                    }
                  }

                  UpdateActionVisualState.ERROR -> {
                    Button(
                      onClick = onStartDownload,
                      shape = CircleShape,
                      colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                      ),
                      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("update_retry_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = stringResource(R.string.update_retry_download),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun UpdateAvailableDialog(
  updateInfo: AppUpdateInfo,
  downloadState: UpdateDownloadState,
  onStartDownload: () -> Unit,
  onInstallApk: (File) -> Unit,
  onCancelDownload: () -> Unit,
  onDismiss: () -> Unit,
) {
  KomaVaultUpdateDialog(
    updateInfo = updateInfo,
    downloadState = downloadState,
    onStartDownload = onStartDownload,
    onInstallApk = onInstallApk,
    onCancelDownload = onCancelDownload,
    onDismiss = onDismiss,
  )
}
