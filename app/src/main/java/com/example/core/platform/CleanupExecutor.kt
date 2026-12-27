package com.example.core.platform

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.core.data.DiskPrismRepository
import com.example.core.data.PendingJournalEntity
import com.example.core.engine.ByteFormat
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.model.HistoryEntry
import com.example.core.model.HistoryOutcome
import com.example.core.model.ReviewItem
import com.example.core.model.ReviewPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VerifiedPlanResult(
  val validItems: List<ReviewItem>,
  val skippedReasons: List<String>
)

/**
 * Handles controlled, journaled cleanup operations:
 * - Rechecks grant, identity, size, modification state, protected folders, and retained duplicate right before acting
 * - Uses MediaStore.createTrashRequest (API 30+) for recoverable media deletion & restore
 * - Allows permanent delete only for individually selected writable non-directory SAF documents
 * - Journals every pending operation before launch and reconciles after cancellation/process death without replaying
 */
class CleanupExecutor(
  private val context: Context,
  private val repository: DiskPrismRepository,
  private val volumeInspector: VolumeInspector,
  private val readOnlyMode: Boolean = false
) {
  private val resolver: ContentResolver = context.contentResolver

  val isReadOnly: Boolean get() = readOnlyMode

  suspend fun recheckPlanBeforeAction(
    plan: ReviewPlan,
    protectedFolders: List<String>
  ): VerifiedPlanResult = withContext(Dispatchers.IO) {
    val valid = mutableListOf<ReviewItem>()
    val skipped = mutableListOf<String>()

    for (item in plan.items) {
      val f = item.file
      if (DiskPrismAnalyzer.isProtected(f, protectedFolders)) {
        skipped.add("${f.displayName}: located in a protected folder")
        continue
      }
      if (item.retainedCopyUri != null) {
        val retainedUri = Uri.parse(item.retainedCopyUri)
        val retainedSize = queryCurrentSize(retainedUri)
        val retainedReadable = uriReadable(retainedUri)
        if (!retainedReadable || retainedSize == null) {
          skipped.add("${f.displayName}: retained duplicate copy is no longer accessible")
          continue
        }
        if (f.isSizeKnown && retainedSize >= 0L && retainedSize != f.sizeBytes) {
          skipped.add("${f.displayName}: retained duplicate copy size changed since scan")
          continue
        }
      }
      val meta = queryCurrentMetadata(Uri.parse(f.uriString))
      if (meta == null) {
        skipped.add("${f.displayName}: file missing or permission revoked")
        continue
      }
      if (f.isSizeKnown && meta.sizeBytes != f.sizeBytes) {
        skipped.add("${f.displayName}: file size changed since scan — refresh required")
        continue
      }
      if (f.lastModifiedMs > 0L && meta.lastModifiedMs > 0L && (meta.lastModifiedMs / 1000L) != (f.lastModifiedMs / 1000L)) {
        skipped.add("${f.displayName}: file modified timestamp changed since scan — refresh required")
        continue
      }
      valid.add(item)
    }

    VerifiedPlanResult(valid, skipped)
  }

  suspend fun prepareTrashRequestIntent(
    planId: String,
    items: List<ReviewItem>
  ): PendingIntent? = withContext(Dispatchers.IO) {
    if (readOnlyMode) return@withContext null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || items.isEmpty()) return@withContext null
    val uris = items.map { Uri.parse(it.file.uriString) }
    val freeBefore = volumeInspector.primaryFreeBytes()
    val totalBytes = items.distinctBy { it.file.canonicalId }.sumOf { it.file.sizeBytes }

    // Journal pending operation BEFORE launching system confirmation sheet
    repository.journalPending(
      PendingJournalEntity(
        planId = planId,
        actionType = "TRASH",
        createdAtMs = System.currentTimeMillis(),
        urisJoined = uris.joinToString("\n") { it.toString() },
        reportedBytes = totalBytes,
        freeSpaceBeforeBytes = freeBefore,
        itemCount = items.size
      )
    )

    runCatching {
      MediaStore.createTrashRequest(resolver, uris, true)
    }.getOrNull()
  }

  suspend fun prepareRestoreRequestIntent(
    uris: List<String>
  ): PendingIntent? = withContext(Dispatchers.IO) {
    if (readOnlyMode) return@withContext null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || uris.isEmpty()) return@withContext null
    runCatching {
      MediaStore.createTrashRequest(resolver, uris.map { Uri.parse(it) }, false)
    }.getOrNull()
  }

  suspend fun finalizeTrashResult(
    planId: String,
    items: List<ReviewItem>,
    userConfirmed: Boolean,
    skippedCount: Int
  ) = withContext(Dispatchers.IO) {
    val pending = repository.getPendingSnapshot().firstOrNull { it.planId == planId }
    val freeBefore = pending?.freeSpaceBeforeBytes ?: volumeInspector.primaryFreeBytes()
    val freeAfter = volumeInspector.primaryFreeBytes()
    val observedDelta = (freeAfter - freeBefore)
    val bytes = items.distinctBy { it.file.canonicalId }.sumOf { it.file.sizeBytes }

    if (userConfirmed) {
      repository.recordHistory(
        HistoryEntry(
          planId = planId,
          timestampMs = System.currentTimeMillis(),
          outcome = HistoryOutcome.TRASHED,
          itemCount = items.size,
          reportedBytes = bytes,
          observedFreeDeltaBytes = observedDelta,
          summary = "Moved ${items.size} item${if (items.size == 1) "" else "s"} to Android Trash",
          detail = "Reported ${ByteFormat.format(bytes)} moved to trash. Observed free space delta: ${formatSignedDelta(observedDelta)}.${if (skippedCount > 0) " Skipped $skippedCount changed item(s)." else ""}",
          restorableUris = items.map { it.file.uriString }
        )
      )
    } else {
      repository.recordHistory(
        HistoryEntry(
          planId = planId,
          timestampMs = System.currentTimeMillis(),
          outcome = HistoryOutcome.CANCELLED,
          itemCount = items.size,
          reportedBytes = bytes,
          observedFreeDeltaBytes = null,
          summary = "Trash confirmation declined",
          detail = "No items were modified. Android system prompt was cancelled or denied."
        )
      )
    }
    repository.completePending(planId)
  }

  suspend fun executePermanentDocumentDeletes(
    planId: String,
    items: List<ReviewItem>
  ): Int = withContext(Dispatchers.IO) {
    if (readOnlyMode) return@withContext 0
    if (items.isEmpty()) return@withContext 0
    val freeBefore = volumeInspector.primaryFreeBytes()
    var deletedCount = 0
    var deletedBytes = 0L
    val failures = mutableListOf<String>()

    repository.journalPending(
      PendingJournalEntity(
        planId = planId,
        actionType = "PERMANENT_DELETE",
        createdAtMs = System.currentTimeMillis(),
        urisJoined = items.joinToString("\n") { it.file.uriString },
        reportedBytes = items.sumOf { it.file.sizeBytes },
        freeSpaceBeforeBytes = freeBefore,
        itemCount = items.size
      )
    )

    for (item in items) {
      // Safety guard: never delete directories or MediaStore items via this path
      if (item.file.isMediaStore || item.file.mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
        failures.add("${item.file.displayName}: unsupported target")
        continue
      }
      val ok = runCatching {
        DocumentsContract.deleteDocument(resolver, Uri.parse(item.file.uriString))
      }.getOrDefault(false)
      if (ok) {
        deletedCount += 1
        deletedBytes += item.file.sizeBytes
      } else {
        failures.add("${item.file.displayName}: provider rejected delete")
      }
    }

    val freeAfter = volumeInspector.primaryFreeBytes()
    val observedDelta = freeAfter - freeBefore
    repository.recordHistory(
      HistoryEntry(
        planId = planId,
        timestampMs = System.currentTimeMillis(),
        outcome = if (deletedCount > 0) HistoryOutcome.PERMANENTLY_DELETED else HistoryOutcome.FAILED,
        itemCount = deletedCount,
        reportedBytes = deletedBytes,
        observedFreeDeltaBytes = observedDelta,
        summary = if (deletedCount > 0) {
          "Permanently deleted $deletedCount document${if (deletedCount == 1) "" else "s"}"
        } else {
          "Permanent delete failed"
        },
        detail = buildString {
          append("Deleted ${ByteFormat.format(deletedBytes)}. Observed free space delta: ${formatSignedDelta(observedDelta)}.")
          if (failures.isNotEmpty()) append(" Failures: ${failures.joinToString("; ")}")
        }
      )
    )
    repository.completePending(planId)
    deletedCount
  }

  /**
   * Reconciles any interrupted journal entries after process death without ever replaying destructive requests.
   */
  suspend fun reconcilePendingJournalOnStartup() = withContext(Dispatchers.IO) {
    val pending = repository.getPendingSnapshot()
    for (entry in pending) {
      repository.recordHistory(
        HistoryEntry(
          planId = entry.planId,
          timestampMs = System.currentTimeMillis(),
          outcome = HistoryOutcome.PENDING_RECONCILE,
          itemCount = entry.itemCount,
          reportedBytes = entry.reportedBytes,
          observedFreeDeltaBytes = null,
          summary = "Interrupted ${entry.actionType.lowercase().replace('_', ' ')} detected",
          detail = "DiskPrism closed before this operation finished. No request was replayed. Check History or rescan to confirm current state."
        )
      )
      repository.completePending(entry.planId)
    }
  }

  private fun uriReadable(uri: Uri): Boolean {
    return runCatching {
      resolver.openFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)
  }

  private data class CurrentFileMeta(val sizeBytes: Long, val lastModifiedMs: Long)

  private fun queryCurrentMetadata(uri: Uri): CurrentFileMeta? {
    val isMedia = uri.authority == MediaStore.AUTHORITY
    val cols = if (isMedia) {
      arrayOf(OpenableColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
    } else {
      arrayOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
    }
    return runCatching {
      resolver.query(uri, cols, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return null
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
        val modMs = if (isMedia) {
          val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
          if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) * 1000L else 0L
        } else {
          val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
          if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
        }
        CurrentFileMeta(size, modMs)
      }
    }.getOrElse {
      runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
          if (!cursor.moveToFirst()) return null
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
          CurrentFileMeta(size, 0L)
        }
      }.getOrNull()
    }
  }

  private fun queryCurrentSize(uri: Uri): Long? = queryCurrentMetadata(uri)?.sizeBytes

  private fun formatSignedDelta(bytes: Long): String {
    return when {
      bytes > 0L -> "+${ByteFormat.format(bytes)} freed"
      bytes < 0L -> "-${ByteFormat.format(-bytes)} used"
      else -> "0 B change reported yet"
    }
  }
}
