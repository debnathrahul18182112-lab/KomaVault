package com.example.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.local.BlockedDomainEntity
import com.example.data.prefs.AppPreferencesState
import com.example.data.prefs.AppThemePreset
import com.example.data.service.GithubUpdaterService
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Red400
import com.example.ui.theme.Sky400
import com.example.ui.theme.palette
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
  prefs: AppPreferencesState,
  domainRules: List<BlockedDomainEntity>,
  isSyncing: Boolean,
  isCheckingUpdate: Boolean,
  onSelectTheme: (AppThemePreset) -> Unit,
  onSignInGoogle: () -> Unit,
  onSyncNow: () -> Unit,
  onSignOutGoogle: () -> Unit,
  onSaveGistConfig: (token: String, gistId: String) -> Unit,
  onPushGist: () -> Unit,
  onPullGist: () -> Unit,
  onExportJsonClick: () -> Unit,
  onImportJsonClick: () -> Unit,
  onToggleAdShield: (Boolean) -> Unit,
  onAddBlockedDomain: (String) -> Unit,
  onRemoveDomainRule: (String) -> Unit,
  onToggleKeepScreenOn: (Boolean) -> Unit,
  onToggleVolumeKeys: (Boolean) -> Unit,
  onToggleAutoCropBorders: (Boolean) -> Unit,
  onToggleDualPageInLandscape: (Boolean) -> Unit,
  onCheckForUpdates: () -> Unit,
  enabledLabsCount: Int = 0,
  onOpenDynamicLabs: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var gistTokenInput by rememberSaveable { mutableStateOf(prefs.gistToken) }
  var gistIdInput by rememberSaveable { mutableStateOf(prefs.gistId) }
  var newDomainInput by rememberSaveable { mutableStateOf("") }

  LaunchedEffect(prefs.gistToken, prefs.gistId) {
    gistTokenInput = prefs.gistToken
    gistIdInput = prefs.gistId
  }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = colorScheme.surfaceVariant,
    unfocusedContainerColor = colorScheme.surfaceVariant,
    focusedBorderColor = colorScheme.primary,
    unfocusedBorderColor = colorScheme.outlineVariant,
    focusedTextColor = colorScheme.onSurface,
    unfocusedTextColor = colorScheme.onSurface,
    cursorColor = colorScheme.primary,
  )
  val switchColors = SwitchDefaults.colors(
    checkedThumbColor = colorScheme.onPrimary,
    checkedTrackColor = colorScheme.primary,
    uncheckedThumbColor = colorScheme.onSurfaceVariant,
    uncheckedTrackColor = colorScheme.surfaceVariant,
    uncheckedBorderColor = colorScheme.outlineVariant,
  )

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Text(
          text = stringResource(R.string.nav_settings),
          style = MaterialTheme.typography.headlineSmall,
          color = colorScheme.onBackground,
        )
      }

      // 0. App Theme Selector (3 Curated Dark Themes)
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_app_theme)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Palette,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Choose your dark reading palette",
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            AppThemePreset.entries.forEach { preset ->
              ThemePresetPill(
                preset = preset,
                selected = prefs.themePreset == preset,
                onClick = { onSelectTheme(preset) },
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }

      // 1. Account & 1-Tap Google Sign-In
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_account_sync)) {
          if (prefs.isGoogleSignedIn) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(Emerald500.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
              ) {
                if (prefs.signedInPhotoUrl.isNotBlank()) {
                  AsyncImage(
                    model = prefs.signedInPhotoUrl,
                    contentDescription = prefs.signedInDisplayName.ifBlank { "Google profile photo" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                  )
                } else {
                  Icon(Icons.Filled.AccountCircle, null, tint = Emerald400, modifier = Modifier.size(28.dp))
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = prefs.signedInDisplayName.ifBlank { "Google Account" },
                  style = MaterialTheme.typography.titleSmall,
                  color = colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = prefs.signedInEmail,
                  style = MaterialTheme.typography.bodySmall,
                  color = Emerald400,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (prefs.lastSyncAt > 0L) {
                  Text(
                    text = "Last synced: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(prefs.lastSyncAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = onSyncNow,
                enabled = !isSyncing,
                colors = ButtonDefaults.buttonColors(
                  containerColor = colorScheme.primary,
                  contentColor = colorScheme.onPrimary,
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("settings_google_sync_now_button"),
              ) {
                if (isSyncing) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colorScheme.onPrimary)
                  Spacer(modifier = Modifier.width(6.dp))
                } else {
                  Icon(Icons.Filled.Sync, null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                }
                Text(stringResource(R.string.settings_sync_now))
              }
              OutlinedButton(
                onClick = onSignOutGoogle,
                enabled = !isSyncing,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("settings_google_signout_button"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Logout, null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.settings_google_signout), color = colorScheme.onSurface)
              }
            }
          } else {
            Button(
              onClick = onSignInGoogle,
              enabled = !isSyncing,
              colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
              ),
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("settings_google_signin_button"),
            ) {
              if (isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colorScheme.onPrimary)
                Spacer(modifier = Modifier.width(8.dp))
              } else {
                Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
              }
              Text(stringResource(R.string.settings_google_signin))
            }
          }
        }
      }

      // 2. Private GitHub Gist Sync & Local JSON Backup
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_gist_sync)) {
          OutlinedTextField(
            value = gistTokenInput,
            onValueChange = { gistTokenInput = it },
            label = { Text("GitHub Personal Access Token (gist scope)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_gist_token_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = gistIdInput,
            onValueChange = { gistIdInput = it },
            label = { Text("Private Gist ID (leave blank to auto-create)") },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_gist_id_input"),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onSaveGistConfig(gistTokenInput, gistIdInput) },
              border = BorderStroke(1.dp, colorScheme.outlineVariant),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize(),
            ) {
              Text("Save", color = colorScheme.onSurface)
            }
            Button(
              onClick = {
                onSaveGistConfig(gistTokenInput, gistIdInput)
                onPushGist()
              },
              enabled = !isSyncing,
              colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
              ),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("settings_gist_push_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Push")
            }
            OutlinedButton(
              onClick = {
                onSaveGistConfig(gistTokenInput, gistIdInput)
                onPullGist()
              },
              enabled = !isSyncing,
              border = BorderStroke(1.dp, colorScheme.outlineVariant),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("settings_gist_pull_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, null, tint = Sky400, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull", color = colorScheme.onSurface)
            }
          }

          if (prefs.lastSyncAt > 0L) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Last synced: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(prefs.lastSyncAt))}",
              style = MaterialTheme.typography.labelSmall,
              color = Emerald400,
            )
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(12.dp))

          Text(
            text = stringResource(R.string.settings_local_backup),
            style = MaterialTheme.typography.titleSmall,
            color = colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onExportJsonClick,
              border = BorderStroke(1.dp, colorScheme.outlineVariant),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("settings_export_json_button"),
            ) {
              Icon(Icons.Filled.UploadFile, null, tint = Emerald400, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.settings_export_json), color = colorScheme.onSurface)
            }
            OutlinedButton(
              onClick = onImportJsonClick,
              border = BorderStroke(1.dp, colorScheme.outlineVariant),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("settings_import_json_button"),
            ) {
              Icon(Icons.Filled.Download, null, tint = Sky400, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.settings_import_json), color = colorScheme.onSurface)
            }
          }
        }
      }

      // 3. Ad & Popup Shield Rules
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_ad_shield)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.Shield, null, tint = Emerald400)
              Column {
                Text("3-Layer Ad & Popup Shield", style = MaterialTheme.typography.titleSmall, color = colorScheme.onSurface)
                Text("Blocks ad networks, popups, redirects & banners", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
              }
            }
            Switch(
              checked = prefs.adShieldEnabled,
              onCheckedChange = onToggleAdShield,
              colors = switchColors,
              modifier = Modifier.testTag("settings_ad_shield_switch"),
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = newDomainInput,
              onValueChange = { newDomainInput = it },
              placeholder = { Text("Block custom domain (e.g. ads.example.com)", color = colorScheme.onSurfaceVariant) },
              singleLine = true,
              colors = fieldColors,
              modifier = Modifier.weight(1f),
            )
            Surface(
              color = colorScheme.primary,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  if (newDomainInput.isNotBlank()) {
                    onAddBlockedDomain(newDomainInput)
                    newDomainInput = ""
                  }
                },
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Add, contentDescription = "Add blocked domain", tint = colorScheme.onPrimary)
              }
            }
          }

          if (domainRules.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            domainRules.forEach { rule ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "${rule.domain}  (${if (rule.isWhitelisted) "Whitelisted" else "Blocked"})",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (rule.isWhitelisted) Amber400 else Red400,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onRemoveDomainRule(rule.domain) }) {
                  Icon(Icons.Filled.Delete, contentDescription = "Remove rule", tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }

      // 4. Offline Reader Defaults
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_reader_defaults)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.offline_keep_screen_on), style = MaterialTheme.typography.titleSmall, color = colorScheme.onSurface)
              Text("Prevent screen timeout while reading", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
            Switch(checked = prefs.keepScreenOn, onCheckedChange = onToggleKeepScreenOn, colors = switchColors)
          }
          Spacer(modifier = Modifier.height(8.dp))
          HorizontalDivider(color = colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.offline_volume_keys), style = MaterialTheme.typography.titleSmall, color = colorScheme.onSurface)
              Text("Use Volume Up/Down to flip pages in Offline Reader", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
            Switch(checked = prefs.volumeKeyNavigation, onCheckedChange = onToggleVolumeKeys, colors = switchColors)
          }
          Spacer(modifier = Modifier.height(8.dp))
          HorizontalDivider(color = colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.offline_auto_crop_borders), style = MaterialTheme.typography.titleSmall, color = colorScheme.onSurface)
              Text("Trim uniform white or black page margins automatically", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
            Switch(
              checked = prefs.autoCropBorders,
              onCheckedChange = onToggleAutoCropBorders,
              colors = switchColors,
              modifier = Modifier.testTag("settings_auto_crop_switch"),
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          HorizontalDivider(color = colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.offline_dual_page_landscape), style = MaterialTheme.typography.titleSmall, color = colorScheme.onSurface)
              Text("Pair portrait pages side-by-side in landscape paged mode", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
            Switch(
              checked = prefs.dualPageInLandscape,
              onCheckedChange = onToggleDualPageInLandscape,
              colors = switchColors,
              modifier = Modifier.testTag("settings_dual_page_switch"),
            )
          }
        }
      }

      // 5. App Updates (Locked to eclipse-lab-dev/KomaVault)
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_updates_section)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Yomi v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
              )
              Text(
                text = GithubUpdaterService.REPO_SLUG,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
              )
            }
            Button(
              onClick = onCheckForUpdates,
              enabled = !isCheckingUpdate,
              colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
              ),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("settings_check_updates_button"),
            ) {
              if (isCheckingUpdate) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colorScheme.onPrimary)
                Spacer(modifier = Modifier.width(6.dp))
              } else {
                Icon(Icons.Filled.SystemUpdate, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
              }
              Text(stringResource(R.string.settings_check_updates))
            }
          }
        }
      }

      // 6. Dynamic Labs (shown only when Eclipse Core has enabled dynamic modules)
      if (enabledLabsCount > 0) {
        item(key = "settings_dynamic_labs") {
          SettingsSectionCard(title = stringResource(R.string.settings_labs_title)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_labs_entry_card"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.settings_labs_subtitle),
                  style = MaterialTheme.typography.titleSmall,
                  color = colorScheme.onSurface,
                )
                Text(
                  text = if (enabledLabsCount == 1) "1 active module" else "$enabledLabsCount active modules",
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.primary,
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Button(
                onClick = onOpenDynamicLabs,
                colors = ButtonDefaults.buttonColors(
                  containerColor = colorScheme.primary,
                  contentColor = colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("settings_open_labs_button"),
              ) {
                Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.settings_labs_open))
              }
            }
          }
        }
      }

      // 7. About & Developer Links
      item(key = "settings_about") {
        SettingsSectionCard(title = stringResource(R.string.settings_about_section)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colorScheme.primary.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.settings_about_credit),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
                modifier = Modifier.testTag("settings_about_credit_text"),
              )
              Text(
                text = "Yomi v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(color = colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(8.dp))

          AboutExternalLinkRow(
            icon = Icons.Filled.Person,
            label = stringResource(R.string.settings_about_github_profile),
            subtitle = "https://github.com/eclipse-lab-dev",
            testTag = "settings_about_github_profile_link",
            onClick = { openExternalUrl(context, "https://github.com/eclipse-lab-dev") },
          )
          HorizontalDivider(color = colorScheme.outlineVariant)
          AboutExternalLinkRow(
            icon = Icons.Filled.Code,
            label = stringResource(R.string.settings_about_source_repo),
            subtitle = "https://github.com/eclipse-lab-dev/KomaVault",
            testTag = "settings_about_source_repo_link",
            onClick = { openExternalUrl(context, "https://github.com/eclipse-lab-dev/KomaVault") },
          )
          HorizontalDivider(color = colorScheme.outlineVariant)
          AboutExternalLinkRow(
            icon = Icons.Filled.Public,
            label = stringResource(R.string.settings_about_hikari_deck),
            subtitle = "https://eclipse-lab-dev.github.io/Hikari-Deck/",
            testTag = "settings_about_hikari_deck_link",
            onClick = { openExternalUrl(context, "https://eclipse-lab-dev.github.io/Hikari-Deck/") },
          )
        }
      }
    }
  }
}

