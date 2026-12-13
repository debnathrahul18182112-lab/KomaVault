package com.example.ui.web

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SavedSiteEntity
import com.example.data.local.SiteCategories
import com.example.data.local.WebHistoryEntity
import com.example.data.service.AdShieldEngine
import com.example.data.service.EclipseRemoteManager
import com.example.ui.components.CategoryBadge
import com.example.ui.components.RemoteBannerCard
import com.example.ui.theme.Amber400
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo600
import com.example.ui.theme.Red400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface800
import com.example.ui.theme.Surface900
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc200
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc700
import com.example.ui.theme.Zinc800

private val webCategories = SiteCategories.FILTER_TABS
private val editableCategories = SiteCategories.SELECTABLE

private data class AvailableReaderSpec(
  val name: String,
  val url: String,
  val domain: String,
  val category: String,
)

private val builtInAvailableReaders: List<AvailableReaderSpec> = listOf(
  // Manga / Manhwa / Manhua
  AvailableReaderSpec("Comix", "https://comix.to", "comix.to", "Manga,Manhwa,Manhua"),
  AvailableReaderSpec("MangaDex", "https://mangadex.org", "mangadex.org", "Manga,Manhwa,Manhua"),
  AvailableReaderSpec("Bato.to", "https://bato.to", "bato.to", "Manga,Manhwa,Manhua"),
  AvailableReaderSpec("MangaFire", "https://mangafire.to", "mangafire.to", "Manga,Manhwa,Manhua"),
  AvailableReaderSpec("Asura Scans", "https://asuracomic.net", "asuracomic.net", "Manhwa,Manhua"),
  AvailableReaderSpec("Flame Comics", "https://flamecomics.xyz", "flamecomics.xyz", "Manhwa,Manga"),
  AvailableReaderSpec("Webtoons", "https://www.webtoons.com", "webtoons.com", "Manhwa,Other"),
  AvailableReaderSpec("MangaKakalot", "https://mangakakalot.com", "mangakakalot.com", "Manga,Manhwa,Manhua"),
  AvailableReaderSpec("MangaNato", "https://manganato.com", "manganato.com", "Manga,Manhwa,Manhua"),
  AvailableReaderSpec("MKissa", "https://mkissa.to", "mkissa.to", "Manga,Manhwa,Manhua"),
  AvailableReaderSpec("ComicK", "https://comick.io", "comick.io", "Manga,Manhwa,Manhua"),
  // Anime
  AvailableReaderSpec("HiAnime", "https://hianime.to", "hianime.to", "Anime"),
  AvailableReaderSpec("AnimePahe", "https://animepahe.ru", "animepahe.ru", "Anime"),
  AvailableReaderSpec("AnimeKai", "https://animekai.to", "animekai.to", "Anime"),
  AvailableReaderSpec("AllAnime", "https://allanime.to", "allanime.to", "Anime,Manga"),
  AvailableReaderSpec("9AnimeTV", "https://9animetv.to", "9animetv.to", "Anime"),
  AvailableReaderSpec("Miruro", "https://miruro.tv", "miruro.tv", "Anime"),
  AvailableReaderSpec("AniList", "https://anilist.co", "anilist.co", "Anime,Manga,Other"),
  AvailableReaderSpec("MyAnimeList", "https://myanimelist.net", "myanimelist.net", "Anime,Manga,Other"),
)

