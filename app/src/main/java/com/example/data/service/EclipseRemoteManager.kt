package com.example.data.service

import android.content.Context
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Offline-first Eclipse Core Remote Control & Dynamic Labs manager for Yomi.
 *
 * Uses built-in HttpURLConnection, org.json manual parsing, SharedPreferences caching,
 * and Kotlin Coroutines with zero external dependencies.
 */
object EclipseRemoteManager {

  private const val APP_ID = "yomi"
  private const val PREFS_NAME = "yomi_eclipse_remote_prefs"
  private const val KEY_CACHED_JSON = "cached_apps_config_json"
  private const val CONFIG_BASE_URL =
    "https://raw.githubusercontent.com/debnathrahul18182112-lab/Hikari-Deck/main/remote-control/apps-config.json"
  private const val CONNECT_TIMEOUT_MS = 6_000
  private const val READ_TIMEOUT_MS = 6_000
  private const val MAX_RESPONSE_BYTES = 512 * 1024

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val hydrated = AtomicBoolean(false)
  private val refreshInFlight = AtomicBoolean(false)

  private val _config = MutableStateFlow(AppRemoteConfig())
  val config: StateFlow<AppRemoteConfig> = _config.asStateFlow()

  private val _isRefreshing = MutableStateFlow(false)
  val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

  /**
   * Synchronously hydrates the last cached JSON from SharedPreferences once on startup
   * so feature flags, remote variables, banners, and labs are available offline immediately.
   */
  fun hydrate(context: Context) {
    if (!hydrated.compareAndSet(false, true)) return
    val appContext = context.applicationContext
    runCatching {
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val cachedJson = prefs.getString(KEY_CACHED_JSON, null)
      if (!cachedJson.isNullOrBlank()) {
        val parsed = EclipseRemoteConfigParser.parseAppConfig(cachedJson, APP_ID)
        if (parsed != null) {
          _config.value = parsed
        }
      }
    }
  }

  /**
   * Triggers a non-blocking background refresh on Dispatchers.IO.
   * Hydrates cached config immediately first and falls back safely if offline or malformed.
   */
  fun refresh(context: Context) {
    val appContext = context.applicationContext
    hydrate(appContext)
    if (!refreshInFlight.compareAndSet(false, true)) return
    _isRefreshing.value = true
    scope.launch {
      try {
        refreshInternal(appContext)
      } finally {
        _isRefreshing.value = false
        refreshInFlight.set(false)
      }
    }
  }

  /**
   * Suspendable refresh helper returning true if a fresh valid remote config was fetched & cached.
   */
  suspend fun refreshNow(context: Context): Boolean = withContext(Dispatchers.IO) {
    val appContext = context.applicationContext
    hydrate(appContext)
    if (!refreshInFlight.compareAndSet(false, true)) return@withContext false
    _isRefreshing.value = true
    try {
      refreshInternal(appContext)
    } finally {
      _isRefreshing.value = false
      refreshInFlight.set(false)
    }
  }

  fun isFeatureEnabled(key: String, default: Boolean = false): Boolean {
    return _config.value.featureFlags[key] ?: default
  }

  fun getVar(key: String, default: String = ""): String {
    return _config.value.remoteVars[key] ?: default
  }

  private fun refreshInternal(appContext: Context): Boolean {
    val rawJson = fetchConfigJson() ?: return false
    val parsed = EclipseRemoteConfigParser.parseAppConfig(rawJson, APP_ID) ?: return false
    _config.value = parsed
    runCatching {
      appContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_CACHED_JSON, rawJson)
        .apply()
    }
    return true
  }

  private fun fetchConfigJson(): String? {
    var connection: HttpURLConnection? = null
    return try {
      val url = URL("$CONFIG_BASE_URL?t=${System.currentTimeMillis()}")
      connection = (url.openConnection() as? HttpURLConnection) ?: return null
      connection.requestMethod = "GET"
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.useCaches = false
      connection.instanceFollowRedirects = true
      connection.setRequestProperty("Accept", "application/json")
      connection.setRequestProperty("Cache-Control", "no-cache")

      if (connection.responseCode !in 200..299) return null

      connection.inputStream.use { input ->
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var totalRead = 0
        while (true) {
          val read = input.read(chunk)
          if (read <= 0) break
          totalRead += read
          if (totalRead > MAX_RESPONSE_BYTES) return null
          buffer.write(chunk, 0, read)
        }
        buffer.toString(StandardCharsets.UTF_8.name())
      }
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { connection?.disconnect() }
    }
  }
}
