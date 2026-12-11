package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.komaVaultDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "komavault_preferences"
)

enum class AppThemePreset(
  val storageKey: String,
  val displayName: String,
) {
  CRIMSON_INK(
    storageKey = "crimson_ink",
    displayName = "Crimson Ink",
  ),
  OBSIDIAN_BLUE(
    storageKey = "obsidian_blue",
    displayName = "Obsidian Blue",
  ),
  AMOLED_GHOST(
    storageKey = "amoled_ghost",
    displayName = "AMOLED Ghost",
  );

  companion object {
    fun fromKey(raw: String?): AppThemePreset {
      if (raw.isNullOrBlank()) return CRIMSON_INK
      return entries.firstOrNull {
        it.storageKey.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
      } ?: CRIMSON_INK
    }
  }
}

data class AppPreferencesState(
  val themePreset: AppThemePreset = AppThemePreset.CRIMSON_INK,
  val googleWebClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID,
  val signedInEmail: String = "",
  val signedInDisplayName: String = "",
  val signedInPhotoUrl: String = "",
  val gistToken: String = "",
  val gistId: String = "",
  val lastSyncAt: Long = 0L,
  val adShieldEnabled: Boolean = true,
  val keepScreenOn: Boolean = true,
  val volumeKeyNavigation: Boolean = false,
  val autoCropBorders: Boolean = false,
  val dualPageInLandscape: Boolean = true,
  val offsetCoverPage: Boolean = true,
  val readerDimmerAlpha: Float = 0f,
  val lastWebUrl: String = "",
  val lastWebTitle: String = "",
) {
  val isGoogleSignedIn: Boolean get() = signedInEmail.isNotBlank()
  val hasGistConfig: Boolean get() = gistToken.isNotBlank()
}

class KomaVaultPreferences(private val context: Context) {

  private object Keys {
    val THEME_PRESET = stringPreferencesKey("app_theme_preset")
    val GOOGLE_WEB_CLIENT_ID = stringPreferencesKey("google_web_client_id")
    val SIGNED_IN_EMAIL = stringPreferencesKey("signed_in_email")
    val SIGNED_IN_NAME = stringPreferencesKey("signed_in_display_name")
    val SIGNED_IN_PHOTO = stringPreferencesKey("signed_in_photo_url")
    val GIST_TOKEN = stringPreferencesKey("gist_token")
    val GIST_ID = stringPreferencesKey("gist_id")
    val LAST_SYNC_AT = longPreferencesKey("last_sync_at")
    val AD_SHIELD_ENABLED = booleanPreferencesKey("ad_shield_enabled")
    val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val VOLUME_KEY_NAV = booleanPreferencesKey("volume_key_nav")
    val AUTO_CROP_BORDERS = booleanPreferencesKey("auto_crop_borders")
    val DUAL_PAGE_LANDSCAPE = booleanPreferencesKey("dual_page_in_landscape")
    val OFFSET_COVER_PAGE = booleanPreferencesKey("offset_cover_page")
    val READER_DIMMER = floatPreferencesKey("reader_dimmer_alpha")
    val LAST_WEB_URL = stringPreferencesKey("last_web_url")
    val LAST_WEB_TITLE = stringPreferencesKey("last_web_title")
  }