@Composable
fun WebHubScreen(
  savedSites: List<SavedSiteEntity>,
  bookmarkedChapters: List<WebHistoryEntity>,
  latestWebVisit: WebHistoryEntity?,
  adShieldEnabled: Boolean,
  onOpenUrl: (String) -> Unit,
  onSaveSite: (id: Long, name: String, url: String, category: String, pinned: Boolean) -> Unit,
  onTogglePinSite: (SavedSiteEntity) -> Unit,
  onDeleteSite: (SavedSiteEntity) -> Unit,
  onJumpToLocalFolders: () -> Unit,
  onOpenSavedTab: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedSegment by rememberSaveable { mutableStateOf(0) } // 0 = Sources, 1 = Saved
  var selectedCategory by rememberSaveable { mutableStateOf(SiteCategories.ALL) }
  var urlInput by rememberSaveable { mutableStateOf("") }
  var availableExpanded by rememberSaveable { mutableStateOf(true) }
  var readersExpanded by rememberSaveable { mutableStateOf(true) }
  var quickActionsExpanded by rememberSaveable { mutableStateOf(true) }
  var editingSite by remember { mutableStateOf<SavedSiteEntity?>(null) }
  var showAddSiteDialog by remember { mutableStateOf(false) }

  val remoteConfig by EclipseRemoteManager.config.collectAsStateWithLifecycle()
  val remoteBanner = remoteConfig.banner
  var bannerDismissed by rememberSaveable(
    remoteBanner.title,
    remoteBanner.message,
    remoteBanner.severity,
    remoteBanner.actionUrl,
  ) { mutableStateOf(false) }

  val installedDomains = remember(savedSites) {
    savedSites.map { AdShieldEngine.extractDomain(it.url) }.filter { it.isNotBlank() }.toHashSet()
  }
  val filteredAvailableReaders = remember(selectedCategory) {
    builtInAvailableReaders.filter { SiteCategories.matchesFilter(it.category, selectedCategory) }
  }
  val filteredSites = remember(savedSites, selectedCategory) {
    savedSites.filter { SiteCategories.matchesFilter(it.category, selectedCategory) }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (remoteBanner.enabled && !bannerDismissed) {
        item(key = "eclipse_remote_banner") {
          RemoteBannerCard(
            banner = remoteBanner,
            onDismiss = { bannerDismissed = true },
          )
        }
      }

      // Top Segmented Controls: Sources | Saved + quick jump to Folders
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(modifier = Modifier.padding(4.dp)) {
              SegmentPill(
                label = stringResource(R.string.web_segment_sources),
                selected = selectedSegment == 0,
                onClick = { selectedSegment = 0 },
                modifier = Modifier.testTag("web_segment_sources"),
              )
              SegmentPill(
                label = stringResource(R.string.web_segment_saved),
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                modifier = Modifier.testTag("web_segment_saved"),
              )
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onJumpToLocalFolders)
              .minimumInteractiveComponentSize()
              .testTag("web_jump_folders_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = stringResource(R.string.web_jump_folders),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(R.string.web_jump_folders),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      // Universal Website Input & Search Bar + Blue500 "+" button
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            placeholder = {
              Text(
                text = stringResource(R.string.web_input_placeholder),
                color = Zinc500,
                style = MaterialTheme.typography.bodyMedium,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Filled.Language,
                contentDescription = null,
                tint = Sky400,
                modifier = Modifier.size(20.dp),
              )
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
              unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
              focusedTextColor = MaterialTheme.colorScheme.onSurface,
              unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              cursorColor = MaterialTheme.colorScheme.primary,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(
              onGo = {
                if (urlInput.isNotBlank()) {
                  onOpenUrl(urlInput)
                }
              }
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("web_universal_url_input"),
          )

          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .size(54.dp)
              .clip(RoundedCornerShape(16.dp))
              .clickable {
                editingSite = null
                showAddSiteDialog = true
              }
              .testTag("web_add_site_plus_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.web_add_site_cd),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(26.dp),
              )
            }
          }
        }
      }

      // Shield Status Strip + Category Filter Chips
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = if (adShieldEnabled) Emerald500.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, if (adShieldEnabled) Emerald500.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = if (adShieldEnabled) Emerald400 else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = if (adShieldEnabled) "Shield ON" else "Shield OFF",
                style = MaterialTheme.typography.labelSmall,
                color = if (adShieldEnabled) Emerald400 else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          webCategories.forEach { category ->
            val selected = selectedCategory == category
            Surface(
              color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(50),
              border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { selectedCategory = category }
                .testTag("web_filter_$category"),
            ) {
              Text(
                text = category,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
              )
            }
          }
        }
      }

      if (selectedSegment == 0) {
        // Expandable Card: Available Readers (Curated Pre-Loaded Catalog)
        item {
          ExpandableHubCard(
            title = stringResource(R.string.web_available_readers),
            countLabel = "${filteredAvailableReaders.size}",
            expanded = availableExpanded,
            onToggle = { availableExpanded = !availableExpanded },
          ) {
            if (filteredAvailableReaders.isEmpty()) {
              Text(
                text = "No catalog readers in \"$selectedCategory\".",
                style = MaterialTheme.typography.bodySmall,
                color = Zinc400,
                modifier = Modifier.padding(16.dp),
              )
            } else {
              Column {
                filteredAvailableReaders.forEachIndexed { index, spec ->
                  if (index > 0) HorizontalDivider(color = Zinc800)
                  val isAdded = spec.domain in installedDomains
                  AvailableReaderRow(
                    spec = spec,
                    isAdded = isAdded,
                    onOpen = { onOpenUrl(spec.url) },
                    onAdd = {
                      if (!isAdded) {
                        onSaveSite(0L, spec.name, spec.url, spec.category, false)
                      }
                    },
                  )
                }
              }
            }
          }
        }

        // Expandable Card: Installed Readers
        item {
          ExpandableHubCard(
            title = stringResource(R.string.web_installed_readers),
            countLabel = "${filteredSites.size}",
            expanded = readersExpanded,
            onToggle = { readersExpanded = !readersExpanded },
          ) {
            if (filteredSites.isEmpty()) {
              Text(
                text = "No readers in \"$selectedCategory\". Tap + to save any website.",
                style = MaterialTheme.typography.bodySmall,
                color = Zinc400,
                modifier = Modifier.padding(16.dp),
              )
            } else {
              Column {
                filteredSites.forEachIndexed { index, site ->
                  if (index > 0) HorizontalDivider(color = Zinc800)
                  InstalledReaderRow(
                    site = site,
                    onClick = { onOpenUrl(site.url) },
                    onTogglePin = { onTogglePinSite(site) },
                    onEdit = {
                      editingSite = site
                      showAddSiteDialog = true
                    },
                    onDelete = { onDeleteSite(site) },
                  )
                }
              }
            }
          }
        }

        // Expandable Card: Quick Actions & Capture
        item {
          ExpandableHubCard(
            title = stringResource(R.string.web_quick_actions),
            countLabel = "3",
            expanded = quickActionsExpanded,
            onToggle = { quickActionsExpanded = !quickActionsExpanded },
          ) {
            Column {
              QuickActionRow(
                icon = Icons.Filled.Add,
                iconTint = Blue500,
                title = stringResource(R.string.web_action_add_source),
                subtitle = "Save any manga, manhwa, or web novel domain",
                onClick = {
                  editingSite = null
                  showAddSiteDialog = true
                },
                testTagName = "quick_action_add_source",
              )
              HorizontalDivider(color = Zinc800)
              QuickActionRow(
                icon = Icons.Filled.History,
                iconTint = Sky400,
                title = stringResource(R.string.web_action_resume_last),
                subtitle = latestWebVisit?.title ?: "No recent web chapter yet — tap to open Comix",
                onClick = { onOpenUrl(latestWebVisit?.url ?: "https://comix.to") },
                testTagName = "quick_action_resume_last",
              )
              HorizontalDivider(color = Zinc800)
              QuickActionRow(
                icon = Icons.Filled.Bookmark,
                iconTint = Amber400,
                title = stringResource(R.string.web_action_open_bookmarks),
                subtitle = "${bookmarkedChapters.size} bookmarked chapter(s)",
                onClick = onOpenSavedTab,
                testTagName = "quick_action_open_bookmarks",
              )
            }
          }
        }
      } else {
        // Inline Saved Bookmarks view inside Web Hub when "Saved" segment selected
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            if (bookmarkedChapters.isEmpty()) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Bookmark,
                  contentDescription = null,
                  tint = Amber400,
                  modifier = Modifier.size(32.dp),
                )
                Text(
                  text = stringResource(R.string.saved_empty_title),
                  style = MaterialTheme.typography.titleMedium,
                  color = Zinc100,
                )
                Text(
                  text = stringResource(R.string.saved_empty_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = Zinc400,
                )
              }
            } else {
              Column {
                bookmarkedChapters.forEachIndexed { idx, item ->
                  if (idx > 0) HorizontalDivider(color = Zinc800)
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable { onOpenUrl(item.url) }
                      .minimumInteractiveComponentSize()
                      .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Bookmark,
                      contentDescription = null,
                      tint = Amber400,
                      modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = item.domain,
                        style = MaterialTheme.typography.labelSmall,
                        color = Sky400,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddSiteDialog) {
    AddEditSiteDialog(
      initialSite = editingSite,
      prefillUrl = if (editingSite == null) urlInput else editingSite?.url.orEmpty(),
      onDismiss = { showAddSiteDialog = false },
      onConfirm = { name, url, category ->
        onSaveSite(
          editingSite?.id ?: 0L,
          name,
          url,
          category,
          editingSite?.isPinned ?: false,
        )
        showAddSiteDialog = false
      },
    )
  }
}

@Composable
private fun SegmentPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    color = if (selected) colorScheme.primary else colorScheme.surface,
    shape = RoundedCornerShape(10.dp),
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun ExpandableHubCard(
  title: String,
  countLabel: String,
  expanded: Boolean,
  onToggle: () -> Unit,
  content: @Composable () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggle)
          .minimumInteractiveComponentSize()
          .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onSurface,
          )
          Surface(
            color = colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = countLabel,
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = null,
          tint = colorScheme.onSurfaceVariant,
        )
      }
      AnimatedVisibility(visible = expanded) {
        Column {
          HorizontalDivider(color = colorScheme.outlineVariant)
          content()
        }
      }
    }
  }
}

