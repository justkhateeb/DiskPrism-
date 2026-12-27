package com.example.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    IndexedFileEntity::class,
    ProtectedPathEntity::class,
    HistoryEntryEntity::class,
    PendingJournalEntity::class,
    ScanSummaryEntity::class
  ],
  version = 1,
  exportSchema = false
)
abstract class DiskPrismDatabase : RoomDatabase() {
  abstract fun dao(): DiskPrismDao

  companion object {
    @Volatile
    private var INSTANCE: DiskPrismDatabase? = null

    fun getInstance(context: Context): DiskPrismDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          DiskPrismDatabase::class.java,
          "diskprism_local.db"
        ).fallbackToDestructiveMigration(true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