  val stateFlow: Flow<AppPreferencesState> = context.komaVaultDataStore.data.map { prefs ->
    val savedClientId = prefs[Keys.GOOGLE_WEB_CLIENT_ID].orEmpty()
    AppPreferencesState(
      themePreset = AppThemePreset.fromKey(prefs[Keys.THEME_PRESET]),
      googleWebClientId = savedClientId.ifBlank { BuildConfig.GOOGLE_WEB_CLIENT_ID },
      signedInEmail = prefs[Keys.SIGNED_IN_EMAIL].orEmpty(),
      signedInDisplayName = prefs[Keys.SIGNED_IN_NAME].orEmpty(),
      signedInPhotoUrl = prefs[Keys.SIGNED_IN_PHOTO].orEmpty(),
      gistToken = prefs[Keys.GIST_TOKEN].orEmpty(),
      gistId = prefs[Keys.GIST_ID].orEmpty(),
      lastSyncAt = prefs[Keys.LAST_SYNC_AT] ?: 0L,
      adShieldEnabled = prefs[Keys.AD_SHIELD_ENABLED] ?: true,
      keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
      volumeKeyNavigation = prefs[Keys.VOLUME_KEY_NAV] ?: false,
      autoCropBorders = prefs[Keys.AUTO_CROP_BORDERS] ?: false,
      dualPageInLandscape = prefs[Keys.DUAL_PAGE_LANDSCAPE] ?: true,
      offsetCoverPage = prefs[Keys.OFFSET_COVER_PAGE] ?: true,
      readerDimmerAlpha = prefs[Keys.READER_DIMMER] ?: 0f,
      lastWebUrl = prefs[Keys.LAST_WEB_URL].orEmpty(),
      lastWebTitle = prefs[Keys.LAST_WEB_TITLE].orEmpty(),
    )
  }

  suspend fun current(): AppPreferencesState = stateFlow.first()

  suspend fun setThemePreset(preset: AppThemePreset) {
    context.komaVaultDataStore.edit { it[Keys.THEME_PRESET] = preset.storageKey }
  }

  suspend fun saveGoogleWebClientId(clientId: String) {
    context.komaVaultDataStore.edit { it[Keys.GOOGLE_WEB_CLIENT_ID] = clientId.trim() }
  }

  suspend fun saveGoogleAccount(email: String, displayName: String, photoUrl: String) {
    context.komaVaultDataStore.edit {
      it[Keys.SIGNED_IN_EMAIL] = email.trim()
      it[Keys.SIGNED_IN_NAME] = displayName.trim()
      it[Keys.SIGNED_IN_PHOTO] = photoUrl.trim()
    }
  }

  suspend fun clearGoogleAccount() {
    context.komaVaultDataStore.edit {
      it[Keys.SIGNED_IN_EMAIL] = ""
      it[Keys.SIGNED_IN_NAME] = ""
      it[Keys.SIGNED_IN_PHOTO] = ""
    }
  }

  suspend fun saveGistConfig(token: String, gistId: String) {
    context.komaVaultDataStore.edit {
      it[Keys.GIST_TOKEN] = token.trim()
      it[Keys.GIST_ID] = gistId.trim()
    }
  }

  suspend fun updateLastSyncAt(timestamp: Long) {
    context.komaVaultDataStore.edit { it[Keys.LAST_SYNC_AT] = timestamp }
  }

  suspend fun setAdShieldEnabled(enabled: Boolean) {
    context.komaVaultDataStore.edit { it[Keys.AD_SHIELD_ENABLED] = enabled }
  }

  suspend fun setKeepScreenOn(enabled: Boolean) {
    context.komaVaultDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
  }

  suspend fun setVolumeKeyNavigation(enabled: Boolean) {
    context.komaVaultDataStore.edit { it[Keys.VOLUME_KEY_NAV] = enabled }
  }

  suspend fun setAutoCropBorders(enabled: Boolean) {
    context.komaVaultDataStore.edit { it[Keys.AUTO_CROP_BORDERS] = enabled }
  }

  suspend fun setDualPageInLandscape(enabled: Boolean) {
    context.komaVaultDataStore.edit { it[Keys.DUAL_PAGE_LANDSCAPE] = enabled }
  }

  suspend fun setOffsetCoverPage(enabled: Boolean) {
    context.komaVaultDataStore.edit { it[Keys.OFFSET_COVER_PAGE] = enabled }
  }

  suspend fun setReaderDimmerAlpha(alpha: Float) {
    context.komaVaultDataStore.edit { it[Keys.READER_DIMMER] = alpha.coerceIn(0f, 0.7f) }
  }

  suspend fun saveLastWebVisit(url: String, title: String) {
    context.komaVaultDataStore.edit {
      it[Keys.LAST_WEB_URL] = url
      it[Keys.LAST_WEB_TITLE] = title
    }
  }
}