@Composable
private fun AvailableReaderRow(
  spec: AvailableReaderSpec,
  isAdded: Boolean,
  onOpen: () -> Unit,
  onAdd: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .minimumInteractiveComponentSize()
      .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
      .testTag("available_reader_${spec.domain}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(CircleShape)
        .background(Surface700),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = spec.name.take(1).uppercase(),
        style = MaterialTheme.typography.titleMedium,
        color = Sky400,
        fontWeight = FontWeight.Bold,
      )
    }

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = spec.name,
        style = MaterialTheme.typography.titleSmall,
        color = Zinc100,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = spec.domain,
        style = MaterialTheme.typography.bodySmall,
        color = Zinc400,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      CategoryBadge(category = spec.category)
    }

    Surface(
      color = if (isAdded) Emerald500.copy(alpha = 0.16f) else Blue500.copy(alpha = 0.16f),
      shape = RoundedCornerShape(10.dp),
      border = BorderStroke(
        1.dp,
        if (isAdded) Emerald500.copy(alpha = 0.45f) else Blue500.copy(alpha = 0.45f),
      ),
      modifier = Modifier
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = if (isAdded) onOpen else onAdd)
        .minimumInteractiveComponentSize()
        .testTag(if (isAdded) "available_reader_added_${spec.domain}" else "available_reader_add_${spec.domain}"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = if (isAdded) Icons.Filled.Check else Icons.Filled.Add,
          contentDescription = if (isAdded) {
            stringResource(R.string.web_action_added)
          } else {
            stringResource(R.string.web_action_add_short)
          },
          tint = if (isAdded) Emerald400 else Sky400,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = if (isAdded) {
            stringResource(R.string.web_action_added)
          } else {
            stringResource(R.string.web_action_add_short)
          },
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = if (isAdded) Emerald400 else Zinc100,
        )
      }
    }
  }
}

