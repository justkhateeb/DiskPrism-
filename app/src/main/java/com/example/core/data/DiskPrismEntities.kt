package com.example.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "indexed_files")
data class IndexedFileEntity(
  @PrimaryKey val canonicalId: String,
  val uriString: String,
  val displayName: String,
  val relativeFolder: String,
  val volumeKey: String,
  val mimeType: String,
  val sizeBytes: Long,
  val isSizeKnown: Boolean,
  val lastModifiedMs: Long,
  val durationMs: Long,
  val providerAuthority: String,
  val isMediaStore: Boolean,
  val isWritable: Boolean,
  val supportsTrash: Boolean,
  val blake3Hex: String?,
  val dHash: Long?,
  val indexedAtMs: Long
)

@Entity(tableName = "protected_paths")
data class ProtectedPathEntity(
  @PrimaryKey val path: String,
  val addedAtMs: Long
)

@Entity(tableName = "history_entries")
data class HistoryEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val planId: String,
  val timestampMs: Long,
  val outcome: String,
  val itemCount: Int,
  val reportedBytes: Long,
  val observedFreeDeltaBytes: Long?,
  val summary: String,
  val detail: String,
  val restorableUrisJoined: String
)

@Entity(tableName = "pending_journal")
data class PendingJournalEntity(
  @PrimaryKey val planId: String,
  val actionType: String, // "TRASH" or "PERMANENT_DELETE"
  val createdAtMs: Long,
  val urisJoined: String,
  val reportedBytes: Long,
  val freeSpaceBeforeBytes: Long,
  val itemCount: Int
)

@Entity(tableName = "scan_summary")
data class ScanSummaryEntity(
  @PrimaryKey val id: Int = 1,
  val lastScanMs: Long,
  val scopeLabel: String,
  val scannedFileCount: Int,
  val totalAccessibleBytes: Long,
  val skippedCount: Int,
  val aliasDeduplicatedCount: Int,
  val confirmedDuplicateSavingsBytes: Long,
  val wasInterrupted: Boolean
)
