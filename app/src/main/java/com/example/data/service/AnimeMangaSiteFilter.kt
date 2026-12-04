package com.example.data.service

import android.net.Uri
import java.util.Locale

/**
 * Curated Anime, Manga, Manhwa, Manhua, Webtoon, and Doujinshi (including 18+/mature)
 * site filter for the in-app Web Reader.
 *
 * Allows:
 *  1. Brave Search (with SafeSearch off) for finding anime/manga sources
 *  2. Any website saved by the user in SavedSiteEntity
 *  3. Known Anime, Manga, Manhwa, Manhua, Webtoon, Scanlation, and 18+/Doujinshi domains
 *  4. Domains or URLs containing anime/manga/manhwa/manhua/webtoon/toon/scans/comic/doujin/hentai keywords
 *     (excluding general news, shopping, social, and streaming portals)
 */
object AnimeMangaSiteFilter {

  private val braveSearchDomains = hashSetOf(
    "search.brave.com",
    "brave.com",
  )

  private val curatedAllowedDomains = hashSetOf(
    // Core Manga, Manhwa, Manhua & Webtoon Readers
    "comix.to",
    "mangadex.org",
    "asuracomic.net",
    "asurascans.com",
    "asuratoon.com",
    "asuracomics.com",
    "anilist.co",
    "myanimelist.net",
    "hianime.to",
    "hianime.sx",
    "hianime.mn",
    "hianime.nz",
    "aniwatchtv.to",
    "aniwatch.to",
    "animepahe.ru",
    "animepahe.com",
    "animepahe.org",
    "animepahe.si",
    "webtoons.com",
    "manganato.com",
    "manganato.gg",
    "natomanga.com",
    "chapmanganato.to",
    "chapmanganato.com",
    "mangakakalot.com",
    "mangakakalot.gg",
    "reaperscans.com",
    "reapertrans.com",
    "flamecomics.xyz",
    "flamecomics.com",
    "flamecomics.me",
    "mangafire.to",
    "bato.to",
    "xbato.com",
    "xbato.net",
    "zbato.com",
    "zbato.net",
    "battwo.com",
    "dto.to",
    "fto.to",
    "hto.to",
    "jto.to",
    "mto.to",
    "nto.to",
    "vto.to",
    "wto.to",
    "comick.io",
    "comick.cc",
    "comick.live",
    "mkissa.to",
    "weebcentral.com",
    "mangasee123.com",
    "mangalife.us",
    "mangareader.to",
    "mangapark.net",
    "mangapark.io",
    "mangapark.to",
    "mangabuddy.com",
    "mangahub.io",
    "mangahere.cc",
    "mangafox.la",
    "fanfox.net",
    "mangabat.com",
    "mangaclash.com",
    "mangakatana.com",
    "mangapill.com",
    "mangago.me",
    "mangaplus.shueisha.co.jp",
    "viz.com",
    "shonenjumpplus.com",
    "comic-walker.com",
    "cubari.moe",
    "dynasty-scans.com",
    "readm.org",
    "readm.today",
    "tcbscans.me",
    "tcbonepiecechapters.com",
    "demonicscans.org",
    "void-scans.com",
    "hivescans.com",
    "hivetoons.org",
    "luminousscans.com",
    "rizzfables.com",
    "suryascans.com",
    "vortexscans.org",
    "arvencomics.com",
    "thunder-scans.com",
    "astralscans.com",
    "templetoons.com",
    "roliascan.com",
    "reset-scans.org",
    "drakescans.com",
    "manhuaplus.com",
    "manhuaus.com",
    "manhuafast.com",
    "manhuatop.org",
    "manhwaclan.com",
    "manhwatop.com",
    "manhwabtt.com",
    "manhwaz.com",
    "manhwax.com",
    "topmanhua.com",
    "kunmanga.com",
    "harimanga.com",
    "zinmanga.com",
    "1stkissmanga.me",
    "lilymanga.net",
    "tapas.io",
    "tappytoon.com",
    "lezhinus.com",
    "lezhin.com",
    "manta.net",
    "pocketcomics.com",
    "globalcomix.com",
    "inkr.com",
    "novelupdates.com",
    "rawkuma.com",
    "klmanga.com",
    "weloma.art",
    "nicomanga.com",
    "mangabats.com",
    "atsumaru.moe",
    "kotatsu.app",
    "mihon.app",

    // Anime Streaming & Trackers
    "kitsu.app",
    "kitsu.io",
    "livechart.me",
    "anidb.net",
    "animenewsnetwork.com",
    "crunchyroll.com",
    "hidive.com",
    "miruro.tv",
    "miruro.to",
    "kaido.to",
    "allanime.to",
    "yugenanime.tv",
    "animekai.to",
    "anikai.to",
    "zoro.to",
    "9animetv.to",
    "aniwave.to",
    "gogoanime3.co",
    "anitaku.pe",
    "anix.to",
    "kickassanime.am",
    "nyaa.si",
    "sukebei.nyaa.si",

    // Mature / 18+ Manga, Manhwa, Manhua, & Doujinshi (Uncensored)
    "nhentai.net",
    "nhentai.to",
    "nhentai.xxx",
    "e-hentai.org",
    "exhentai.org",
    "hitomi.la",
    "hentainexus.com",
    "hentai2read.com",
    "hentaifox.com",
    "imhentai.xxx",
    "asmhentai.com",
    "simply-hentai.com",
    "pururin.to",
    "tsumino.com",
    "fakku.net",
    "irodoricomics.com",
    "toonily.com",
    "toonily.net",
    "toonily.me",
    "hiperdex.com",
    "hipercool.com",
    "manhwa18.com",
    "manhwa18.cc",
    "manhwa18.net",
    "manhwa18.org",
    "manhwahub.net",
    "manhwas.men",
    "manhwahentai.me",
    "manytoon.com",
    "manytoon.club",
    "omegascans.org",
    "toongod.org",
    "toongod.com",
    "toptoonplus.com",
    "toptoon.com",
    "toomics.com",
    "webtoon.xyz",
    "pornhwa.io",
    "pornhwaclub.com",
    "hentai.tv",
    "hanime.tv",
    "hentaihaven.xxx",
    "hentaimama.io",
    "muchohentai.com",
    "doujindesu.tv",
    "doujinshi.org",
    "hdoujin.org",
    "koharu.to",
    "schale.network",
    "anchira.to",
    "luscious.net",
    "multporn.net",
    "8muses.com",
    "hentairead.com",
    "hentaiera.com",
    "hentaizap.com",
    "hentairox.com",
    "milftoon.xxx",
    "allporncomic.com",
    "readhentai.me",
    "wnacg.com",
    "jmcomic.me",
    "18comic.vip",
  )

