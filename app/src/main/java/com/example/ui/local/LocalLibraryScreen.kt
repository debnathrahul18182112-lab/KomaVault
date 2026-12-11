package com.example.ui.local

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LocalComicEntity
import com.example.data.reader.NaturalOrderComparator
import com.example.ui.theme.Amber400
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo600
import com.example.ui.theme.Pink500
import com.example.ui.theme.Red400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface700
import com.example.ui.theme.Surface800
import com.example.ui.theme.Surface900
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc200
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import java.io.File
import java.util.Locale

enum class LocalSortMode(val label: String) {
  RECENTLY_READ("Recently Read"),
  TITLE_AZ("Title A–Z"),
  RECENTLY_ADDED("Recently Added"),
  UNREAD("Unread First"),
}

@Composable
fun LocalLibraryScreen(
  allComics: List<LocalComicEntity>,
  continueReading: List<LocalComicEntity>,
  isImporting: Boolean,
  isOpeningComic: Boolean,
  onImportFolderClick: () -> Unit,
  onImportFilesClick: () -> Unit,
  onOpenComic: (LocalComicEntity) -> Unit,
  onTranslateInKomaTl: (LocalComicEntity) -> Unit,
  onDeleteComic: (LocalComicEntity) -> Unit,
  modifier: Modifier = Modifier,
) {
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var sortMode by rememberSaveable { mutableStateOf(LocalSortMode.RECENTLY_READ) }
  var sortMenuExpanded by remember { mutableStateOf(false) }

  val filteredComics = remember(allComics, searchQuery, sortMode) {
    val q = searchQuery.trim()
    val searched = if (q.isEmpty()) {
      allComics
    } else {
      allComics.filter {
        it.title.contains(q, ignoreCase = true) ||
          it.seriesName.contains(q, ignoreCase = true) ||
          it.format.contains(q, ignoreCase = true)
      }
    }
    when (sortMode) {
      LocalSortMode.RECENTLY_READ -> searched.sortedWith(
        compareByDescending<LocalComicEntity> { it.lastReadAt }.thenByDescending { it.addedAt }
      )
      LocalSortMode.TITLE_AZ -> searched.sortedWith(compareBy(NaturalOrderComparator) { it.title })
      LocalSortMode.RECENTLY_ADDED -> searched.sortedByDescending { it.addedAt }
      LocalSortMode.UNREAD -> searched.sortedWith(
        compareBy<LocalComicEntity> { it.lastReadAt > 0L }.thenByDescending { it.addedAt }
      )
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val columns = when {
      maxWidth >= 840.dp -> 4
      maxWidth >= 560.dp -> 3
      else -> 2
    }

    LazyVerticalGrid(
      columns = GridCells.Fixed(columns),
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Import Action Bar
      item(span = { GridItemSpan(columns) }) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onImportFolderClick,
            enabled = !isImporting,
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("local_import_folder_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.CreateNewFolder,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.local_import_folder))
          }

          OutlinedButton(
            onClick = onImportFilesClick,
            enabled = !isImporting,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("local_import_files_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.FileOpen,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.local_import_files), color = MaterialTheme.colorScheme.onSurface)
          }
        }
      }

      if (isImporting || isOpeningComic) {
        item(span = { GridItemSpan(columns) }) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = if (isImporting) "Scanning & indexing offline comics…" else "Preparing pages…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      // Search & Sort Row
      item(span = { GridItemSpan(columns) }) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
              Text(
                stringResource(R.string.local_search_placeholder),
                color = Zinc500,
                style = MaterialTheme.typography.bodySmall,
              )
            },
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
            modifier = Modifier
              .weight(1f)
              .testTag("local_search_input"),
          )

          Box {
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { sortMenuExpanded = true }
                .testTag("local_sort_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Sort,
                  contentDescription = "Sort library",
                  tint = MaterialTheme.colorScheme.onSurface,
                )
              }
            }

            DropdownMenu(
              expanded = sortMenuExpanded,
              onDismissRequest = { sortMenuExpanded = false },
              containerColor = MaterialTheme.colorScheme.surface,
            ) {
              LocalSortMode.entries.forEach { mode ->
                DropdownMenuItem(
                  text = {
                    Text(
                      text = mode.label,
                      color = if (sortMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                      fontWeight = if (sortMode == mode) FontWeight.SemiBold else FontWeight.Normal,
                    )
                  },
                  onClick = {
                    sortMode = mode
                    sortMenuExpanded = false
                  },
                )
              }
            }
          }
        }
      }

      // Continue Reading Carousel
      if (continueReading.isNotEmpty() && searchQuery.isBlank()) {
        item(span = { GridItemSpan(columns) }) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = stringResource(R.string.local_continue_reading),
              style = MaterialTheme.typography.titleMedium,
              color = Zinc200,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(continueReading, key = { "continue_${it.id}" }) { comic ->
                ContinueReadingCard(
                  comic = comic,
                  onClick = { onOpenComic(comic) },
                )
              }
            }
          }
        }
      }

      // Library Header
      item(span = { GridItemSpan(columns) }) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.local_all_library),
            style = MaterialTheme.typography.titleMedium,
            color = Zinc200,
          )
          Text(
            text = "${filteredComics.size} item(s) · ${sortMode.label}",
            style = MaterialTheme.typography.labelSmall,
            color = Zinc500,
          )
        }
      }

      if (filteredComics.isEmpty()) {
        item(span = { GridItemSpan(columns) }) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(56.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.MenuBook,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(28.dp),
                )
              }
              Text(
                text = stringResource(R.string.local_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
              )
              Text(
                text = stringResource(R.string.local_empty_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      } else {
        items(filteredComics, key = { it.id }) { comic ->
          LocalComicGridCard(
            comic = comic,
            onClick = { onOpenComic(comic) },
            onTranslateInKomaTl = { onTranslateInKomaTl(comic) },
            onDelete = { onDeleteComic(comic) },
          )
        }
      }
    }
  }
}

