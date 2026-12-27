package com.example.core.data

import android.content.Context
import android.content.SharedPreferences
import com.example.core.model.AppSettings
import com.example.core.model.HistoryEntry
import com.example.core.model.HistoryOutcome
import com.example.core.model.SavedReviewRule
import com.example.core.model.ScanSnapshot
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

  private val _savedRules = MutableStateFlow(readRules())
  val savedRules: StateFlow<List<SavedReviewRule>> = _savedRules.asStateFlow()

  private val _snapshots = MutableStateFlow(readSnapshots())
  val snapshots: StateFlow<List<ScanSnapshot>> = _snapshots.asStateFlow()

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

  fun resetAppearance() {
    prefs.edit()
      .putString(KEY_THEME, ThemeMode.SYSTEM.name)
      .putBoolean(KEY_REDUCED_MOTION, false)
      .putBoolean(KEY_HAPTICS, true)
      .apply()
    _settings.value = _settings.value.copy(
      themeMode = ThemeMode.SYSTEM,
      reducedMotion = false,
      hapticsEnabled = true
    )
  }

  fun updateReducedMotion(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
    _settings.value = _settings.value.copy(reducedMotion = enabled)
  }

  fun updateHapticsEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
    _settings.value = _settings.value.copy(hapticsEnabled = enabled)
  }

  fun updateHiddenPreviews(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_HIDDEN_PREVIEWS, enabled).apply()
    _settings.value = _settings.value.copy(hiddenPreviews = enabled)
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

  fun updateFreeSpaceGoalGb(gb: Int) {
    val clean = gb.coerceIn(1, 500)
    prefs.edit().putInt(KEY_GOAL_GB, clean).apply()
    _settings.value = _settings.value.copy(freeSpaceGoalGb = clean)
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

  fun addSavedRule(rule: SavedReviewRule) {
    val next = (_savedRules.value + rule).take(20)
    persistRules(next)
    _savedRules.value = next
  }

  fun deleteSavedRule(ruleId: String) {
    val next = _savedRules.value.filterNot { it.id == ruleId }
    persistRules(next)
    _savedRules.value = next
  }

  fun appendSnapshot(snapshot: ScanSnapshot) {
    val next = (_snapshots.value + snapshot).takeLast(12)
    persistSnapshots(next)
    _snapshots.value = next
  }

  suspend fun addProtectedFolder(path: String) {
    val clean = path.trim()
    if (clean.isNotEmpty()) {
      dao.insertProtectedPath(ProtectedPathEntity(clean, System.currentTimeMillis()))
    }
  }

  suspend fun removeProtectedFolder(path: String) = dao.deleteProtectedPath(path)

  suspend fun saveIndexedFiles(files: List<IndexedFileEntity>) {
    if (files.isNotEmpty()) dao.upsertIndexedFiles(files)
  }

  suspend fun getCachedIndex(): Map<String, IndexedFileEntity> =
    dao.getAllIndexedFiles().associateBy { it.canonicalId }

  suspend fun saveScanSummary(summary: ScanSummaryEntity) = dao.upsertLastSummary(summary)

  suspend fun recordHistory(entry: HistoryEntry): Long = dao.insertHistory(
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

  suspend fun journalPending(entry: PendingJournalEntity) = dao.upsertPendingJournal(entry)
  suspend fun completePending(planId: String) = dao.deletePendingJournal(planId)
  suspend fun getPendingSnapshot(): List<PendingJournalEntity> = dao.getPendingJournalSnapshot()

  suspend fun clearAllHistoryAndIndex() {
    dao.clearIndexedFiles()
    dao.clearHistory()
    dao.clearPendingJournal()
    dao.clearLastSummary()
    prefs.edit().remove(KEY_SNAPSHOTS).apply()
    _snapshots.value = emptyList()
  }

  private fun readSettings(): AppSettings {
    val themeName = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
    val theme = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM
    val excludedRaw = prefs.getString(KEY_EXCLUDED_EXT, "").orEmpty()
    val excluded = excludedRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    return AppSettings(
      themeMode = theme,
      reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
      hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
      hiddenPreviews = prefs.getBoolean(KEY_HIDDEN_PREVIEWS, false),
      largeFileThresholdMb = prefs.getInt(KEY_LARGE_MB, 100),
      oldFileAgeDays = prefs.getInt(KEY_OLD_DAYS, 90),
      enableSimilarPhotos = prefs.getBoolean(KEY_SIMILAR_PHOTOS, true),
      freeSpaceGoalGb = prefs.getInt(KEY_GOAL_GB, 5),
      excludedExtensions = excluded
    )
  }

  private fun readRules(): List<SavedReviewRule> {
    val raw = prefs.getString(KEY_RULES, "").orEmpty()
    if (raw.isBlank()) {
      return listOf(
        SavedReviewRule(
          id = "default_recordings",
          title = "Monthly review of recordings over 1 GB",
          queryText = "videos over 1 GB",
          minSizeMb = 1000,
          cadenceLabel = "Monthly review"
        ),
        SavedReviewRule(
          id = "default_screenshots",
          title = "Old screenshots over 90 days",
          queryText = "screenshots older than 90 days",
          minAgeDays = 90,
          cadenceLabel = "Manual check"
        )
      )
    }
    return raw.split("\n").mapNotNull { line ->
      val parts = line.split("\t")
      if (parts.size >= 5) {
        SavedReviewRule(
          id = parts[0],
          title = parts[1],
          queryText = parts[2],
          minSizeMb = parts[3].toIntOrNull() ?: 0,
          minAgeDays = parts[4].toIntOrNull() ?: 0,
          cadenceLabel = parts.getOrNull(5) ?: "Manual review"
        )
      } else null
    }
  }

  private fun persistRules(rules: List<SavedReviewRule>) {
    val encoded = rules.joinToString("\n") { r ->
      listOf(r.id, r.title, r.queryText, r.minSizeMb, r.minAgeDays, r.cadenceLabel)
        .joinToString("\t")
    }
    prefs.edit().putString(KEY_RULES, encoded).apply()
  }

  private fun readSnapshots(): List<ScanSnapshot> {
    val raw = prefs.getString(KEY_SNAPSHOTS, "").orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.split(";;").mapNotNull { block ->
      val parts = block.split("|")
      if (parts.size < 7) return@mapNotNull null
      val bucketMap = parts[5].split(",").mapNotNull { kv ->
        val p = kv.split("=")
        if (p.size == 2) p[0] to (p[1].toLongOrNull() ?: 0L) else null
      }.toMap()
      val volSet = parts[6].split(",").filter { it.isNotBlank() }.toSet()
      ScanSnapshot(
        id = parts[0],
        timestampMs = parts[1].toLongOrNull() ?: 0L,
        scopeSignature = parts[2],
        scopeLabel = parts[3],
        totalAccessibleBytes = parts[4].toLongOrNull() ?: 0L,
        fileCount = parts.getOrNull(7)?.toIntOrNull() ?: 0,
        bytesByBucket = bucketMap,
        folderBytes = emptyMap(),
        activeVolumeIds = volSet
      )
    }
  }

  private fun persistSnapshots(snaps: List<ScanSnapshot>) {
    val encoded = snaps.joinToString(";;") { s ->
      val buckets = s.bytesByBucket.entries.joinToString(",") { "${it.key}=${it.value}" }
      val vols = s.activeVolumeIds.joinToString(",")
      listOf(
        s.id,
        s.timestampMs,
        s.scopeSignature.replace("|", "_"),
        s.scopeLabel.replace("|", "_"),
        s.totalAccessibleBytes,
        buckets,
        vols,
        s.fileCount
      ).joinToString("|")
    }
    prefs.edit().putString(KEY_SNAPSHOTS, encoded).apply()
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
    private const val KEY_HAPTICS = "haptics_enabled"
    private const val KEY_HIDDEN_PREVIEWS = "hidden_previews"
    private const val KEY_LARGE_MB = "large_file_mb"
    private const val KEY_OLD_DAYS = "old_file_days"
    private const val KEY_SIMILAR_PHOTOS = "similar_photos"
    private const val KEY_GOAL_GB = "goal_gb"
    private const val KEY_EXCLUDED_EXT = "excluded_extensions"
    private const val KEY_RULES = "saved_review_rules"
    private const val KEY_SNAPSHOTS = "scan_snapshots"

    fun create(context: Context): DiskPrismRepository {
      val db = DiskPrismDatabase.getInstance(context)
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      return DiskPrismRepository(db.dao(), prefs)
    }
  }
}
