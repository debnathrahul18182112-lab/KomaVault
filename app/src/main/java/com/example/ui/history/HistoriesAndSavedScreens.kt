package com.example.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.LocalComicEntity
import com.example.data.local.SavedSiteEntity
import com.example.data.local.WebHistoryEntity
import com.example.ui.components.CategoryBadge
import com.example.ui.theme.Amber400
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Red400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface800
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc200
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoriesScreen(
  webHistory: List<WebHistoryEntity>,
  recentLocalComics: List<LocalComicEntity>,
  onOpenWebUrl: (String) -> Unit,
  onOpenLocalComic: (LocalComicEntity) -> Unit,
  onToggleBookmark: (url: String, title: String) -> Unit,
  onDeleteHistoryItem: (Long) -> Unit,
  onClearHistory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var query by rememberSaveable { mutableStateOf("") }

  val filteredWeb = remember(webHistory, query) {
    if (query.isBlank()) webHistory
    else webHistory.filter {
      it.title.contains(query, true) || it.domain.contains(query, true) || it.url.contains(query, true)
    }
  }
  val filteredLocal = remember(recentLocalComics, query) {
    if (query.isBlank()) recentLocalComics
    else recentLocalComics.filter { it.title.contains(query, true) || it.seriesName.contains(query, true) }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.histories_title),
            style = MaterialTheme.typography.headlineSmall,
            color = Zinc100,
          )
          if (webHistory.isNotEmpty()) {
            TextButton(
              onClick = onClearHistory,
              modifier = Modifier.testTag("histories_clear_button"),
            ) {
              Icon(Icons.Filled.DeleteSweep, null, tint = Red400, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text(stringResource(R.string.histories_clear_all), color = Red400)
            }
          }
        }
      }

      item {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Filter web chapters & local reads…", color = Zinc500) },
          leadingIcon = { Icon(Icons.Filled.Search, null, tint = Zinc400, modifier = Modifier.size(18.dp)) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
          ),
          modifier = Modifier.fillMaxWidth(),
        )
      }

      if (filteredLocal.isNotEmpty()) {
        item {
          Text(
            text = "Recent Offline Reads",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        items(filteredLocal, key = { "local_hist_${it.id}" }) { comic ->
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.large)
              .clickable { onOpenLocalComic(comic) },
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .padding(14.dp),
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
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = comic.title,
                  style = MaterialTheme.typography.titleSmall,
                  color = Zinc100,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${comic.format} · Page ${comic.currentPage + 1}/${comic.totalPages.coerceAtLeast(1)} · ${formatTime(comic.lastReadAt)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Zinc400,
                )
              }
            }
          }
        }
      }

      if (filteredWeb.isNotEmpty()) {
        item {
          Text(
            text = "Web Reader History",
            style = MaterialTheme.typography.titleSmall,
            color = Zinc400,
          )
        }
        items(filteredWeb, key = { "web_hist_${it.id}" }) { item ->
          WebHistoryRowCard(
            item = item,
            onOpen = { onOpenWebUrl(item.url) },
            onToggleBookmark = { onToggleBookmark(item.url, item.title) },
            onDelete = { onDeleteHistoryItem(item.id) },
          )
        }
      }

      if (filteredWeb.isEmpty() && filteredLocal.isEmpty()) {
        item {
          EmptyStateCard(
            icon = Icons.Filled.History,
            title = stringResource(R.string.histories_empty_title),
            subtitle = stringResource(R.string.histories_empty_desc),
          )
        }
      }
    }
  }
}

@Composable
fun SavedScreen(
  bookmarkedChapters: List<WebHistoryEntity>,
  pinnedSites: List<SavedSiteEntity>,
  onOpenWebUrl: (String) -> Unit,
  onToggleBookmark: (url: String, title: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var query by rememberSaveable { mutableStateOf("") }

  val filteredBookmarks = remember(bookmarkedChapters, query) {
    if (query.isBlank()) bookmarkedChapters
    else bookmarkedChapters.filter { it.title.contains(query, true) || it.domain.contains(query, true) }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text(
          text = stringResource(R.string.saved_title),
          style = MaterialTheme.typography.headlineSmall,
          color = Zinc100,
        )
      }

      item {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Search saved chapters…", color = Zinc500) },
          leadingIcon = { Icon(Icons.Filled.Search, null, tint = Zinc400, modifier = Modifier.size(18.dp)) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
          ),
          modifier = Modifier.fillMaxWidth(),
        )
      }

      if (pinnedSites.isNotEmpty() && query.isBlank()) {
        item {
          Text(
            text = "Pinned Reader Sources",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        items(pinnedSites, key = { "pinned_${it.id}" }) { site ->
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.large)
              .clickable { onOpenWebUrl(site.url) },
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(Icons.Filled.Language, null, tint = Sky400, modifier = Modifier.size(22.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(site.name, style = MaterialTheme.typography.titleSmall, color = Zinc100)
                Text(site.url, style = MaterialTheme.typography.labelSmall, color = Zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              CategoryBadge(category = site.category)
            }
          }
        }
      }

      item {
        Text(
          text = "Bookmarked Chapters (${filteredBookmarks.size})",
          style = MaterialTheme.typography.titleSmall,
          color = Zinc400,
        )
      }

      if (filteredBookmarks.isEmpty()) {
        item {
          EmptyStateCard(
            icon = Icons.Filled.Bookmark,
            title = stringResource(R.string.saved_empty_title),
            subtitle = stringResource(R.string.saved_empty_desc),
          )
        }
      } else {
        items(filteredBookmarks, key = { "bm_${it.id}" }) { item ->
          WebHistoryRowCard(
            item = item,
            onOpen = { onOpenWebUrl(item.url) },
            onToggleBookmark = { onToggleBookmark(item.url, item.title) },
            onDelete = null,
          )
        }
      }
    }
  }
}

@Composable
private fun WebHistoryRowCard(
  item: WebHistoryEntity,
  onOpen: () -> Unit,
  onToggleBookmark: () -> Unit,
  onDelete: (() -> Unit)?,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .clickable(onClick = onOpen),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Language,
        contentDescription = null,
        tint = Sky400,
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
          text = "${item.domain} · ${formatTime(item.lastVisitedAt)}",
          style = MaterialTheme.typography.labelSmall,
          color = Zinc500,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      IconButton(onClick = onToggleBookmark) {
        Icon(
          imageVector = if (item.isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
          contentDescription = "Toggle bookmark",
          tint = if (item.isBookmarked) Amber400 else Zinc400,
        )
      }

      if (onDelete != null) {
        IconButton(onClick = onDelete) {
          Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = stringResource(R.string.action_delete),
            tint = Zinc500,
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyStateCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.extraLarge,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
      Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
  }
}

private fun formatTime(millis: Long): String {
  if (millis <= 0L) return ""
  return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))
}
