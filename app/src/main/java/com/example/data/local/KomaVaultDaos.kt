package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedSiteDao {
  @Query("SELECT * FROM saved_sites ORDER BY isPinned DESC, isDefault DESC, createdAt DESC")
  fun observeAll(): Flow<List<SavedSiteEntity>>

  @Query("SELECT * FROM saved_sites ORDER BY isPinned DESC, createdAt DESC")
  suspend fun getAllSnapshot(): List<SavedSiteEntity>

  @Query("SELECT COUNT(*) FROM saved_sites")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(site: SavedSiteEntity): Long

  @Update
  suspend fun update(site: SavedSiteEntity)

  @Delete
  suspend fun delete(site: SavedSiteEntity)

  @Query("UPDATE saved_sites SET isPinned = :pinned WHERE id = :id")
  suspend fun setPinned(id: Long, pinned: Boolean)
}

@Dao
interface WebHistoryDao {
  @Query("SELECT * FROM web_history ORDER BY lastVisitedAt DESC")
  fun observeAll(): Flow<List<WebHistoryEntity>>

  @Query("SELECT * FROM web_history WHERE isBookmarked = 1 ORDER BY lastVisitedAt DESC")
  fun observeBookmarked(): Flow<List<WebHistoryEntity>>

  @Query("SELECT * FROM web_history ORDER BY lastVisitedAt DESC LIMIT 1")
  fun observeLatest(): Flow<WebHistoryEntity?>

  @Query("SELECT * FROM web_history ORDER BY lastVisitedAt DESC")
  suspend fun getAllSnapshot(): List<WebHistoryEntity>

  @Query("SELECT * FROM web_history WHERE url = :url LIMIT 1")
  suspend fun findByUrl(url: String): WebHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: WebHistoryEntity): Long

  @Query("UPDATE web_history SET isBookmarked = :bookmarked WHERE url = :url")
  suspend fun setBookmarkedByUrl(url: String, bookmarked: Boolean)

  @Query("DELETE FROM web_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM web_history WHERE isBookmarked = 0")
  suspend fun clearUnbookmarkedHistory()
}

@Dao
interface LocalComicDao {
  @Query("SELECT * FROM local_comics ORDER BY lastReadAt DESC, addedAt DESC")
  fun observeAll(): Flow<List<LocalComicEntity>>

  @Query("SELECT * FROM local_comics WHERE lastReadAt > 0 ORDER BY lastReadAt DESC LIMIT 12")
  fun observeContinueReading(): Flow<List<LocalComicEntity>>

  @Query("SELECT * FROM local_comics ORDER BY addedAt DESC")
  suspend fun getAllSnapshot(): List<LocalComicEntity>

  @Query("SELECT * FROM local_comics WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): LocalComicEntity?

  @Query("SELECT * FROM local_comics WHERE uriString = :uriString LIMIT 1")
  suspend fun findByUri(uriString: String): LocalComicEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIgnore(comic: LocalComicEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(comic: LocalComicEntity): Long

  @Query(
    "UPDATE local_comics SET currentPage = :currentPage, totalPages = :totalPages, " +
      "readingMode = :readingMode, lastReadAt = :lastReadAt WHERE id = :id"
  )
  suspend fun updateProgress(
    id: Long,
    currentPage: Int,
    totalPages: Int,
    readingMode: String,
    lastReadAt: Long,
  )

  @Query("UPDATE local_comics SET coverPath = :coverPath, totalPages = :totalPages WHERE id = :id")
  suspend fun updateMetadata(id: Long, coverPath: String?, totalPages: Int)

  @Query("DELETE FROM local_comics WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface BlockedDomainDao {
  @Query("SELECT * FROM blocked_domains ORDER BY isWhitelisted ASC, domain ASC")
  fun observeAll(): Flow<List<BlockedDomainEntity>>

  @Query("SELECT * FROM blocked_domains")
  suspend fun getAllSnapshot(): List<BlockedDomainEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: BlockedDomainEntity)

  @Query("DELETE FROM blocked_domains WHERE domain = :domain")
  suspend fun delete(domain: String)
}
