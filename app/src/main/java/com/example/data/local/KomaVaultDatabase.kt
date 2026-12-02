package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
  entities = [
    SavedSiteEntity::class,
    WebHistoryEntity::class,
    LocalComicEntity::class,
    BlockedDomainEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class KomaVaultDatabase : RoomDatabase() {
  abstract fun savedSiteDao(): SavedSiteDao
  abstract fun webHistoryDao(): WebHistoryDao
  abstract fun localComicDao(): LocalComicDao
  abstract fun blockedDomainDao(): BlockedDomainDao

  companion object {
    @Volatile
    private var INSTANCE: KomaVaultDatabase? = null

    fun getInstance(context: Context): KomaVaultDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
      }
    }

    private fun buildDatabase(appContext: Context): KomaVaultDatabase {
      return Room.databaseBuilder(
        appContext,
        KomaVaultDatabase::class.java,
        "komavault.db",
      )
        .addCallback(
          object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
              super.onCreate(db)
              CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val database = INSTANCE ?: return@launch
                if (database.savedSiteDao().count() == 0) {
                  database.savedSiteDao().upsert(
                    SavedSiteEntity(
                      name = "Comix",
                      url = "https://comix.to",
                      category = "Manga",
                      isPinned = true,
                      isDefault = true,
                    )
                  )
                }
              }
            }
          }
        )
        .fallbackToDestructiveMigration()
        .build()
    }
  }
}
