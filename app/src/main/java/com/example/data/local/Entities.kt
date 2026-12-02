package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "saved_sites",
  indices = [Index(value = ["url"], unique = true)],
)
data class SavedSiteEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val url: String,
  val category: String = "Manga", // Comma-separated: Anime, Manga, Manhwa, Manhua, Other
  val isPinned: Boolean = false,
  val isDefault: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Multi-select category helpers for comma-separated storage in [SavedSiteEntity.category]
 * without altering the Room database schema or losing existing saved sites.
 */
object SiteCategories {
  const val ALL = "All"
  val SELECTABLE: List<String> = listOf("Anime", "Manga", "Manhwa", "Manhua", "Other")
  val FILTER_TABS: List<String> = listOf(ALL) + SELECTABLE

  fun parse(raw: String): List<String> {
    val tokens = raw.split(",")
      .map { it.trim() }
      .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return listOf("Manga")
    if (tokens.any { it.equals(ALL, ignoreCase = true) }) return SELECTABLE

    val canonicalSet = LinkedHashSet<String>()
    for (token in tokens) {
      val matched = SELECTABLE.firstOrNull { it.equals(token, ignoreCase = true) }
      canonicalSet.add(matched ?: token)
    }
    val ordered = SELECTABLE.filter { it in canonicalSet }
    val extras = canonicalSet.filter { it !in SELECTABLE }
    return (ordered + extras).ifEmpty { listOf("Manga") }
  }

  fun serialize(selected: Collection<String>): String {
    val normalized = selected
      .map { it.trim() }
      .filter { it.isNotEmpty() && !it.equals(ALL, ignoreCase = true) }
      .map { token -> SELECTABLE.firstOrNull { it.equals(token, ignoreCase = true) } ?: token }
      .toSet()
    if (normalized.isEmpty()) return "Other"
    val ordered = SELECTABLE.filter { it in normalized } + normalized.filter { it !in SELECTABLE }
    return ordered.joinToString(",")
  }

  fun matchesFilter(rawCategory: String, selectedFilter: String): Boolean {
    if (selectedFilter.equals(ALL, ignoreCase = true)) return true
    return parse(rawCategory).any { it.equals(selectedFilter, ignoreCase = true) }
  }

  fun isAllSelected(selected: Collection<String>): Boolean =
    SELECTABLE.all { canonical -> selected.any { it.equals(canonical, ignoreCase = true) } }

  fun displayLabel(rawCategory: String): String {
    val parsed = parse(rawCategory)
    return if (isAllSelected(parsed)) ALL else parsed.joinToString(", ")
  }
}

@Entity(
  tableName = "web_history",
  indices = [Index(value = ["url"], unique = true)],
)
data class WebHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val url: String,
  val domain: String,
  val lastVisitedAt: Long = System.currentTimeMillis(),
  val isBookmarked: Boolean = false,
)

@Entity(
  tableName = "local_comics",
  indices = [Index(value = ["uriString"], unique = true)],
)
data class LocalComicEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val uriString: String,
  val format: String, // CBZ, CBR, ZIP, PDF, DIR
  val seriesName: String = "",
  val coverPath: String? = null,
  val currentPage: Int = 0,
  val totalPages: Int = 0,
  val readingMode: String = "WEBTOON", // WEBTOON, RTL, LTR
  val lastReadAt: Long = 0L,
  val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "blocked_domains")
data class BlockedDomainEntity(
  @PrimaryKey val domain: String,
  val isCustom: Boolean = true,
  val isWhitelisted: Boolean = false,
)
