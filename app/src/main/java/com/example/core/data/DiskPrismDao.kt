package com.example.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiskPrismDao {
  @Query("SELECT * FROM indexed_files")
  suspend fun getAllIndexedFiles(): List<IndexedFileEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertIndexedFiles(items: List<IndexedFileEntity>)

  @Query("DELETE FROM indexed_files")
  suspend fun clearIndexedFiles()

  @Query("DELETE FROM indexed_files WHERE canonicalId NOT IN (:activeIds)")
  suspend fun pruneStaleIndexedFiles(activeIds: List<String>)

  @Query("SELECT * FROM protected_paths ORDER BY addedAtMs DESC")
  fun observeProtectedPaths(): Flow<List<ProtectedPathEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertProtectedPath(entry: ProtectedPathEntity)

  @Query("DELETE FROM protected_paths WHERE path = :path")
  suspend fun deleteProtectedPath(path: String)

  @Query("SELECT * FROM history_entries ORDER BY timestampMs DESC")
  fun observeHistory(): Flow<List<HistoryEntryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertHistory(entry: HistoryEntryEntity): Long

  @Query("DELETE FROM history_entries")
  suspend fun clearHistory()

  @Query("SELECT * FROM pending_journal ORDER BY createdAtMs DESC")
  fun observePendingJournal(): Flow<List<PendingJournalEntity>>

  @Query("SELECT * FROM pending_journal")
  suspend fun getPendingJournalSnapshot(): List<PendingJournalEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPendingJournal(entry: PendingJournalEntity)

  @Query("DELETE FROM pending_journal WHERE planId = :planId")
  suspend fun deletePendingJournal(planId: String)

  @Query("DELETE FROM pending_journal")
  suspend fun clearPendingJournal()

  @Query("SELECT * FROM scan_summary WHERE id = 1")
  fun observeLastSummary(): Flow<ScanSummaryEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLastSummary(summary: ScanSummaryEntity)

  @Query("DELETE FROM scan_summary")
  suspend fun clearLastSummary()
}