@Composable
private fun InstalledReaderRow(
  site: SavedSiteEntity,
  onClick: () -> Unit,
  onTogglePin: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val domain = remember(site.url) { AdShieldEngine.extractDomain(site.url).ifBlank { site.url } }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
      .testTag("installed_reader_${site.name}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = site.name.take(1).uppercase(),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
      )
    }

    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = site.name,
          style = MaterialTheme.typography.titleSmall,
          color = Zinc100,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (site.isPinned) {
          Icon(
            imageVector = Icons.Filled.PushPin,
            contentDescription = "Pinned",
            tint = Amber400,
            modifier = Modifier.size(13.dp),
          )
        }
      }
      val categoryLabel = remember(site.category) { SiteCategories.displayLabel(site.category) }
      Text(
        text = "$domain · $categoryLabel",
        style = MaterialTheme.typography.bodySmall,
        color = Zinc400,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    CategoryBadge(category = site.category)

    Box {
      IconButton(onClick = { menuExpanded = true }) {
        Icon(
          imageVector = Icons.Filled.MoreVert,
          contentDescription = stringResource(R.string.cd_more_options),
          tint = Zinc400,
        )
      }
      DropdownMenu(
        expanded = menuExpanded,
        onDismissRequest = { menuExpanded = false },
        containerColor = Surface900,
      ) {
        DropdownMenuItem(
          text = { Text(if (site.isPinned) "Unpin" else "Pin to top", color = Zinc100) },
          leadingIcon = { Icon(Icons.Filled.PushPin, null, tint = Amber400) },
          onClick = {
            menuExpanded = false
            onTogglePin()
          },
        )
        DropdownMenuItem(
          text = { Text("Edit", color = Zinc100) },
          leadingIcon = { Icon(Icons.Filled.Edit, null, tint = Sky400) },
          onClick = {
            menuExpanded = false
            onEdit()
          },
        )
        DropdownMenuItem(
          text = { Text("Delete", color = Red400) },
          leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Red400) },
          onClick = {
            menuExpanded = false
            onDelete()
          },
        )
      }
    }
  }
}

