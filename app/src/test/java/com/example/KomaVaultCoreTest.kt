package com.example

import com.example.data.local.SavedSiteEntity
import com.example.data.local.SiteCategories
import com.example.data.reader.NaturalOrderComparator
import com.example.data.service.AdShieldEngine
import com.example.data.service.AnimeMangaSiteFilter
import com.example.data.service.GistSyncService
import com.example.data.service.GitHubAssetDto
import com.example.data.service.GitHubReleaseDto
import com.example.data.service.GithubUpdaterService
import com.example.data.service.KomaVaultBackupPayload
import com.example.data.service.RemoteManifestDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KomaVaultCoreTest {

  @Test
  fun `natural order sorts chapters and pages numerically`() {
    val unsorted = listOf("ch10", "ch2", "ch1", "ch20", "ch3")
    val sorted = unsorted.sortedWith(NaturalOrderComparator)
    assertEquals(listOf("ch1", "ch2", "ch3", "ch10", "ch20"), sorted)

    val pages = listOf("page_10.jpg", "page_2.jpg", "page_1.jpg")
    assertEquals(listOf("page_1.jpg", "page_2.jpg", "page_10.jpg"), pages.sortedWith(NaturalOrderComparator))
  }

  @Test
  fun `ad shield resolves domains and brave search queries with safesearch off`() {
    assertEquals("https://comix.to", AdShieldEngine.resolveUserInputToUrl("comix.to"))
    assertEquals("https://mangadex.org/titles", AdShieldEngine.resolveUserInputToUrl("https://mangadex.org/titles"))
    val searchUrl = AdShieldEngine.resolveUserInputToUrl("solo leveling manhwa")
    assertTrue(searchUrl.startsWith("https://search.brave.com/search?q="))
    assertTrue(searchUrl.endsWith("&safesearch=off"))
  }

  @Test
  fun `ad shield blocks expanded easylist and popunder domains`() {
    assertTrue(
      AdShieldEngine.shouldBlockRequest(
        requestUrl = "https://cdn.popads.net/pop.js",
        pageDomain = "comix.to",
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
      )
    )
    assertTrue(
      AdShieldEngine.shouldBlockRequest(
        requestUrl = "https://scripts.monetag.com/tag.min.js",
        pageDomain = "mangadex.org",
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
      )
    )
    assertFalse(
      AdShieldEngine.shouldBlockRequest(
        requestUrl = "https://uploads.mangadex.org/data/chapter1/01.jpg",
        pageDomain = "mangadex.org",
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
      )
    )
    assertTrue(AdShieldEngine.documentStartAdShieldScript.contains("window"))
    assertTrue(AdShieldEngine.documentStartAdShieldScript.contains("komavault-ad-shield"))
  }

  @Test
  fun `anime manga site filter allows anime manga 18 plus brave search and saved sites while blocking general sites`() {
    val saved = setOf("niche-reader.example")
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://comix.to/home", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://mangadex.org/titles", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://asuracomic.net/series", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://bato.to/browse", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://mangafire.to/home", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://hianime.to/home", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://animepahe.ru/", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://www.webtoons.com/en/", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://anilist.co/home", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://myanimelist.net/topmanga.php", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://nhentai.net/", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://search.brave.com/search?q=berserk&safesearch=off", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://niche-reader.example/ch/1", saved))
    assertTrue(AnimeMangaSiteFilter.isAllowedUrl("https://custom-manhwa-scans.xyz/read", emptySet()))

    assertFalse(AnimeMangaSiteFilter.isAllowedUrl("https://www.amazon.com/dp/123", saved))
    assertFalse(AnimeMangaSiteFilter.isAllowedUrl("https://www.bbc.com/news", saved))
    assertFalse(AnimeMangaSiteFilter.isAllowedUrl("https://www.instagram.com/explore", saved))
    assertFalse(AnimeMangaSiteFilter.isAllowedUrl("https://www.cnn.com/world", saved))
  }

  @Test
  fun `github updater merges remote json with apk release asset`() {
    val updater = GithubUpdaterService(currentVersionCode = 1, currentVersionName = "1.0.0")
    val manifest = RemoteManifestDto(
      latestVersion = "1.1.0",
      latestVersionCode = 2,
      releaseNotes = "Improved Webtoon scrolling",
      downloadUrl = GithubUpdaterService.RELEASES_PAGE_URL,
    )
    val release = GitHubReleaseDto(
      tagName = "v1.1.0",
      htmlUrl = "https://github.com/debnathrahul18182112-lab/KomaVault/releases/tag/v1.1.0",
      assets = listOf(
        GitHubAssetDto(
          name = "KomaVault-v1.1.0.apk",
          browserDownloadUrl = "https://github.com/debnathrahul18182112-lab/KomaVault/releases/download/v1.1.0/KomaVault-v1.1.0.apk",
          size = 6_400_000L,
        )
      ),
    )

    val info = updater.mergeSources(manifest, release)
    assertTrue(info.isUpdateAvailable)
    assertEquals("1.1.0", info.latestVersion)
    assertEquals(2, info.latestVersionCode)
    assertTrue(info.downloadUrl.endsWith("KomaVault-v1.1.0.apk"))
  }

  @Test
  fun `gist backup json serializes and deserializes cleanly`() {
    val sync = GistSyncService()
    val payload = KomaVaultBackupPayload(
      savedSites = listOf(
        SavedSiteEntity(name = "Comix", url = "https://comix.to", category = "Manga", isPinned = true, isDefault = true)
      )
    )
    val json = sync.serializeBackup(payload)
    val parsed = sync.deserializeBackup(json).getOrThrow()
    assertEquals(1, parsed.savedSites.size)
    assertEquals("Comix", parsed.savedSites.first().name)
    assertFalse(parsed.savedSites.first().url.isBlank())
  }

  @Test
  fun `site categories support comma-separated multi-select and preserve legacy single categories`() {
    assertEquals(listOf("Manga"), SiteCategories.parse("Manga"))
    assertEquals(listOf("Anime", "Manga", "Manhwa"), SiteCategories.parse("manhwa, Anime, manga"))
    assertEquals("Anime,Manga,Manhua", SiteCategories.serialize(setOf("Manhua", "Anime", "Manga")))
    assertEquals(SiteCategories.SELECTABLE, SiteCategories.parse("All"))
    assertTrue(SiteCategories.isAllSelected(SiteCategories.SELECTABLE))
    assertEquals("All", SiteCategories.displayLabel("Anime,Manga,Manhwa,Manhua,Other"))
    assertEquals("Anime, Manga", SiteCategories.displayLabel("Anime,Manga"))

    assertTrue(SiteCategories.matchesFilter("Anime,Manga", "All"))
    assertTrue(SiteCategories.matchesFilter("Anime,Manga", "Anime"))
    assertTrue(SiteCategories.matchesFilter("Anime,Manga", "Manga"))
    assertFalse(SiteCategories.matchesFilter("Anime,Manga", "Manhwa"))
  }
}