@Composable
private fun ContinueReadingCard(
  comic: LocalComicEntity,
  onClick: () -> Unit,
) {
  val progress = if (comic.totalPages > 0) {
    ((comic.currentPage + 1).toFloat() / comic.totalPages).coerceIn(0f, 1f)
  } else 0f

  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .width(220.dp)
      .clip(MaterialTheme.shapes.large)
      .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ComicCoverBox(
        coverPath = comic.coverPath,
        format = comic.format,
        modifier = Modifier
          .width(56.dp)
          .height(78.dp),
        showFormatPill = false,
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        FormatPill(format = comic.format)
        Text(
          text = comic.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (comic.totalPages > 0) "${comic.currentPage + 1} / ${comic.totalPages}" else "Resume",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(4.dp)),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun LocalComicGridCard(
  comic: LocalComicEntity,
  onClick: () -> Unit,
  onTranslateInKomaTl: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuOpen by remember { mutableStateOf(false) }
  val progress = if (comic.totalPages > 0 && comic.lastReadAt > 0L) {
    ((comic.currentPage + 1).toFloat() / comic.totalPages).coerceIn(0f, 1f)
  } else 0f

  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .clickable(onClick = onClick)
      .testTag("local_comic_card_${comic.id}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(modifier = Modifier.fillMaxWidth()) {
        ComicCoverBox(
          coverPath = comic.coverPath,
          format = comic.format,
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.72f),
          showFormatPill = true,
        )

        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(4.dp),
        ) {
          IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier
              .size(32.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.55f)),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
              tint = Zinc100,
              modifier = Modifier.size(16.dp),
            )
          }
          DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_translate_in_komatl), color = Emerald400) },
              leadingIcon = { Icon(Icons.Filled.Translate, null, tint = Emerald400) },
              onClick = {
                menuOpen = false
                onTranslateInKomaTl()
              },
              modifier = Modifier.testTag("local_comic_translate_komatl_${comic.id}"),
            )
            DropdownMenuItem(
              text = { Text("Remove from library", color = Red400) },
              leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Red400) },
              onClick = {
                menuOpen = false
                onDelete()
              },
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Text(
          text = comic.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = comic.seriesName.ifBlank { comic.format },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (comic.totalPages > 0) {
              val displayPage = if (comic.lastReadAt > 0L) comic.currentPage + 1 else 0
              "$displayPage / ${comic.totalPages}"
            } else {
              "Tap to read"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(4.dp)),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ComicCoverBox(
  coverPath: String?,
  format: String,
  modifier: Modifier = Modifier,
  showFormatPill: Boolean,
) {
  val coverFile = remember(coverPath) { coverPath?.let { File(it) }?.takeIf { it.exists() } }
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
      .background(
        Brush.linearGradient(
          colors = listOf(Surface700, Surface900),
        )
      ),
  ) {
    if (coverFile != null) {
      AsyncImage(
        model = coverFile,
        contentDescription = "Comic cover",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.MenuBook,
          contentDescription = null,
          tint = Indigo400.copy(alpha = 0.6f),
          modifier = Modifier.size(34.dp),
        )
      }
    }

    if (showFormatPill) {
      FormatPill(
        format = format,
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(8.dp),
      )
    }
  }
}

@Composable
private fun FormatPill(format: String, modifier: Modifier = Modifier) {
  val accent = when (format.uppercase(Locale.US)) {
    "CBZ", "ZIP" -> Emerald500
    "CBR" -> Amber400
    "PDF" -> Pink500
    else -> Blue500
  }
  Surface(
    modifier = modifier,
    color = Color.Black.copy(alpha = 0.72f),
    shape = RoundedCornerShape(6.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
  ) {
    Text(
      text = format.uppercase(Locale.US),
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}
