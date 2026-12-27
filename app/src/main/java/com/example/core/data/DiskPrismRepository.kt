package com.example.core.data

import android.content.Context
import android.content.SharedPreferences
import com.example.core.model.AppSettings
import com.example.core.model.HistoryEntry
import com.example.core.model.HistoryOutcome
import com.example.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class DiskPrismRepository(
  private val dao: DiskPrismDao,
  private val prefs: SharedPreferences
) {
  private val _settings = MutableStateFlow(readSettings())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  val protectedPaths: Flow<List<String>> = dao.observeProtectedPaths()
    .map { list -> list.map { it.path } }

  val history: Flow<List<HistoryEntry>> = dao.observeHistory()
    .map { list -> list.map { it.toDomain() } }

  val pendingJournal: Flow<List<PendingJournalEntity>> = dao.observePendingJournal()

  val lastSummary: Flow<ScanSummaryEntity?> = dao.observeLastSummary()

  fun updateThemeMode(mode: ThemeMode) {
    prefs.edit().putString(KEY_THEME, mode.name).apply()
    _settings.value = _settings.value.copy(themeMode = mode)
  }

  fun updateReducedMotion(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
    _settings.value = _settings.value.copy(reducedMotion = enabled)
  }

  fun updateLargeFileThreshold(mb: Int) {
    prefs.edit().putInt(KEY_LARGE_MB, mb).apply()
    _settings.value = _settings.value.copy(largeFileThresholdMb = mb)
  }

  fun updateOldFileAgeDays(days: Int) {
    prefs.edit().putInt(KEY_OLD_DAYS, days).apply()
    _settings.value = _settings.value.copy(oldFileAgeDays = days)
  }

  fun updateSimilarPhotosEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SIMILAR_PHOTOS, enabled).apply()
    _settings.value = _settings.value.copy(enableSimilarPhotos = enabled)
  }

  fun addExcludedExtension(ext: String) {
    val clean = ext.trim().lowercase().removePrefix(".")
    if (clean.isEmpty()) return
    val next = (_settings.value.excludedExtensions + clean).distinct().sorted()
    prefs.edit().putString(KEY_EXCLUDED_EXT, next.joinToString(",")).apply()
    _settings.value = _settings.value.copy(excludedExtensions = next)
  }

  fun removeExcludedExtension(ext: String) {
    val next = _settings.value.excludedExtensions.filterNot { it.equals(ext, ignoreCase = true) }
    prefs.edit().putString(KEY_EXCLUDED_EXT, next.joinToString(",")).apply()
    _settings.value = _settings.value.copy(excludedExtensions = next)
  }

  suspend fun addProtectedFolder(path: String) {
    val clean = path.trim()
    if (clean.isNotEmpty()) {
      dao.insertProtectedPath(ProtectedPathEntity(clean, System.currentTimeMillis()))
    }
  }

  suspend fun removeProtectedFolder(path: String) {
    dao.deleteProtectedPath(path)
  }

  suspend fun saveIndexedFiles(files: List<IndexedFileEntity>) {
    if (files.isNotEmpty()) {
      dao.upsertIndexedFiles(files)
    }
  }

  suspend fun getCachedIndex(): Map<String, IndexedFileEntity> =
    dao.getAllIndexedFiles().associateBy { it.canonicalId }

  suspend fun saveScanSummary(summary: ScanSummaryEntity) {
    dao.upsertLastSummary(summary)
  }

  suspend fun recordHistory(entry: HistoryEntry): Long {
    return dao.insertHistory(
      HistoryEntryEntity(
        planId = entry.planId,
        timestampMs = entry.timestampMs,
        outcome = entry.outcome.name,
        itemCount = entry.itemCount,
        reportedBytes = entry.reportedBytes,
        observedFreeDeltaBytes = entry.observedFreeDeltaBytes,
        summary = entry.summary,
        detail = entry.detail,
        restorableUrisJoined = entry.restorableUris.joinToString("\n")
      )
    )
  }

  suspend fun journalPending(entry: PendingJournalEntity) {
    dao.upsertPendingJournal(entry)
  }

  suspend fun completePending(planId: String) {
    dao.deletePendingJournal(planId)
  }

  suspend fun getPendingSnapshot(): List<PendingJournalEntity> = dao.getPendingJournalSnapshot()

  suspend fun clearAllHistoryAndIndex() {
    dao.clearIndexedFiles()
    dao.clearHistory()
    dao.clearPendingJournal()
    dao.clearLastSummary()
  }

  private fun readSettings(): AppSettings {
    val themeName = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
    val theme = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM
    val excludedRaw = prefs.getString(KEY_EXCLUDED_EXT, "").orEmpty()
    val excluded = excludedRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    return AppSettings(
      themeMode = theme,
      reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
      largeFileThresholdMb = prefs.getInt(KEY_LARGE_MB, 100),
      oldFileAgeDays = prefs.getInt(KEY_OLD_DAYS, 90),
      enableSimilarPhotos = prefs.getBoolean(KEY_SIMILAR_PHOTOS, true),
      excludedExtensions = excluded
    )
  }

  private fun HistoryEntryEntity.toDomain(): HistoryEntry {
    val parsedOutcome = HistoryOutcome.entries.firstOrNull { it.name == outcome } ?: HistoryOutcome.FAILED
    val uris = restorableUrisJoined.split("\n").filter { it.isNotBlank() }
    return HistoryEntry(
      id = id,
      planId = planId,
      timestampMs = timestampMs,
      outcome = parsedOutcome,
      itemCount = itemCount,
      reportedBytes = reportedBytes,
      observedFreeDeltaBytes = observedFreeDeltaBytes,
      summary = summary,
      detail = detail,
      restorableUris = uris
    )
  }

  companion object {
    private const val PREFS_NAME = "diskprism_prefs"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_REDUCED_MOTION = "reduced_motion"
    private const val KEY_LARGE_MB = "large_file_mb"
    private const val KEY_OLD_DAYS = "old_file_days"
    private const val KEY_SIMILAR_PHOTOS = "similar_photos"
    private const val KEY_EXCLUDED_EXT = "excluded_extensions"

    fun create(context: Context): DiskPrismRepository {
      val db = DiskPrismDatabase.getInstance(context)
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      return DiskPrismRepository(db.dao(), prefs)
    }
  }
}
