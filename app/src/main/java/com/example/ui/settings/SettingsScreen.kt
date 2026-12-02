package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.BlockedDomainEntity
import com.example.data.prefs.AppPreferencesState
import com.example.data.service.GithubUpdaterService
import com.example.data.service.SigningFingerprints
import com.example.ui.theme.Amber400
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo600
import com.example.ui.theme.Red400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface800
import com.example.ui.theme.Surface900
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc200
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc700
import com.example.ui.theme.Zinc800
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
  prefs: AppPreferencesState,
  fingerprints: SigningFingerprints,
  domainRules: List<BlockedDomainEntity>,
  isSyncing: Boolean,
  isCheckingUpdate: Boolean,
  onSignInGoogle: () -> Unit,
  onSignOutGoogle: () -> Unit,
  onSaveGoogleClientId: (String) -> Unit,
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
  onCheckForUpdates: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var clientIdInput by rememberSaveable { mutableStateOf(prefs.googleWebClientId) }
  var gistTokenInput by rememberSaveable { mutableStateOf(prefs.gistToken) }
  var gistIdInput by rememberSaveable { mutableStateOf(prefs.gistId) }
  var newDomainInput by rememberSaveable { mutableStateOf("") }

  LaunchedEffect(prefs.googleWebClientId, prefs.gistToken, prefs.gistId) {
    clientIdInput = prefs.googleWebClientId
    gistTokenInput = prefs.gistToken
    gistIdInput = prefs.gistId
  }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Surface700,
    unfocusedContainerColor = Surface700,
    focusedBorderColor = Indigo400,
    unfocusedBorderColor = Zinc700,
    focusedTextColor = Zinc100,
    unfocusedTextColor = Zinc100,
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
          color = Zinc100,
        )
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
                  .size(42.dp)
                  .clip(CircleShape)
                  .background(Emerald500.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(Icons.Filled.AccountCircle, null, tint = Emerald400, modifier = Modifier.size(26.dp))
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(prefs.signedInDisplayName.ifBlank { "Google Account" }, style = MaterialTheme.typography.titleSmall, color = Zinc100)
                Text(prefs.signedInEmail, style = MaterialTheme.typography.bodySmall, color = Emerald400)
              }
              OutlinedButton(
                onClick = onSignOutGoogle,
                border = BorderStroke(1.dp, Zinc700),
                modifier = Modifier.testTag("settings_google_signout_button"),
              ) {
                Text(stringResource(R.string.settings_google_signout), color = Zinc300)
              }
            }
          } else {
            Button(
              onClick = onSignInGoogle,
              enabled = !isSyncing,
              colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Zinc100),
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("settings_google_signin_button"),
            ) {
              if (isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Zinc100)
                Spacer(modifier = Modifier.width(8.dp))
              } else {
                Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
              }
              Text(stringResource(R.string.settings_google_signin))
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          // Signing SHA-1 Display + 1-Tap Copy SHA-1
          Surface(
            color = Surface900,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, Zinc800),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(Icons.Filled.Fingerprint, null, tint = Emerald400, modifier = Modifier.size(16.dp))
                  Text("App Signing SHA-1", style = MaterialTheme.typography.labelLarge, color = Zinc200)
                }
                Surface(
                  color = Surface700,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                      copyToClipboard(context, "KomaVault SHA-1", fingerprints.sha1)
                      onShowMessage("Signing SHA-1 copied to clipboard")
                    }
                    .testTag("settings_copy_sha1_button"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(Icons.Filled.ContentCopy, null, tint = Sky400, modifier = Modifier.size(14.dp))
                    Text(stringResource(R.string.settings_copy_sha1), style = MaterialTheme.typography.labelSmall, color = Sky400)
                  }
                }
              }
              Text(
                text = fingerprints.sha1,
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400,
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = clientIdInput,
              onValueChange = { clientIdInput = it },
              label = { Text("Google Web Client ID") },
              placeholder = { Text("xxxx.apps.googleusercontent.com", color = Zinc500) },
              singleLine = true,
              colors = fieldColors,
              modifier = Modifier
                .weight(1f)
                .testTag("settings_google_client_id_input"),
            )
            Button(
              onClick = { onSaveGoogleClientId(clientIdInput) },
              colors = ButtonDefaults.buttonColors(containerColor = Blue500, contentColor = Zinc100),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text(stringResource(R.string.action_save))
            }
          }

          if (clientIdInput.isBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
              color = Amber400.copy(alpha = 0.10f),
              shape = MaterialTheme.shapes.small,
              border = BorderStroke(1.dp, Amber400.copy(alpha = 0.30f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "3-Step 1-Tap Google Setup:\n" +
                  "1. Copy the Signing SHA-1 above.\n" +
                  "2. In Google Cloud Console -> Credentials, register Android package com.rahuldebnath.komavault with that SHA-1.\n" +
                  "3. Create a Web Application OAuth Client ID and paste it above (or use Private Gist Sync below right now).",
                style = MaterialTheme.typography.bodySmall,
                color = Zinc300,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }
      }

      // 2. Private GitHub Gist Sync & Local JSON Backup (100% ready on Build 1)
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
              border = BorderStroke(1.dp, Zinc700),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize(),
            ) {
              Text("Save", color = Zinc100)
            }
            Button(
              onClick = {
                onSaveGistConfig(gistTokenInput, gistIdInput)
                onPushGist()
              },
              enabled = !isSyncing,
              colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Zinc100),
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
              border = BorderStroke(1.dp, Zinc700),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("settings_gist_pull_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, null, tint = Sky400, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull", color = Zinc100)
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
          HorizontalDivider(color = Zinc800)
          Spacer(modifier = Modifier.height(12.dp))

          Text(
            text = stringResource(R.string.settings_local_backup),
            style = MaterialTheme.typography.titleSmall,
            color = Zinc200,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onExportJsonClick,
              border = BorderStroke(1.dp, Zinc700),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("settings_export_json_button"),
            ) {
              Icon(Icons.Filled.UploadFile, null, tint = Emerald400, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.settings_export_json), color = Zinc100)
            }
            OutlinedButton(
              onClick = onImportJsonClick,
              border = BorderStroke(1.dp, Zinc700),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("settings_import_json_button"),
            ) {
              Icon(Icons.Filled.Download, null, tint = Sky400, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.settings_import_json), color = Zinc100)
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
                Text("3-Layer Ad & Popup Shield", style = MaterialTheme.typography.titleSmall, color = Zinc100)
                Text("Blocks ad networks, popups, redirects & banners", style = MaterialTheme.typography.bodySmall, color = Zinc400)
              }
            }
            Switch(
              checked = prefs.adShieldEnabled,
              onCheckedChange = onToggleAdShield,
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
              placeholder = { Text("Block custom domain (e.g. ads.example.com)", color = Zinc500) },
              singleLine = true,
              colors = fieldColors,
              modifier = Modifier.weight(1f),
            )
            Surface(
              color = Blue500,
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
                Icon(Icons.Filled.Add, contentDescription = "Add blocked domain", tint = Zinc100)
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
                  Icon(Icons.Filled.Delete, contentDescription = "Remove rule", tint = Zinc500, modifier = Modifier.size(18.dp))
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
              Text(stringResource(R.string.offline_keep_screen_on), style = MaterialTheme.typography.titleSmall, color = Zinc100)
              Text("Prevent screen timeout while reading", style = MaterialTheme.typography.bodySmall, color = Zinc400)
            }
            Switch(checked = prefs.keepScreenOn, onCheckedChange = onToggleKeepScreenOn)
          }
          Spacer(modifier = Modifier.height(8.dp))
          HorizontalDivider(color = Zinc800)
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.offline_volume_keys), style = MaterialTheme.typography.titleSmall, color = Zinc100)
              Text("Use Volume Up/Down to flip pages in Offline Reader", style = MaterialTheme.typography.bodySmall, color = Zinc400)
            }
            Switch(checked = prefs.volumeKeyNavigation, onCheckedChange = onToggleVolumeKeys)
          }
        }
      }

      // 5. App Updates (Locked to debnathrahul18182112-lab/KomaVault)
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_updates_section)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "KomaVault v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.titleSmall,
                color = Zinc100,
              )
              Text(
                text = GithubUpdaterService.REPO_SLUG,
                style = MaterialTheme.typography.labelSmall,
                color = Sky400,
              )
            }
            Button(
              onClick = onCheckForUpdates,
              enabled = !isCheckingUpdate,
              colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Zinc100),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("settings_check_updates_button"),
            ) {
              if (isCheckingUpdate) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Zinc100)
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
    }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      color = Indigo400,
      modifier = Modifier.padding(start = 4.dp),
    )
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = Surface800,
      shape = MaterialTheme.shapes.large,
      border = BorderStroke(1.dp, Zinc800),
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

private fun copyToClipboard(context: Context, label: String, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