  /**
   * General non-anime/manga domains (shopping, news, social, general search/video portals)
   * that are strictly blocked even if a URL path happens to mention "anime" or "manga",
   * unless the user explicitly saves them.
   */
  private val generalNonAnimeDomains = hashSetOf(
    "amazon.com",
    "amazon.in",
    "amazon.co.uk",
    "amazon.co.jp",
    "amazon.de",
    "amazon.ca",
    "ebay.com",
    "walmart.com",
    "flipkart.com",
    "aliexpress.com",
    "temu.com",
    "shein.com",
    "target.com",
    "bestbuy.com",
    "etsy.com",
    "shopify.com",
    "facebook.com",
    "fb.com",
    "instagram.com",
    "twitter.com",
    "x.com",
    "tiktok.com",
    "linkedin.com",
    "snapchat.com",
    "pinterest.com",
    "reddit.com",
    "quora.com",
    "threads.net",
    "whatsapp.com",
    "youtube.com",
    "youtu.be",
    "twitch.tv",
    "netflix.com",
    "primevideo.com",
    "disneyplus.com",
    "hulu.com",
    "spotify.com",
    "cnn.com",
    "bbc.com",
    "bbc.co.uk",
    "nytimes.com",
    "foxnews.com",
    "theguardian.com",
    "washingtonpost.com",
    "reuters.com",
    "apnews.com",
    "forbes.com",
    "bloomberg.com",
    "espn.com",
    "indiatimes.com",
    "ndtv.com",
    "google.com",
    "bing.com",
    "yahoo.com",
    "duckduckgo.com",
    "wikipedia.org",
    "medium.com",
    "imdb.com",
    "paypal.com",
    "chase.com",
    "bankofamerica.com",
  )

  private val domainKeywords = listOf(
    "anime",
    "manga",
    "manhwa",
    "manhua",
    "webtoon",
    "toon",
    "scans",
    "scanlation",
    "comic",
    "comix",
    "doujin",
    "hentai",
    "pornhwa",
    "otaku",
    "weeb",
    "waifu",
    "senpai",
    "shonen",
    "shounen",
    "shojo",
    "seinen",
    "isekai",
    "ecchi",
    "yuri",
    "yaoi",
    "aniwatch",
    "hianime",
    "gogoanim",
    "9anim",
    "animix",
    "rawkuma",
    "bato",
  )

