package com.example.data.service

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * 4-Layer Zero-Flash Ad & Popup Shield Engine:
 * 1. Zero-flash document-start JavaScript (`WebViewCompat.addDocumentStartJavaScript`) blocking
 *    `window.open` popups & hiding ad overlays BEFORE initial page render
 * 2. O(1) host suffix lookup against expanded EasyList / Brave Shields ad & popunder blocklist
 * 3. Strict scheme & redirect/popup blocker (intent://, market://, tel:, popunder redirects)
 * 4. Non-destructive cosmetic CSS/JS overlay hider fallback preserving manga <img>/<canvas>/<video>
 */
object AdShieldEngine {

  private val builtInAdDomains: HashSet<String> = hashSetOf(
    // Google & Major Display Ad Networks
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "googletagservices.com",
    "googletagmanager.com",
    "google-analytics.com",
    "pagead2.googlesyndication.com",
    "adservice.google.com",
    "tpc.googlesyndication.com",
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
    "indexww.com",
    "33across.com",
    "lijit.com",
    "sovrn.com",
    "triplelift.com",
    "sharethrough.com",
    "undertone.com",
    "teads.tv",
    "spotxchange.com",
    "vidazoo.com",
    "connatix.com",
    "primis.tech",
    "anyclip.com",
    "adform.net",
    "adroll.com",
    "revcontent.com",
    "taboola.com",
    "outbrain.com",
    "mgid.com",
    "clck.mgid.com",
    "servicer.mgid.com",
    "jsc.mgid.com",
    "adskeeper.com",
    "adskeeper.co.uk",
    "bidgear.com",
    "adtrue.com",
    "adblade.com",
    "bidvertiser.com",
    "infolinks.com",
    "chitika.com",
    "pubfuture.com",
    "pubfuture-ad.com",

    // Popunder, Popads, In-Page Push & Manga/Anime Site Ad Networks
    "popads.net",
    "popcash.net",
    "popmyads.com",
    "propellerads.com",
    "propellerclick.com",
    "propeller-tracking.com",
    "propu.sh",
    "monetag.com",
    "adsterra.com",
    "highperformanceformat.com",
    "highrevenuegate.com",
    "toprevenuegate.com",
    "revenuecpmgate.com",
    "profitablecpmrate.com",
    "profitabledisplaynetwork.com",
    "profitablegatecpm.com",
    "effectivegatecpm.com",
    "topcreativeformat.com",
    "wayfarerorthodox.com",
    "discreetfield.com",
    "gossipering.com",
    "hilltopads.net",
    "hilltopads.com",
    "clickadu.com",
    "clickadu.net",
    "ad-maven.com",
    "admaven.com",
    "adcash.com",
    "acscdn.com",
    "acint.net",
    "ufpcdn.com",
    "bcloudhost.com",
    "a-ads.com",
    "galaksion.com",
    "richpush.co",
    "richads.com",
    "evadav.com",
    "pushhouse.net",
    "rollerads.com",
    "kadam.net",
    "zeropark.com",
    "directrev.com",
    "onclkds.com",
    "onclasrv.com",
    "onclickalgo.com",
    "onclickmax.com",
    "onclicktop.com",
    "onclickperformance.com",
    "deloplen.com",
    "dolohen.com",
    "pushame.com",
    "pushub.net",
    "pushwhy.com",
    "pushno.com",
    "notifpush.com",
    "in-page-push.com",
    "alwingulla.com",
    "whoursie.com",
    "glizauvo.net",
    "stoampaliy.net",
    "thaudray.com",
    "vemtoutcheeg.com",
    "gleecheek.net",
    "choupsee.com",
    "grookilteepsou.net",
    "outoctillery.com",
    "bvtpk.com",
    "wpadmngr.com",
    "o333o.com",
    "optnx.com",
    "dtscout.com",
    "adspyglass.com",

    // Adult / Manga-Aggregator Popunder & Banner Networks
    "exoclick.com",
    "exosrv.com",
    "exdynsrv.com",
    "realsrv.com",
    "magsrv.com",
    "pemsrv.com",
    "juicyads.com",
    "trafficjunky.net",
    "trafficjunky.com",
    "trafficstars.com",
    "trafficfactory.biz",
    "tsyndicate.com",
    "mnaspm.com",
    "xlirdr.com",
    "plugrush.com",
    "ero-advertising.com",
    "adtng.com",
    "adnium.com",
    "chaturbate.com",
    "stripchat.com",
    "bongacams.com",
    "livejasmin.com",
    "camsoda.com",

    // Betting / Casino Spam Redirects
    "1xbet.com",
    "melbet.com",
    "bet365.com",
    "betway.com",
    "mostbet.com",
    "linebet.com",
    "parimatch.com",
    "stake.com",
    "bc.game",
    "roobet.com",
    "22bet.com",

    // EasyList / Brave Shields Trackers & Telemetry
    "mc.yandex.ru",
    "an.yandex.ru",
    "scorecardresearch.com",
    "quantserve.com",
    "demdex.net",
    "krxd.net",
    "bluekai.com",
    "rlcdn.com",
    "tapad.com",
    "adsafeprotected.com",
    "doubleverify.com",
    "omtrdc.net",
    "hotjar.com",
    "clarity.ms",
    "ads-twitter.com",
    "analytics.tiktok.com",
    "bat.bing.com",
    "pippio.com",
    "unityads.unity3d.com",
    "applovin.com",
    "ironsrc.com",
    "inmobi.com",
    "chartboost.com",
    "startappservice.com",
    "mintegral.com",
    "vungle.com",
    "adcolony.com",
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
    "pop.js",
    "popunder.js",
    "click.php?key=",
    "/afu.php",
    "/redirect/ad",
    "betting",
    "casino-bonus",
    "1xbet",
    "adclick",
    "pagead/js/adsbygoogle",
    "in-page-push",
    "aclib.runpop",
    "adsterra",
  )

  const val MOBILE_CHROME_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
      "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  const val DESKTOP_CHROME_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
      "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

  /**
   * Resolves arbitrary user input into an in-app HTTPS URL or Brave Search query (safesearch=off).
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
      "https://search.brave.com/search?q=$encoded&safesearch=off"
    }
  }

  fun extractDomain(url: String): String {
    val androidHost = runCatching { Uri.parse(url).host }.getOrNull()
    val host = if (!androidHost.isNullOrBlank()) {
      androidHost
    } else {
      runCatching { URI(url).host }.getOrNull().orEmpty()
    }
    return host.lowercase(Locale.US).removePrefix("www.")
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

  @Volatile
  private var cachedRemoteCsv: String = ""

  @Volatile
  private var cachedRemoteDomains: Set<String> = emptySet()

  /**
   * Parses a comma-separated list of remote ad/popup domains from Eclipse Core
   * (trims whitespace, lowercases, strips optional scheme/path/leading dots/www, ignores blanks).
   */
  fun parseRemoteBlockedDomains(rawCsv: String): Set<String> {
    if (rawCsv.isBlank()) return emptySet()
    val result = HashSet<String>()
    for (token in rawCsv.split(',')) {
      val normalized = token
        .trim()
        .lowercase(Locale.US)
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
        .trimStart('.')
        .removePrefix("www.")
      if (normalized.isNotBlank()) {
        result.add(normalized)
      }
    }
    return result
  }

  /**
   * Thread-safe memoized lookup for [parseRemoteBlockedDomains] so WebView IO threads
   * react immediately to EclipseRemoteManager updates without re-splitting CSV on every request.
   */
  fun getCachedRemoteBlockedDomains(rawCsv: String): Set<String> {
    if (rawCsv == cachedRemoteCsv) return cachedRemoteDomains
    val parsed = parseRemoteBlockedDomains(rawCsv)
    cachedRemoteDomains = parsed
    cachedRemoteCsv = rawCsv
    return parsed
  }

  /**
   * Returns a merged domain set combining Yomi's built-in ad-block defaults with remote Eclipse domains.
   */
  fun mergedBlockedDomains(remoteCsv: String): Set<String> {
    val remote = getCachedRemoteBlockedDomains(remoteCsv)
    if (remote.isEmpty()) return builtInAdDomains
    return HashSet<String>(builtInAdDomains.size + remote.size).apply {
      addAll(builtInAdDomains)
      addAll(remote)
    }
  }

  /**
   * Layer 2: Fast O(1) suffix host match against built-in, user-blocked, and Eclipse remote domains.
   * When [strictBlockingEnabled] is false, extra strict URL heuristic blocking is bypassed while
   * merged domain rules remain active.
   */
  fun shouldBlockRequest(
    requestUrl: String,
    pageDomain: String,
    customBlockedDomains: Set<String>,
    whitelistedDomains: Set<String>,
    remoteBlockedDomains: Set<String> = emptySet(),
    strictBlockingEnabled: Boolean = true,
  ): Boolean {
    if (isDomainWhitelisted(pageDomain, whitelistedDomains)) return false
    val host = extractDomain(requestUrl)
    if (host.isBlank()) return false
    if (isDomainWhitelisted(host, whitelistedDomains)) return false

    // Check exact host and all parent suffixes in O(labels)
    var candidate = host
    while (candidate.isNotEmpty()) {
      if (
        candidate in builtInAdDomains ||
        candidate in customBlockedDomains ||
        candidate in remoteBlockedDomains
      ) {
        return true
      }
      val dot = candidate.indexOf('.')
      if (dot == -1) break
      candidate = candidate.substring(dot + 1)
    }

    if (!strictBlockingEnabled) return false

    val lowerUrl = requestUrl.lowercase(Locale.US)
    return suspiciousRedirectTokens.any { lowerUrl.contains(it) }
  }

  /**
   * Layer 3: Blocks non-HTTP schemes, ad/betting redirects, and off-domain popup hijacks.
   */
  fun shouldBlockNavigation(
    targetUrl: String,
    currentPageDomain: String,
    shieldActive: Boolean,
    customBlockedDomains: Set<String>,
    whitelistedDomains: Set<String>,
    remoteBlockedDomains: Set<String> = emptySet(),
    strictBlockingEnabled: Boolean = true,
  ): Boolean {
    val scheme = extractScheme(targetUrl) ?: return true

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
      remoteBlockedDomains = remoteBlockedDomains,
      strictBlockingEnabled = strictBlockingEnabled,
    )
  }

  private fun extractScheme(url: String): String? {
    val androidScheme = runCatching { Uri.parse(url).scheme }.getOrNull()
    val resolved = if (!androidScheme.isNullOrBlank()) {
      androidScheme
    } else {
      runCatching { URI(url).scheme }.getOrNull()
    }
    return resolved?.lowercase(Locale.US)
  }

  fun emptyBlockedResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "utf-8",
    ByteArrayInputStream(ByteArray(0)),
  )

  private val cosmeticCssRules: String = listOf(
    "ins.adsbygoogle",
    "iframe[src*=\"doubleclick\"]",
    "iframe[src*=\"googlesyndication\"]",
    "iframe[src*=\"exoclick\"]",
    "iframe[src*=\"exosrv\"]",
    "iframe[src*=\"realsrv\"]",
    "iframe[src*=\"magsrv\"]",
    "iframe[src*=\"adsterra\"]",
    "iframe[src*=\"juicyads\"]",
    "iframe[src*=\"popads\"]",
    "iframe[src*=\"propeller\"]",
    "iframe[src*=\"hilltopads\"]",
    "iframe[src*=\"clickadu\"]",
    "iframe[src*=\"monetag\"]",
    "iframe[src*=\"mgid\"]",
    "iframe[src*=\"adskeeper\"]",
    "iframe[src*=\"trafficjunky\"]",
    "iframe[src*=\"trafficstars\"]",
    "iframe[src*=\"tsyndicate\"]",
    "iframe[src*=\"highperformanceformat\"]",
    "iframe[src*=\"profitablecpmrate\"]",
    "iframe[src*=\"bidgear\"]",
    "iframe[id^=\"google_ads\"]",
    "div[id^=\"google_ads\"]",
    "div[id^=\"aswift_\"]",
    ".ad-banner",
    ".ads-banner",
    ".ads-box",
    ".ad-wrapper",
    ".ads-wrapper",
    ".sticky-ad",
    ".sticky-ads",
    ".floating-ad",
    ".floating-ads",
    ".ad-overlay",
    ".popunder-overlay",
    ".popup-ad",
    ".interstitial-ad",
    "[class*=\"ad-container\"]",
    "[class*=\"ads-container\"]",
    "[id*=\"taboola\"]",
    "[id*=\"outbrain\"]",
    "[class*=\"mgid\"]",
    "[id*=\"mgid\"]",
    "[data-ad-slot]",
    "[data-ad-client]",
    "a[href*=\"1xbet\"]",
    "a[href*=\"melbet\"]",
    "a[href*=\"mostbet\"]",
    "a[href*=\"popads.net\"]",
    "a[href*=\"exoclick.com\"]",
  ).joinToString(", ") +
    " { display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; opacity: 0 !important; pointer-events: none !important; }"

  private fun jsStringLiteral(value: String): String = buildString(value.length + 16) {
    append('"')
    for (ch in value) {
      when (ch) {
        '\\' -> append("\\\\")
        '"' -> append("\\\"")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        else -> append(ch)
      }
    }
    append('"')
  }

  /**
   * Layer 1 (Zero-Flash): Executed at document-start via WebViewCompat.addDocumentStartJavaScript
   * BEFORE HTML parsing / first paint. Immediately neutralizes window.open popups and injects
   * cosmetic ad-hiding rules the instant documentElement/head exists.
   * Strictly preserves manga <img>, <canvas>, <video>, and Cloudflare widgets.
   */
  val documentStartAdShieldScript: String = """
    (function() {
      try {
        if (window.__komaDocStartShield) return;
        window.__komaDocStartShield = true;

        var noopOpen = function() { return null; };
        try {
          Object.defineProperty(window, 'open', {
            value: noopOpen,
            writable: false,
            configurable: true
          });
        } catch (_) {
          window.open = noopOpen;
        }

        var cssText = ${jsStringLiteral(cosmeticCssRules)};
        var injectStyle = function() {
          if (document.getElementById('komavault-ad-shield')) return true;
          var root = document.head || document.documentElement;
          if (!root) return false;
          var style = document.createElement('style');
          style.id = 'komavault-ad-shield';
          style.textContent = cssText;
          root.appendChild(style);
          return true;
        };

        if (!injectStyle() && typeof MutationObserver !== 'undefined') {
          var obs = new MutationObserver(function() {
            if (injectStyle()) {
              obs.disconnect();
            }
          });
          obs.observe(document, { childList: true, subtree: true });
        }

        document.addEventListener('DOMContentLoaded', function() {
          injectStyle();
        }, { once: true });
      } catch (e) {}
    })();
  """.trimIndent()

  /**
   * Layer 4 (Fallback): Non-destructive cosmetic CSS/JS hider injected in onPageFinished
   * for WebViews without DOCUMENT_START_JAVASCRIPT support and late-injected ad overlays.
   * Never hides manga <img>, <canvas>, or <video> elements.
   */
  val cosmeticAdHiderScript: String = """
    (function() {
      try {
        window.open = function() { return null; };
        if (!document.getElementById('komavault-ad-shield')) {
          var style = document.createElement('style');
          style.id = 'komavault-ad-shield';
          style.textContent = ${jsStringLiteral(cosmeticCssRules)};
          (document.head || document.documentElement).appendChild(style);
        }
      } catch (e) {}
    })();
  """.trimIndent()
}
