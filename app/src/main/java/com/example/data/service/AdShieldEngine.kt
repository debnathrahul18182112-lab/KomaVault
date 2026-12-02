package com.example.data.service

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * 3-Layer Ad & Popup Shield Engine:
 * 1. O(1) host suffix lookup against built-in + custom blocked ad domains
 * 2. Strict scheme & redirect/popup blocker (intent://, market://, tel:, spam redirects)
 * 3. Non-destructive cosmetic CSS/JS overlay hider preserving manga <img>/<canvas>
 */
object AdShieldEngine {

  private val builtInAdDomains: HashSet<String> = hashSetOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "googletagservices.com",
    "pagead2.googlesyndication.com",
    "adservice.google.com",
    "popads.net",
    "popcash.net",
    "propellerads.com",
    "propellerclick.com",
    "adsterra.com",
    "highperformanceformat.com",
    "profitablecpmrate.com",
    "topcreativeformat.com",
    "exoclick.com",
    "exosrv.com",
    "realsrv.com",
    "juicyads.com",
    "mgid.com",
    "taboola.com",
    "outbrain.com",
    "hilltopads.net",
    "hilltopads.com",
    "clickadu.com",
    "clickadu.net",
    "ad-maven.com",
    "admaven.com",
    "a-ads.com",
    "trafficjunky.net",
    "trafficjunky.com",
    "adroll.com",
    "revcontent.com",
    "adnxs.com",
    "criteo.com",
    "criteo.net",
    "pubmatic.com",
    "rubiconproject.com",
    "openx.net",
    "smartadserver.com",
    "adsrvr.org",
    "amazon-adsystem.com",
    "moatads.com",
    "zedo.com",
    "bidswitch.net",
    "casalemedia.com",
    "onclkds.com",
    "onclickalgo.com",
    "pushame.com",
    "pushub.net",
    "notifpush.com",
    "mc.yandex.ru",
    "1xbet.com",
    "melbet.com",
    "bet365.com",
    "betway.com",
    "mostbet.com",
    "stake.com",
    "adskeeper.com",
    "adskeeper.co.uk",
    "tsyndicate.com",
    "trafficstars.com",
    "plugrush.com",
    "ero-advertising.com",
    "adtng.com",
    "adnium.com",
    "monetag.com",
    "alwingulla.com",
    "in-page-push.com",
    "acscdn.com",
  )

  private val blockedSchemes = setOf(
    "intent",
    "market",
    "tel",
    "sms",
    "smsto",
    "mailto",
    "javascript",
    "file",
    "content",
    "blob",
  )

  private val suspiciousRedirectTokens = listOf(
    "popunder",
    "popads",
    "click.php?key=",
    "/afu.php",
    "/redirect/ad",
    "betting",
    "casino-bonus",
    "1xbet",
    "adclick",
  )

  const val MOBILE_CHROME_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
      "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  const val DESKTOP_CHROME_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
      "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

  /**
   * Resolves arbitrary user input into an in-app HTTPS URL or in-app search query.
   */
  fun resolveUserInputToUrl(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return "https://comix.to"

    if (trimmed.startsWith("https://", ignoreCase = true) ||
      trimmed.startsWith("http://", ignoreCase = true)
    ) {
      return trimmed
    }

    val looksLikeDomain = !trimmed.contains(" ") &&
      trimmed.contains(".") &&
      !trimmed.startsWith(".") &&
      !trimmed.endsWith(".")

    return if (looksLikeDomain) {
      "https://$trimmed"
    } else {
      val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
      "https://duckduckgo.com/?q=$encoded"
    }
  }

  fun extractDomain(url: String): String {
    val parsedHost = runCatching { Uri.parse(url).host }.getOrNull().orEmpty()
    return parsedHost.lowercase(Locale.US).removePrefix("www.")
  }

  fun isDomainWhitelisted(host: String, whitelistedDomains: Set<String>): Boolean {
    if (host.isBlank() || whitelistedDomains.isEmpty()) return false
    val cleanHost = host.lowercase(Locale.US).removePrefix("www.")
    if (cleanHost in whitelistedDomains) return true
    var idx = cleanHost.indexOf('.')
    while (idx != -1) {
      val parent = cleanHost.substring(idx + 1)
      if (parent in whitelistedDomains) return true
      idx = cleanHost.indexOf('.', idx + 1)
    }
    return false
  }

  /**
   * Layer 1: Fast O(1) suffix host match against built-in + user-blocked domains.
   */
  fun shouldBlockRequest(
    requestUrl: String,
    pageDomain: String,
    customBlockedDomains: Set<String>,
    whitelistedDomains: Set<String>,
  ): Boolean {
    if (isDomainWhitelisted(pageDomain, whitelistedDomains)) return false
    val host = extractDomain(requestUrl)
    if (host.isBlank()) return false
    if (isDomainWhitelisted(host, whitelistedDomains)) return false

    // Check exact host and all parent suffixes in O(labels)
    var candidate = host
    while (candidate.isNotEmpty()) {
      if (candidate in builtInAdDomains || candidate in customBlockedDomains) {
        return true
      }
      val dot = candidate.indexOf('.')
      if (dot == -1) break
      candidate = candidate.substring(dot + 1)
    }

    val lowerUrl = requestUrl.lowercase(Locale.US)
    return suspiciousRedirectTokens.any { lowerUrl.contains(it) }
  }

  /**
   * Layer 2: Blocks non-HTTP schemes, ad/betting redirects, and off-domain popup hijacks.
   */
  fun shouldBlockNavigation(
    targetUrl: String,
    currentPageDomain: String,
    shieldActive: Boolean,
    customBlockedDomains: Set<String>,
    whitelistedDomains: Set<String>,
  ): Boolean {
    val parsed = runCatching { Uri.parse(targetUrl) }.getOrNull() ?: return true
    val scheme = parsed.scheme?.lowercase(Locale.US).orEmpty()

    if (scheme in blockedSchemes || (scheme != "http" && scheme != "https")) {
      return true
    }

    if (!shieldActive || isDomainWhitelisted(currentPageDomain, whitelistedDomains)) {
      return false
    }

    return shouldBlockRequest(
      requestUrl = targetUrl,
      pageDomain = currentPageDomain,
      customBlockedDomains = customBlockedDomains,
      whitelistedDomains = whitelistedDomains,
    )
  }

  fun emptyBlockedResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    204,
    "No Content",
    mapOf("Access-Control-Allow-Origin" to "*"),
    ByteArrayInputStream(ByteArray(0)),
  )

  /**
   * Layer 3: Non-destructive cosmetic CSS/JS hider injected in onPageFinished.
   * Never hides manga <img> or <canvas> elements.
   */
  val cosmeticAdHiderScript: String = """
    (function() {
      try {
        if (window.__komaShieldApplied) return;
        window.__komaShieldApplied = true;
        var style = document.createElement('style');
        style.id = 'komavault-ad-shield';
        style.textContent = [
          'ins.adsbygoogle, iframe[src*="doubleclick"], iframe[src*="googlesyndication"],',
          'iframe[src*="exoclick"], iframe[src*="adsterra"], iframe[src*="juicyads"],',
          'iframe[src*="popads"], iframe[src*="propeller"], iframe[src*="mgid"],',
          'iframe[id^="google_ads"], div[id^="google_ads"], .ad-banner, .ads-banner,',
          '.sticky-ad, .floating-ad, .ad-overlay, .popunder-overlay, [class*="ad-container"],',
          '[id*="taboola"], [id*="outbrain"], [class*="mgid"], [data-ad-slot]',
          '{ display: none !important; visibility: hidden !important; height: 0 !important; pointer-events: none !important; }'
        ].join(' ');
        (document.head || document.documentElement).appendChild(style);
        window.open = function() { return null; };
      } catch (e) {}
    })();
  """.trimIndent()
}