@Composable
private fun QuickActionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  iconTint: androidx.compose.ui.graphics.Color,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  testTagName: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .testTag(testTagName),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(38.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(iconTint.copy(alpha = 0.16f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = iconTint,
        modifier = Modifier.size(20.dp),
      )
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = Zinc100,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = Zinc400,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditSiteDialog(
  initialSite: SavedSiteEntity?,
  prefillUrl: String,
  onDismiss: () -> Unit,
  onConfirm: (name: String, url: String, category: String) -> Unit,
) {
  var name by remember { mutableStateOf(initialSite?.name.orEmpty()) }
  var url by remember { mutableStateOf(prefillUrl) }
  var selectedCategories by remember {
    mutableStateOf(
      if (initialSite == null) setOf("Manga")
      else SiteCategories.parse(initialSite.category).toSet()
    )
  }
  val allSelected = SiteCategories.isAllSelected(selectedCategories)

  val colorScheme = MaterialTheme.colorScheme
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colorScheme.surface,
    title = {
      Text(
        text = if (initialSite == null) {
          stringResource(R.string.web_dialog_add_title)
        } else {
          stringResource(R.string.web_dialog_edit_title)
        },
        color = colorScheme.onSurface,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(stringResource(R.string.web_field_name)) },
          placeholder = { Text("e.g. MangaDex") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colorScheme.primary,
            unfocusedBorderColor = colorScheme.outlineVariant,
            focusedTextColor = colorScheme.onSurface,
            unfocusedTextColor = colorScheme.onSurface,
          ),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text(stringResource(R.string.web_field_url)) },
          placeholder = { Text("https://example.com") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colorScheme.primary,
            unfocusedBorderColor = colorScheme.outlineVariant,
            focusedTextColor = colorScheme.onSurface,
            unfocusedTextColor = colorScheme.onSurface,
          ),
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          text = stringResource(R.string.web_field_category),
          style = MaterialTheme.typography.labelLarge,
          color = colorScheme.onSurfaceVariant,
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CategorySelectChip(
            label = SiteCategories.ALL,
            selected = allSelected,
            onClick = {
              selectedCategories = if (allSelected) emptySet() else editableCategories.toSet()
            },
            modifier = Modifier.testTag("dialog_category_chip_All"),
          )
          editableCategories.forEach { cat ->
            val selected = cat in selectedCategories
            CategorySelectChip(
              label = cat,
              selected = selected,
              onClick = {
                selectedCategories = if (selected) {
                  selectedCategories - cat
                } else {
                  selectedCategories + cat
                }
              },
              modifier = Modifier.testTag("dialog_category_chip_$cat"),
            )
          }
        }
        if (selectedCategories.isEmpty()) {
          Text(
            text = "Select at least one category",
            style = MaterialTheme.typography.labelSmall,
            color = Amber400,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (url.isNotBlank() && selectedCategories.isNotEmpty()) {
            onConfirm(name, url, SiteCategories.serialize(selectedCategories))
          }
        },
        enabled = url.isNotBlank() && selectedCategories.isNotEmpty(),
        colors = ButtonDefaults.buttonColors(
          containerColor = colorScheme.primary,
          contentColor = colorScheme.onPrimary,
        ),
      ) {
        Text(stringResource(R.string.action_save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel), color = colorScheme.onSurfaceVariant)
      }
    },
  )
}

@Composable
private fun CategorySelectChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    color = if (selected) colorScheme.primary else colorScheme.surfaceVariant,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, if (selected) colorScheme.primary else colorScheme.outlineVariant),
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (selected) {
        Icon(
          imageVector = Icons.Filled.Check,
          contentDescription = null,
          tint = colorScheme.onPrimary,
          modifier = Modifier.size(14.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
      )
    }
  }
}
