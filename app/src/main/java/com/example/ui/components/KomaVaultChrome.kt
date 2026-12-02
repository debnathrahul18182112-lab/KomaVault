package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.data.local.SiteCategories
import com.example.data.service.AppUpdateInfo
import com.example.ui.KomaTab
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.Pink500
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface800
import com.example.ui.theme.Surface900
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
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
 * Sleek Obsidian Top Header with Two-Tone ExtraBold Wordmark: Koma (Zinc100) + Vault (Indigo400)
 */
@Composable
fun KomaVaultTopBar(
  onSearchClick: () -> Unit,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = Surface900,
    border = BorderStroke(0.5.dp, Zinc800),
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
          withStyle(SpanStyle(color = Zinc100, fontWeight = FontWeight.ExtraBold)) {
            append("Koma")
          }
          withStyle(SpanStyle(color = Indigo400, fontWeight = FontWeight.ExtraBold)) {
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
            tint = Zinc100,
          )
        }
        IconButton(
          onClick = onSettingsClick,
          modifier = Modifier.testTag("topbar_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = stringResource(R.string.cd_settings),
            tint = Zinc100,
          )
        }
      }
    }
  }
}

/**
 * Floating dark obsidian bottom dock strictly respecting WindowInsets.navigationBars.
 */
@Composable
fun KomaVaultFloatingDock(
  selectedTab: KomaTab,
  onSelectTab: (KomaTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 14.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = Surface900,
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, Zinc800),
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
              .background(if (selected) Surface700 else Color.Transparent)
              .padding(vertical = 6.dp)
              .testTag(item.tag),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (selected) Indigo500.copy(alpha = 0.22f) else Color.Transparent),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = stringResource(item.labelRes),
                tint = if (selected) Indigo400 else Zinc500,
                modifier = Modifier.size(20.dp),
              )
            }
            Text(
              text = stringResource(item.labelRes),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
              color = if (selected) Zinc100 else Zinc500,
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
  NavigationRail(
    modifier = modifier,
    containerColor = Surface900,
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
          selectedIconColor = Indigo400,
          selectedTextColor = Zinc100,
          indicatorColor = Surface700,
          unselectedIconColor = Zinc500,
          unselectedTextColor = Zinc500,
        ),
        modifier = Modifier.testTag(item.tag),
      )
    }
  }
}

@Composable
fun CategoryBadge(category: String, modifier: Modifier = Modifier) {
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
        color = Surface700,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Zinc800),
      ) {
        Text(
          text = "+$extraCount",
          style = MaterialTheme.typography.labelSmall,
          color = Zinc300,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
      }
    }
  }
}

@Composable
fun KomaVaultUpdateDialog(
  updateInfo: AppUpdateInfo,
  onDownloadClick: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .testTag("komavault_update_dialog"),
      shape = MaterialTheme.shapes.extraLarge,
      color = Surface800,
      border = BorderStroke(1.dp, Zinc800),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(22.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .background(Indigo500.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.SystemUpdate,
              contentDescription = stringResource(R.string.update_dialog_title),
              tint = Indigo400,
            )
          }
          Column {
            Text(
              text = stringResource(R.string.update_dialog_title),
              style = MaterialTheme.typography.titleLarge,
              color = Zinc100,
            )
            Text(
              text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) → v${updateInfo.latestVersion} (${updateInfo.latestVersionCode})",
              style = MaterialTheme.typography.labelMedium,
              color = Sky400,
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp, max = 180.dp),
          color = Surface900,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, Zinc800),
        ) {
          Column(
            modifier = Modifier
              .verticalScroll(rememberScrollState())
              .padding(14.dp),
          ) {
            Text(
              text = updateInfo.releaseNotes,
              style = MaterialTheme.typography.bodyMedium,
              color = Zinc300,
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = Emerald500.copy(alpha = 0.14f),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.35f)),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.VerifiedUser,
              contentDescription = null,
              tint = Emerald400,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.update_no_uninstall),
              style = MaterialTheme.typography.bodySmall,
              color = Emerald400,
            )
          }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Button(
          onClick = { onDownloadClick(updateInfo.downloadUrl) },
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("update_download_github_button"),
          colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Zinc100),
          shape = MaterialTheme.shapes.medium,
        ) {
          Text(text = stringResource(R.string.update_download_github))
          Spacer(modifier = Modifier.width(8.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        TextButton(
          onClick = onDismiss,
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("update_dismiss_button"),
        ) {
          Text(text = stringResource(R.string.update_later), color = Zinc400)
        }
      }
    }
  }
}