  private val urlPathKeywords = listOf(
    "/anime",
    "/manga",
    "/manhwa",
    "/manhua",
    "/webtoon",
    "/doujin",
    "/hentai",
    "/pornhwa",
    "/scans",
    "/comics",
    "/comic/",
    "/chapter",
  )

  fun isBraveSearchUrl(url: String): Boolean {
    val host = AdShieldEngine.extractDomain(url)
    return host == "search.brave.com" || host.endsWith(".search.brave.com")
  }

  /**
   * Returns true if the URL is permitted in the Anime/Manga/Manhwa/Manhua/Doujinshi Web Reader.
   */
  fun isAllowedUrl(url: String, userSavedDomains: Set<String>): Boolean {
    val components = parseUrlComponents(url) ?: return false
    val scheme = components.scheme
    if (scheme != "http" && scheme != "https") return false

    val host = components.host
    if (host.isBlank()) return false

    // 1. Always allow Brave Search (used for discovering anime/manga/doujinshi sources)
    if (matchesAnyDomain(host, braveSearchDomains)) return true

    // 2. Always allow any domain saved by the user in SavedSiteEntity or session overrides
    if (matchesAnyDomain(host, userSavedDomains)) return true

    // 3. Always allow curated Anime/Manga/Manhwa/Manhua/Webtoon/18+ Doujinshi domains
    if (matchesAnyDomain(host, curatedAllowedDomains)) return true

    // 4. Reject known general shopping/news/social/portal sites
    if (matchesAnyDomain(host, generalNonAnimeDomains)) return false

    // 5. Allow domains containing anime/manga/manhwa/manhua/webtoon/toon/scans/comic/doujin/hentai keywords
    if (domainKeywords.any { host.contains(it) }) return true

    // 6. Allow niche sites whose URL path explicitly targets manga/anime/manhwa/manhua/doujin/scans
    val pathAndQuery = components.pathAndQuery
    if (urlPathKeywords.any { pathAndQuery.contains(it) }) return true

    return false
  }

  fun extractOriginUrl(url: String): String {
    val components = parseUrlComponents(url) ?: return url
    return "${components.scheme}://${components.rawHost}"
  }

  fun suggestedSiteName(url: String): String {
    val host = AdShieldEngine.extractDomain(url)
    if (host.isBlank()) return "Anime/Manga Site"
    val core = host.substringBefore(".")
    return core.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
      .ifBlank { host }
  }

  private data class ParsedUrlComponents(
    val scheme: String,
    val rawHost: String,
    val host: String,
    val pathAndQuery: String,
  )

  private fun parseUrlComponents(url: String): ParsedUrlComponents? {
    val androidUri = runCatching { Uri.parse(url) }.getOrNull()
    val aScheme = runCatching { androidUri?.scheme }.getOrNull()
    val aHost = runCatching { androidUri?.host }.getOrNull()
    if (!aScheme.isNullOrBlank() && !aHost.isNullOrBlank()) {
      val path = runCatching { androidUri?.path }.getOrNull().orEmpty()
      val query = runCatching { androidUri?.query }.getOrNull().orEmpty()
      return ParsedUrlComponents(
        scheme = aScheme.lowercase(Locale.US),
        rawHost = aHost.lowercase(Locale.US),
        host = aHost.lowercase(Locale.US).removePrefix("www."),
        pathAndQuery = "$path?$query".lowercase(Locale.US),
      )
    }

    val javaUri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
    val jScheme = javaUri.scheme?.lowercase(Locale.US).orEmpty()
    val jHost = javaUri.host?.lowercase(Locale.US).orEmpty()
    if (jScheme.isBlank() || jHost.isBlank()) return null
    val path = javaUri.rawPath.orEmpty()
    val query = javaUri.rawQuery.orEmpty()
    return ParsedUrlComponents(
      scheme = jScheme,
      rawHost = jHost,
      host = jHost.removePrefix("www."),
      pathAndQuery = "$path?$query".lowercase(Locale.US),
    )
  }

  private fun matchesAnyDomain(host: String, domainSet: Set<String>): Boolean {
    if (host.isBlank() || domainSet.isEmpty()) return false
    var candidate = host.lowercase(Locale.US).removePrefix("www.")
    while (candidate.isNotEmpty()) {
      if (candidate in domainSet) return true
      val dot = candidate.indexOf('.')
      if (dot == -1) break
      candidate = candidate.substring(dot + 1)
    }
    return false
  }
}
