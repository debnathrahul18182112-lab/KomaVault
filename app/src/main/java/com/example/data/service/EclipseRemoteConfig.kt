package com.example.data.service

import org.json.JSONArray
import org.json.JSONObject

data class RemoteBanner(
  val enabled: Boolean = false,
  val title: String = "",
  val message: String = "",
  val severity: String = "info",
  val actionUrl: String = "",
)

data class DynamicModule(
  val id: String = "",
  val title: String = "",
  val description: String = "",
  val enabled: Boolean = false,
  val mode: String = "url", // "url" | "inline_html"
  val content: String = "",
)

data class AppRemoteConfig(
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "",
  val banner: RemoteBanner = RemoteBanner(),
  val featureFlags: Map<String, Boolean> = emptyMap(),
  val remoteVars: Map<String, String> = emptyMap(),
  val dynamicModules: List<DynamicModule> = emptyList(),
)

/**
 * Manual org.json parser for Eclipse Core remote configuration.
 * Avoids reflection so R8/ProGuard minification never breaks deserialization.
 */
object EclipseRemoteConfigParser {

  /**
   * Parses the app configuration under `apps[appId]` from the raw Eclipse Core JSON payload.
   * Returns `null` if the JSON is malformed or does not contain an object for [appId].
   */
  fun parseAppConfig(rawJson: String, appId: String): AppRemoteConfig? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return null
    return runCatching {
      val root = JSONObject(trimmed)
      val appsObj = root.optJSONObject("apps") ?: return@runCatching null
      val appObj = appsObj.optJSONObject(appId) ?: return@runCatching null

      val maintenanceMode = appObj.optBoolean("maintenanceMode", false)
      val maintenanceMessage = appObj.optString("maintenanceMessage", "").trim()

      val banner = parseBanner(appObj.optJSONObject("banner"))
      val featureFlags = parseFeatureFlags(appObj.optJSONObject("featureFlags"))
      val remoteVars = parseRemoteVars(appObj.optJSONObject("remoteVars"))
      val dynamicModules = parseDynamicModules(appObj.optJSONArray("dynamicModules"))

      AppRemoteConfig(
        maintenanceMode = maintenanceMode,
        maintenanceMessage = maintenanceMessage,
        banner = banner,
        featureFlags = featureFlags,
        remoteVars = remoteVars,
        dynamicModules = dynamicModules,
      )
    }.getOrNull()
  }

  private fun parseBanner(obj: JSONObject?): RemoteBanner {
    if (obj == null) return RemoteBanner()
    val rawSeverity = obj.optString("severity", "info").trim().lowercase()
    val normalizedSeverity = when (rawSeverity) {
      "warning", "critical", "info" -> rawSeverity
      else -> "info"
    }
    return RemoteBanner(
      enabled = obj.optBoolean("enabled", false),
      title = obj.optString("title", "").trim(),
      message = obj.optString("message", "").trim(),
      severity = normalizedSeverity,
      actionUrl = obj.optString("actionUrl", "").trim(),
    )
  }

  private fun parseFeatureFlags(obj: JSONObject?): Map<String, Boolean> {
    if (obj == null) return emptyMap()
    val result = LinkedHashMap<String, Boolean>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      if (!key.isNullOrBlank() && !obj.isNull(key)) {
        result[key] = obj.optBoolean(key, false)
      }
    }
    return result
  }

  private fun parseRemoteVars(obj: JSONObject?): Map<String, String> {
    if (obj == null) return emptyMap()
    val result = LinkedHashMap<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      if (!key.isNullOrBlank() && !obj.isNull(key)) {
        result[key] = obj.optString(key, "")
      }
    }
    return result
  }

  private fun parseDynamicModules(array: JSONArray?): List<DynamicModule> {
    if (array == null || array.length() == 0) return emptyList()
    val modules = ArrayList<DynamicModule>(array.length())
    for (i in 0 until array.length()) {
      val item = array.optJSONObject(i) ?: continue
      val id = item.optString("id", "").trim()
      val title = item.optString("title", "").trim()
      val description = item.optString("description", "").trim()
      val enabled = item.optBoolean("enabled", false)
      val rawMode = item.optString("mode", "url").trim().lowercase()
      val mode = if (rawMode == "inline_html") "inline_html" else "url"
      val content = item.optString("content", "").trim()
      if (id.isNotEmpty() || title.isNotEmpty()) {
        modules += DynamicModule(
          id = id.ifEmpty { "module_$i" },
          title = title.ifEmpty { id },
          description = description,
          enabled = enabled,
          mode = mode,
          content = content,
        )
      }
    }
    return modules
  }

  /**
   * Validates that an external or module URL uses an explicit http:// or https:// scheme,
   * blocking javascript:, file:, content:, data:, and intent: schemes.
   */
  fun isSafeWebUrl(rawUrl: String?): Boolean {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) return false
    val lower = trimmed.lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://")
  }
}
