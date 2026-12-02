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
  val category: String = "Manga", // Manga, Manhwa, Manhua, Other
  val isPinned: Boolean = false,
  val isDefault: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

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
