package com.example.data.service

import android.content.Context
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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
 * Fetches from the GitHub Contents API first for 0-second CDN latency and automatically
 * falls back to raw.githubusercontent.com on any non-200 response (e.g., HTTP 403 rate limit).
 */
object EclipseRemoteManager {

  private const val APP_ID = "yomi"
  private const val PREFS_NAME = "yomi_eclipse_remote_prefs"
  private const val KEY_CACHED_JSON = "cached_apps_config_json"
  private const val GITHUB_API_CONTENTS_URL =
    "https://api.github.com/repos/debnathrahul18182112-lab/Hikari-Deck/contents/remote-control/apps-config.json"
  private const val RAW_FALLBACK_BASE_URL =
    "https://raw.githubusercontent.com/debnathrahul18182112-lab/Hikari-Deck/main/remote-control/apps-config.json"
  private const val USER_AGENT = "EclipseCore-Android"
  private const val CONNECT_TIMEOUT_MS = 6_000
  private const val READ_TIMEOUT_MS = 6_000
  private const val MAX_RESPONSE_BYTES = 512 * 1024
  const val RESUME_THROTTLE_MS = 15_000L

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val hydrated = AtomicBoolean(false)
  private val refreshInFlight = AtomicBoolean(false)
  private val lastRefreshAttemptMs = AtomicLong(0L)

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
   * Pass [minIntervalMs] (e.g., [RESUME_THROTTLE_MS]) to throttle frequent lifecycle calls.
   */
  fun refresh(context: Context, minIntervalMs: Long = 0L) {
    val appContext = context.applicationContext
    hydrate(appContext)
    val now = System.currentTimeMillis()
    if (minIntervalMs > 0L && now - lastRefreshAttemptMs.get() < minIntervalMs) {
      return
    }
    if (!refreshInFlight.compareAndSet(false, true)) return
    lastRefreshAttemptMs.set(now)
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
    lastRefreshAttemptMs.set(System.currentTimeMillis())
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
    // 1. Primary: GitHub Contents API (0-second CDN delay)
    val apiRaw = fetchUrl(
      urlString = GITHUB_API_CONTENTS_URL,
      acceptHeader = "application/vnd.github.raw+json",
      requireExactHttp200 = true,
    )
    if (!apiRaw.isNullOrBlank()) {
      return apiRaw
    }

    // 2. Fallback: raw.githubusercontent.com with cache-buster (e.g., on HTTP 403 rate limit)
    return fetchUrl(
      urlString = "$RAW_FALLBACK_BASE_URL?t=${System.currentTimeMillis()}",
      acceptHeader = "application/json",
      requireExactHttp200 = false,
    )
  }

  private fun fetchUrl(
    urlString: String,
    acceptHeader: String,
    requireExactHttp200: Boolean,
  ): String? {
    var connection: HttpURLConnection? = null
    return try {
      val url = URL(urlString)
      connection = (url.openConnection() as? HttpURLConnection) ?: return null
      connection.requestMethod = "GET"
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.useCaches = false
      connection.instanceFollowRedirects = true
      connection.setRequestProperty("Accept", acceptHeader)
      connection.setRequestProperty("Cache-Control", "no-cache")
      connection.setRequestProperty("User-Agent", USER_AGENT)

      val code = connection.responseCode
      val ok = if (requireExactHttp200) code == HttpURLConnection.HTTP_OK else code in 200..299
      if (!ok) return null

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
