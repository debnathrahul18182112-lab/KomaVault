package com.example

import com.example.data.local.SavedSiteEntity
import com.example.data.reader.NaturalOrderComparator
import com.example.data.service.AdShieldEngine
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
  fun `ad shield resolves domains and search queries cleanly`() {
    assertEquals("https://comix.to", AdShieldEngine.resolveUserInputToUrl("comix.to"))
    assertEquals("https://mangadex.org/titles", AdShieldEngine.resolveUserInputToUrl("https://mangadex.org/titles"))
    assertTrue(AdShieldEngine.resolveUserInputToUrl("solo leveling manhwa").startsWith("https://duckduckgo.com/?q="))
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
}
