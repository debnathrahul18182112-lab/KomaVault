package com.example

import com.example.data.local.SavedSiteEntity
import com.example.data.local.SiteCategories
import com.example.data.reader.ComicReaderEngine
import com.example.data.reader.ImageCropUtil
import com.example.data.reader.NaturalOrderComparator
import com.example.data.reader.ReaderImagePipeline
import com.example.data.reader.ReaderSpread
import com.example.data.reader.ReaderZoomSpec
import com.example.data.reader.SpreadLayoutPlanner
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import com.example.data.service.AdShieldEngine
import com.example.data.service.AnimeMangaSiteFilter
import com.example.data.service.EclipseRemoteConfigParser
import com.example.data.service.GistSyncService
import com.example.data.service.GitHubAssetDto
import com.example.data.service.GitHubReleaseDto
import com.example.data.service.GithubUpdaterService
import com.example.data.prefs.AppThemePreset
import com.example.data.service.KomaTlBridge
import com.example.data.service.KomaVaultBackupPayload
import com.example.data.service.RemoteManifestDto
import com.example.data.service.UpdateDownloadState
import com.example.ui.components.parseReleaseNoteBullets
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
      htmlUrl = "https://github.com/eclipse-lab-dev/KomaVault/releases/tag/v1.1.0",
      assets = listOf(
        GitHubAssetDto(
          name = "KomaVault-v1.1.0.apk",
          browserDownloadUrl = "https://github.com/eclipse-lab-dev/KomaVault/releases/download/v1.1.0/KomaVault-v1.1.0.apk",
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

  @Test
  fun `auto crop trims uniform white and black margins with 2px safety margin and 35 percent cap`() {
    val w = 100
    val h = 100
    val white = 0xFFFFFFFF.toInt()
    val black = 0xFF0A0A0A.toInt()
    val midGray = 0xFF666666.toInt()

    // Case 1: 15px near-white border on all 4 sides -> cropped with 2px safety margin (13..87)
    val whiteBorderPixels = IntArray(w * h) { idx ->
      val x = idx % w
      val y = idx / w
      if (x in 15 until 85 && y in 15 until 85) midGray else white
    }
    val whiteCrop = ImageCropUtil.computeCropBounds(w, h, whiteBorderPixels)
    assertEquals(13, whiteCrop.left)
    assertEquals(13, whiteCrop.top)
    assertEquals(87, whiteCrop.right)
    assertEquals(87, whiteCrop.bottom)

    // Case 2: 12px near-black border on left/right with visible interior artwork
    val blackBorderPixels = IntArray(w * h) { idx ->
      val x = idx % w
      val y = idx / w
      if (x in 12 until 88 && y in 10 until 90) midGray else black
    }
    val blackCrop = ImageCropUtil.computeCropBounds(w, h, blackBorderPixels)
    assertEquals(10, blackCrop.left)
    assertEquals(8, blackCrop.top)
    assertEquals(90, blackCrop.right)
    assertEquals(92, blackCrop.bottom)

    // Case 3: Huge 45px white border on left -> capped at 35% (35px) minus 2px safety margin = 33
    val hugeLeftPixels = IntArray(w * h) { idx ->
      val x = idx % w
      if (x >= 45) midGray else white
    }
    val cappedCrop = ImageCropUtil.computeCropBounds(w, h, hugeLeftPixels)
    assertTrue(cappedCrop.left <= 35)
    assertEquals(33, cappedCrop.left)
    assertEquals(100, cappedCrop.right)

    // Case 4: Full-bleed dark/black page must never be over-cropped
    val allBlackPixels = IntArray(w * h) { black }
    val darkCrop = ImageCropUtil.computeCropBounds(w, h, allBlackPixels)
    assertEquals(0, darkCrop.left)
    assertEquals(0, darkCrop.top)
    assertEquals(w, darkCrop.right)
    assertEquals(h, darkCrop.bottom)
  }

  @Test
  fun `spread layout planner handles cover offset, wide double spreads, and page index lookup`() {
    assertTrue(SpreadLayoutPlanner.isWideSpread(1.42f))
    assertFalse(SpreadLayoutPlanner.isWideSpread(0.71f))
    assertFalse(SpreadLayoutPlanner.isWideSpread(1.15f))

    // 7 pages with cover offset ON and page 3 (0-based) as a wide double-page spread:
    // [Single(0), Pair(1,2), Single(3, wide=true), Pair(4,5), Single(6)]
    val spreads = SpreadLayoutPlanner.buildSpreads(
      pageCount = 7,
      dualPageEnabled = true,
      widePageIndices = setOf(3),
      offsetCoverPage = true,
    )
    assertEquals(
      listOf(
        ReaderSpread.Single(0, isWideSpread = false),
        ReaderSpread.Pair(1, 2),
        ReaderSpread.Single(3, isWideSpread = true),
        ReaderSpread.Pair(4, 5),
        ReaderSpread.Single(6, isWideSpread = false),
      ),
      spreads,
    )

    assertEquals(0, SpreadLayoutPlanner.spreadIndexForPage(spreads, 0))
    assertEquals(1, SpreadLayoutPlanner.spreadIndexForPage(spreads, 1))
    assertEquals(1, SpreadLayoutPlanner.spreadIndexForPage(spreads, 2))
    assertEquals(2, SpreadLayoutPlanner.spreadIndexForPage(spreads, 3))
    assertEquals(3, SpreadLayoutPlanner.spreadIndexForPage(spreads, 5))
    assertEquals(4, SpreadLayoutPlanner.spreadIndexForPage(spreads, 6))

    // Cover offset OFF with wide page at index 1 keeps page 0 solo so wide page 1 is not paired
    val noOffset = SpreadLayoutPlanner.buildSpreads(
      pageCount = 4,
      dualPageEnabled = true,
      widePageIndices = setOf(1),
      offsetCoverPage = false,
    )
    assertEquals(
      listOf(
        ReaderSpread.Single(0, isWideSpread = false),
        ReaderSpread.Single(1, isWideSpread = true),
        ReaderSpread.Pair(2, 3),
      ),
      noOffset,
    )
  }

  @Test
  fun `pdf render sizing applies 3x dpi scale cleanly capped at 2400px width and bounds lru cache`() {
    // Standard 612x792pt PDF page -> crisp 3.0x DPI = 1836x2376
    val letter = ReaderImagePipeline.computePdfRenderSize(612, 792)
    assertEquals(1836, letter.width)
    assertEquals(2376, letter.height)
    assertEquals(3.0f, letter.appliedScale, 0.01f)

    // Wide 1200x1600pt PDF page -> capped cleanly at 2400px max width while preserving aspect ratio
    val wide = ReaderImagePipeline.computePdfRenderSize(1200, 1600)
    assertEquals(2400, wide.width)
    assertEquals(3200, wide.height)
    assertEquals(2.0f, wide.appliedScale, 0.01f)

    // Bounded LRU cache safely stays within 16MB..48MB across low and high RAM heaps
    val lowRam = ReaderImagePipeline.computeSafeLruCacheBytes(64L * 1024 * 1024)
    val highRam = ReaderImagePipeline.computeSafeLruCacheBytes(1024L * 1024 * 1024)
    assertEquals(16 * 1024 * 1024, lowRam)
    assertEquals(48 * 1024 * 1024, highRam)
  }

  @Test
  fun `reader zoom spec cycles double tap and steps hud buttons cleanly`() {
    assertEquals(2.0f, ReaderZoomSpec.nextDoubleTapScale(1.0f), 0.001f)
    assertEquals(3.2f, ReaderZoomSpec.nextDoubleTapScale(2.0f), 0.001f)
    assertEquals(1.0f, ReaderZoomSpec.nextDoubleTapScale(3.2f), 0.001f)

    assertEquals(1.5f, ReaderZoomSpec.stepZoomIn(1.0f), 0.001f)
    assertEquals(4.0f, ReaderZoomSpec.stepZoomIn(3.8f), 0.001f)
    assertEquals(1.0f, ReaderZoomSpec.stepZoomOut(1.2f), 0.001f)
    assertEquals(2.5f, ReaderZoomSpec.stepZoomOut(3.0f), 0.001f)

    assertEquals("100%", ReaderZoomSpec.formatZoomPercent(1.0f))
    assertEquals("320%", ReaderZoomSpec.formatZoomPercent(3.2f))
    assertEquals("400%", ReaderZoomSpec.formatZoomPercent(5.0f))
  }

  @Test
  fun `in-app apk updater resolves direct apk url validates github hosts and formats progress`() {
    assertEquals("eclipse-lab-dev/KomaVault", GithubUpdaterService.REPO_SLUG)
    assertEquals(
      "https://raw.githubusercontent.com/eclipse-lab-dev/KomaVault/main/remote.json",
      GithubUpdaterService.REMOTE_JSON_URL,
    )
    assertEquals(
      "https://api.github.com/repos/eclipse-lab-dev/KomaVault/releases/latest",
      GithubUpdaterService.RELEASES_API_URL,
    )
    assertEquals(
      "https://github.com/eclipse-lab-dev/KomaVault/releases/latest",
      GithubUpdaterService.RELEASES_PAGE_URL,
    )
    assertEquals(
      "https://github.com/eclipse-lab-dev/KomaVault/releases/latest/download/Yomi-latest.apk",
      GithubUpdaterService.DIRECT_LATEST_APK_URL,
    )

    // HTML release page URL falls back cleanly to direct Yomi-latest.apk link
    assertEquals(
      GithubUpdaterService.DIRECT_LATEST_APK_URL,
      GithubUpdaterService.resolveDirectApkDownloadUrl(GithubUpdaterService.RELEASES_PAGE_URL),
    )
    assertTrue(
      GithubUpdaterService.isTrustedGithubDownloadUrl(
        "https://objects.githubusercontent.com/github-production-release-asset/Yomi-v2.2.1.apk"
      )
    )
    assertFalse(
      GithubUpdaterService.isTrustedGithubDownloadUrl("https://evil.example.com/fake.apk")
    )

    // Formatted megabytes & percentage math match screenshot style ("13.3 MB / 28.9 MB", "46%")
    assertEquals("13.3 MB", GithubUpdaterService.formatMegabytes(13_946_060L))
    val state = UpdateDownloadState.Downloading(
      bytesDownloaded = 13_946_060L,
      totalBytes = 30_303_846L,
    )
    assertEquals(46, state.percent)
  }

  @Test
  fun `shared gist merge preserves komatl keys non-destructively alongside komavault payload`() {
    val sync = GistSyncService()
    val existingGistJson = """
      {
        "schemaVersion": 1,
        "savedSites": [],
        "komatl_settings": { "model": "gemini-2.5-flash", "sfx": true },
        "komatl_glossary": [ { "src": "魔王", "dst": "Demon Lord" } ],
        "komatl_last_sync": 1730000000000
      }
    """.trimIndent()

    val payload = KomaVaultBackupPayload(
      savedSites = listOf(
        SavedSiteEntity(name = "MangaDex", url = "https://mangadex.org", category = "Manga", isPinned = true)
      )
    )

    val mergedJson = sync.mergePreservingKomaTlKeys(existingGistJson, payload)
    val mergedObj = JsonParser.parseString(mergedJson).asJsonObject

    assertTrue(mergedObj.has("komatl_settings"))
    assertTrue(mergedObj.has("komatl_glossary"))
    assertTrue(mergedObj.has("komatl_last_sync"))
    assertEquals(
      "gemini-2.5-flash",
      mergedObj.getAsJsonObject("komatl_settings").get("model").asString,
    )
    assertEquals(
      "Demon Lord",
      mergedObj.getAsJsonArray("komatl_glossary").get(0).asJsonObject.get("dst").asString,
    )

    val parsed = sync.deserializeBackup(mergedJson).getOrThrow()
    assertEquals(1, parsed.savedSites.size)
    assertEquals("MangaDex", parsed.savedSites.first().name)
  }

  @Test
  fun `komatl bridge produces deterministic deduplicated filenames for translated chapters`() {
    val first = KomaTlBridge.buildDeterministicTranslatedFilename("Berserk Ch. 001 [EN]")
    val repeat = KomaTlBridge.buildDeterministicTranslatedFilename("berserk ch. 001 [en]")
    val different = KomaTlBridge.buildDeterministicTranslatedFilename("Berserk Ch. 002 [EN]")

    assertTrue(first.startsWith("komatl_"))
    assertTrue(first.endsWith(".cbz"))
    assertEquals(first, repeat)
    assertNotEquals(first, different)
  }

  @Test
  fun `app theme presets expose exactly three curated dark themes defaulting to crimson ink`() {
    assertEquals(
      listOf(
        AppThemePreset.CRIMSON_INK,
        AppThemePreset.OBSIDIAN_BLUE,
        AppThemePreset.AMOLED_GHOST,
      ),
      AppThemePreset.entries,
    )
    assertEquals(AppThemePreset.CRIMSON_INK, AppThemePreset.fromKey(null))
    assertEquals(AppThemePreset.CRIMSON_INK, AppThemePreset.fromKey("unknown"))
    assertEquals(AppThemePreset.OBSIDIAN_BLUE, AppThemePreset.fromKey("obsidian_blue"))
    assertEquals(AppThemePreset.AMOLED_GHOST, AppThemePreset.fromKey("AMOLED_GHOST"))
  }

  @Test
  fun `release notes bullet parser strips leading bullet markers and blank lines cleanly`() {
    val raw = """
      - 3 curated dark themes
      • Redesigned opaque Update Ready dialog

      * Smooth progress bar animation
    """.trimIndent()
    assertEquals(
      listOf(
        "3 curated dark themes",
        "Redesigned opaque Update Ready dialog",
        "Smooth progress bar animation",
      ),
      parseReleaseNoteBullets(raw),
    )
  }

  @Test
  fun `page name comparator sorts mixed folders, case, zero-padded and unpadded pages strictly numerically`() {
    val shuffled = listOf(
      "ch1/100.jpg",
      "ch1\\10.JPG",
      "dir_z/2.png",
      "dir_a/1.jpg",
      "dir_b/1-2.jpg",
      "00003.webp",
      "00020.jpg",
    )
    assertEquals(
      listOf(
        "dir_a/1.jpg",
        "dir_b/1-2.jpg",
        "dir_z/2.png",
        "00003.webp",
        "ch1\\10.JPG",
        "00020.jpg",
        "ch1/100.jpg",
      ),
      shuffled.sortedWith(NaturalOrderComparator.PageNameComparator),
    )
  }

  @Test
  fun `zip entry indexer counts exact pages in natural order while ignoring macosx and hidden files`() {
    val tmpZip = File.createTempFile("komavault_test_", ".cbz")
    try {
      ZipOutputStream(FileOutputStream(tmpZip)).use { zos ->
        listOf(
          "__MACOSX/vol1/._001.jpg",
          "vol1/.DS_Store",
          "vol1/._002.jpg",
          "vol1/notes.txt",
          "vol1/10.jpg",
          "vol1/2.jpg",
          "vol1/1.jpg",
          "vol1/100.jpg",
          "vol1/00003.png",
        ).forEach { name ->
          zos.putNextEntry(ZipEntry(name))
          zos.write(byteArrayOf(1, 2, 3))
          zos.closeEntry()
        }
      }

      ZipFile(tmpZip).use { zf ->
        val indexed = ComicReaderEngine.indexZipImageEntries(zf)
        assertEquals(
          listOf(
            "vol1/1.jpg",
            "vol1/2.jpg",
            "vol1/00003.png",
            "vol1/10.jpg",
            "vol1/100.jpg",
          ),
          indexed,
        )
      }
      assertFalse(ComicReaderEngine.isValidArchiveImageEntry("__MACOSX/001.jpg"))
      assertFalse(ComicReaderEngine.isValidArchiveImageEntry("vol1/.hidden.jpg"))
      assertTrue(ComicReaderEngine.isValidArchiveImageEntry("vol1/00001.jpg"))
    } finally {
      tmpZip.delete()
    }
  }

  @Test
  fun `eclipse remote config parser handles yomi payload and blocks unsafe url schemes`() {
    val rawJson = """
      {
        "apps": {
          "yomi": {
            "maintenanceMode": false,
            "maintenanceMessage": "Back soon",
            "banner": {
              "enabled": true,
              "title": "New Feature",
              "message": "Try Labs in Settings",
              "severity": "warning",
              "actionUrl": "https://example.com/notes"
            },
            "featureFlags": {
              "experimental_reader": true,
              "beta_sync": false
            },
            "remoteVars": {
              "welcome_copy": "Hello Yomi"
            },
            "dynamicModules": [
              {
                "id": "changelog",
                "title": "Changelog",
                "description": "Latest updates",
                "enabled": true,
                "mode": "url",
                "content": "https://example.com/changelog"
              },
              {
                "id": "mini_tool",
                "title": "Mini Tool",
                "description": "Inline widget",
                "enabled": true,
                "mode": "inline_html",
                "content": "<h1>Hello</h1>"
              }
            ]
          }
        }
      }
    """.trimIndent()

    val parsed = EclipseRemoteConfigParser.parseAppConfig(rawJson, "yomi")
    assertTrue(parsed != null)
    assertFalse(parsed!!.maintenanceMode)
    assertEquals("Back soon", parsed.maintenanceMessage)
    assertTrue(parsed.banner.enabled)
    assertEquals("warning", parsed.banner.severity)
    assertEquals(true, parsed.featureFlags["experimental_reader"])
    assertEquals(false, parsed.featureFlags["beta_sync"])
    assertEquals("Hello Yomi", parsed.remoteVars["welcome_copy"])
    assertEquals(2, parsed.dynamicModules.size)
    assertEquals("url", parsed.dynamicModules[0].mode)
    assertEquals("inline_html", parsed.dynamicModules[1].mode)

    assertEquals(null, EclipseRemoteConfigParser.parseAppConfig("{invalid json", "yomi"))
    assertTrue(EclipseRemoteConfigParser.isSafeWebUrl("https://example.com/page"))
    assertFalse(EclipseRemoteConfigParser.isSafeWebUrl("javascript:alert(1)"))
    assertFalse(EclipseRemoteConfigParser.isSafeWebUrl("file:///etc/passwd"))
    assertFalse(EclipseRemoteConfigParser.isSafeWebUrl("intent://scan/#Intent;end"))
  }

  @Test
  fun `ad shield merges eclipse remote domains and respects enable_adblock_strict toggle`() {
    val parsed = AdShieldEngine.parseRemoteBlockedDomains(
      "  BadAds.COM, , popup.net , .tracker.io , https://www.evilpop.org/redirect ",
    )
    assertEquals(setOf("badads.com", "popup.net", "tracker.io", "evilpop.org"), parsed)

    // Exact and subdomain suffix matching against remote domains
    assertTrue(
      AdShieldEngine.shouldBlockRequest(
        requestUrl = "https://cdn.badads.com/banner.js",
        pageDomain = "comix.to",
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
        remoteBlockedDomains = parsed,
        strictBlockingEnabled = true,
      )
    )
    assertTrue(
      AdShieldEngine.shouldBlockNavigation(
        targetUrl = "https://jump.popup.net/offer",
        currentPageDomain = "comix.to",
        shieldActive = true,
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
        remoteBlockedDomains = parsed,
        strictBlockingEnabled = false,
      )
    )
    // Built-in defaults stay intact even when remote domains are merged
    assertTrue(
      AdShieldEngine.shouldBlockRequest(
        requestUrl = "https://scripts.popads.net/loader.js",
        pageDomain = "comix.to",
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
        remoteBlockedDomains = parsed,
        strictBlockingEnabled = false,
      )
    )
    // Extra strict URL token heuristic is blocked when strict=true and bypassed when strict=false
    val heuristicUrl = "https://neutral-cdn.example/scripts/popunder.js"
    assertTrue(
      AdShieldEngine.shouldBlockRequest(
        requestUrl = heuristicUrl,
        pageDomain = "comix.to",
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
        remoteBlockedDomains = parsed,
        strictBlockingEnabled = true,
      )
    )
    assertFalse(
      AdShieldEngine.shouldBlockRequest(
        requestUrl = heuristicUrl,
        pageDomain = "comix.to",
        customBlockedDomains = emptySet(),
        whitelistedDomains = emptySet(),
        remoteBlockedDomains = parsed,
        strictBlockingEnabled = false,
      )
    )
  }
}