private fun openExternalUrl(context: Context, url: String) {
  runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
  }
}

@Composable
private fun AboutExternalLinkRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  subtitle: String,
  testTag: String,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .padding(horizontal = 4.dp, vertical = 10.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Filled.OpenInNew,
      contentDescription = null,
      tint = colorScheme.onSurfaceVariant,
      modifier = Modifier.size(16.dp),
    )
  }
}

@Composable
private fun ThemePresetPill(
  preset: AppThemePreset,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = preset.palette()
  val colorScheme = MaterialTheme.colorScheme
  val borderColor by animateColorAsState(
    targetValue = if (selected) colorScheme.primary else colorScheme.outlineVariant,
    animationSpec = tween(durationMillis = 260),
    label = "theme_pill_border_${preset.storageKey}",
  )
  val containerColor by animateColorAsState(
    targetValue = if (selected) colorScheme.primary.copy(alpha = 0.14f) else colorScheme.surfaceVariant,
    animationSpec = tween(durationMillis = 260),
    label = "theme_pill_bg_${preset.storageKey}",
  )

  Surface(
    modifier = modifier
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .testTag("settings_theme_${preset.storageKey}"),
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Dark background preview dot
        Box(
          modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(palette.background)
            .border(1.5.dp, palette.border, CircleShape),
        )
        // Primary accent swatch dot (with active check mark)
        Box(
          modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(palette.primary)
            .border(1.dp, palette.border, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          if (selected) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = "${preset.displayName} selected",
              tint = palette.onPrimary,
              modifier = Modifier.size(13.dp),
            )
          }
        }
      }

      Text(
        text = preset.displayName,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      color = colorScheme.primary,
      modifier = Modifier.padding(start = 4.dp),
    )
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = colorScheme.surface,
      shape = MaterialTheme.shapes.large,
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
      ) {
        content()
      }
    }
  }
}
