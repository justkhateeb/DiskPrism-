package com.example.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.data.DiskPrismRepository
import com.example.core.data.ScanSummaryEntity
import com.example.core.engine.ByteFormat
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.engine.NativeRustBridge
import com.example.core.model.AppSettings
import com.example.core.model.AppTab
import com.example.core.model.BenchmarkResult
import com.example.core.model.CleanCategory
import com.example.core.model.EngineBackendInfo
import com.example.core.model.FindingGroup
import com.example.core.model.HistoryEntry
import com.example.core.model.HistoryOutcome
import com.example.core.model.PermissionState
import com.example.core.model.ReviewItem
import com.example.core.model.ReviewPlan
import com.example.core.model.ScanProgress
import com.example.core.model.ScanResultSummary
import com.example.core.model.ScanStage
import com.example.core.model.ScannedFile
import com.example.core.model.ThemeMode
import com.example.core.model.VolumeInfo
import com.example.core.platform.CleanupExecutor
import com.example.core.platform.StoragePermissions
import com.example.core.platform.StorageScanner
import com.example.core.platform.VolumeInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class PendingTrashConfirmation(
  val planId: String,
  val items: List<ReviewItem>,
  val skippedReasons: List<String>,
  val pendingIntent: PendingIntent
)

data class DiskPrismUiState(
  val activeTab: AppTab = AppTab.OVERVIEW,
  val showSettings: Boolean = false,
  val showExplorer: Boolean = false,
  val explorerInitialCategory: String? = null,
  val openGroupId: String? = null,
  val showReviewSheet: Boolean = false,
  val volumes: List<VolumeInfo> = emptyList(),
  val permissionState: PermissionState = PermissionState(),
  val settings: AppSettings = AppSettings(),
  val protectedFolders: List<String> = emptyList(),
  val history: List<HistoryEntry> = emptyList(),
  val lastPersistedSummary: ScanSummaryEntity? = null,
  val scanProgress: ScanProgress = ScanProgress(),
  val scanResult: ScanResultSummary? = null,
  val showScanScreen: Boolean = false,
  val selectedSafTreeUris: List<Uri> = emptyList(),
  val selectedSafFileUris: List<Uri> = emptyList(),
  // Deliberately starts EMPTY — zero pre-selected deletions
  val selectedUrisForCleanup: Set<String> = emptySet(),
  val retainedOverrideByGroup: Map<String, String> = emptyMap(),
  val appCacheBytes: Long = 0L,
  val engineInfo: EngineBackendInfo = NativeRustBridge.backendInfo(),
  val benchmarkResult: BenchmarkResult? = null,
  val isBenchmarkRunning: Boolean = false,
  val statusMessage: String? = null,
  val pendingTrashPrompt: PendingTrashConfirmation? = null,
  val pendingRestoreIntent: PendingIntent? = null,
  val pendingPermanentDeleteItems: List<ReviewItem> = emptyList()
) {
  val selectedReviewPlan: ReviewPlan?
    get() {
      val result = scanResult ?: return null
      if (selectedUrisForCleanup.isEmpty()) return null
      val picked = mutableListOf<ReviewItem>()
      val seenCanonical = mutableSetOf<String>()
      for (group in result.findings) {
        val retained = retainedOverrideByGroup[group.id] ?: group.retainedUri
        for (file in group.items) {
          if (file.uriString in selectedUrisForCleanup &&
            file.uriString != retained &&
            seenCanonical.add(file.canonicalId)
          ) {
            picked.add(
              ReviewItem(
                file = file,
                category = group.category,
                isTrashEligible = file.supportsTrash,
                isPermanentDeleteEligible = !file.supportsTrash && file.isWritable && !file.isMediaStore,
                retainedCopyUri = if (group.category == CleanCategory.EXACT_DUPLICATES) retained else null
              )
            )
          }
        }
      }
      if (picked.isEmpty()) return null
      return ReviewPlan(
        id = "plan_${picked.size}_${picked.sumOf { it.file.sizeBytes }}",
        createdAtMs = System.currentTimeMillis(),
        items = picked
      )
    }

  val activeGroup: FindingGroup?
    get() = openGroupId?.let { id -> scanResult?.findings?.firstOrNull { it.id == id } }
}

class DiskPrismViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = DiskPrismRepository.create(application)
  private val volumeInspector = VolumeInspector(application)
  private val scanner = StorageScanner(application, repository, volumeInspector)
  private val cleanupExecutor = CleanupExecutor(application, repository, volumeInspector)

  private val _uiState = MutableStateFlow(DiskPrismUiState())
  val uiState: StateFlow<DiskPrismUiState> = _uiState.asStateFlow()

  private var scanJob: Job? = null
  private var lastTrashPending: PendingTrashConfirmation? = null

  init {
    refreshEnvironment()
    viewModelScope.launch {
      cleanupExecutor.reconcilePendingJournalOnStartup()
    }
    viewModelScope.launch {
      combine(
        repository.settings,
        repository.protectedPaths,
        repository.history,
        repository.lastSummary
      ) { settings, protectedPaths, history, lastSummary ->
        Quadruple(settings, protectedPaths, history, lastSummary)
      }.collect { (settings, protectedPaths, history, lastSummary) ->
        _uiState.update { state ->
          state.copy(
            settings = settings.copy(protectedFolders = protectedPaths),
            protectedFolders = protectedPaths,
            history = history,
            lastPersistedSummary = lastSummary
          )
        }
      }
    }
  }

  fun refreshEnvironment() {
    viewModelScope.launch(Dispatchers.IO) {
      val volumes = volumeInspector.inspectVolumes()
      val perm = StoragePermissions.queryState(getApplication())
      val cacheBytes = volumeInspector.diskPrismCacheBytes()
      val persistedTrees = perm.persistedFolderUris.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
      _uiState.update {
        it.copy(
          volumes = volumes,
          permissionState = perm,
          appCacheBytes = cacheBytes,
          selectedSafTreeUris = (it.selectedSafTreeUris + persistedTrees).distinctBy { u -> u.toString() }
        )
      }
    }
  }

  fun selectTab(tab: AppTab) {
    _uiState.update {
      it.copy(activeTab = tab, showSettings = false, showExplorer = false, openGroupId = null)
    }
  }

  fun openSettings(open: Boolean) {
    _uiState.update { it.copy(showSettings = open) }
  }

  fun openExplorer(open: Boolean, initialCategory: String? = null) {
    _uiState.update { it.copy(showExplorer = open, explorerInitialCategory = initialCategory) }
  }

  fun openGroup(groupId: String?) {
    _uiState.update { it.copy(openGroupId = groupId) }
  }

  fun openReviewSheet(open: Boolean) {
    _uiState.update { it.copy(showReviewSheet = open) }
  }

  fun openScanScreen(open: Boolean) {
    _uiState.update { it.copy(showScanScreen = open) }
  }

  fun dismissStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun onSafFolderPicked(uri: Uri?) {
    if (uri == null) return
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
      getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags)
    }.onFailure {
      runCatching {
        getApplication<Application>().contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
      }
    }
    _uiState.update {
      it.copy(
        selectedSafTreeUris = (it.selectedSafTreeUris + uri).distinctBy { u -> u.toString() },
        statusMessage = "Folder added to scan scope."
      )
    }
    refreshEnvironment()
  }

  fun onSafFilesPicked(uris: List<Uri>) {
    if (uris.isEmpty()) return
    _uiState.update {
      it.copy(
        selectedSafFileUris = (it.selectedSafFileUris + uris).distinctBy { u -> u.toString() },
        statusMessage = "Added ${uris.size} file${if (uris.size == 1) "" else "s"} to scan scope."
      )
    }
  }

  fun startDeepScan(includeMediaStore: Boolean = true) {
    val state = _uiState.value
    val perm = StoragePermissions.queryState(getApplication())
    val hasAnyScope = (includeMediaStore && perm.mediaAccess.name != "NONE") ||
      state.selectedSafTreeUris.isNotEmpty() ||
      state.selectedSafFileUris.isNotEmpty()

    if (!hasAnyScope) {
      _uiState.update {
        it.copy(
          permissionState = perm,
          statusMessage = "Grant media access or pick a folder/files before scanning."
        )
      }
      return
    }

    scanJob?.cancel()
    scanner.setPaused(false)
    _uiState.update {
      it.copy(
        permissionState = perm,
        showScanScreen = true,
        selectedUrisForCleanup = emptySet(),
        scanProgress = ScanProgress(
          isActive = true,
          stage = ScanStage.ENUMERATING,
          scopeLabel = "Preparing read-only scan..."
        )
      )
    }

    scanJob = viewModelScope.launch {
      val summary = scanner.runScan(
        permissionState = perm,
        includeMediaStore = includeMediaStore,
        safTreeUris = state.selectedSafTreeUris,
        safFileUris = state.selectedSafFileUris,
        settings = state.settings.copy(protectedFolders = state.protectedFolders),
        onProgress = { progress ->
          _uiState.update { it.copy(scanProgress = progress) }
        }
      )
      _uiState.update {
        it.copy(
          scanResult = summary,
          selectedUrisForCleanup = emptySet(), // Never auto-select deletions!
          appCacheBytes = volumeInspector.diskPrismCacheBytes()
        )
      }
      refreshEnvironment()
    }
  }

  fun togglePauseScan() {
    val currentlyPaused = _uiState.value.scanProgress.isPaused
    val next = !currentlyPaused
    scanner.setPaused(next)
    _uiState.update {
      it.copy(
        scanProgress = it.scanProgress.copy(
          isPaused = next,
          stage = if (next) ScanStage.PAUSED else it.scanProgress.stage
        )
      )
    }
  }

  fun cancelScan() {
    scanner.setPaused(false)
    scanJob?.cancel()
    _uiState.update {
      it.copy(
        scanProgress = it.scanProgress.copy(
          isActive = false,
          isPaused = false,
          stage = ScanStage.CANCELLED
        )
      )
    }
  }

  fun finishScanViewToClean() {
    _uiState.update {
      it.copy(showScanScreen = false, activeTab = AppTab.CLEAN)
    }
  }

  fun toggleItemSelected(groupId: String, file: ScannedFile) {
    val group = _uiState.value.scanResult?.findings?.firstOrNull { it.id == groupId } ?: return
    val retainedUri = _uiState.value.retainedOverrideByGroup[groupId] ?: group.retainedUri
    if (group.category == CleanCategory.EXACT_DUPLICATES && file.uriString == retainedUri) {
      _uiState.update {
        it.copy(statusMessage = "At least one distinct copy must stay retained.")
      }
      return
    }
    _uiState.update { state ->
      val next = state.selectedUrisForCleanup.toMutableSet()
      if (!next.add(file.uriString)) {
        next.remove(file.uriString)
      }
      state.copy(selectedUrisForCleanup = next)
    }
  }

  fun setRetainedCopy(groupId: String, uriString: String) {
    _uiState.update { state ->
      val nextOverrides = state.retainedOverrideByGroup + (groupId to uriString)
      // Remove the newly retained copy from deletion selection automatically
      val nextSelection = state.selectedUrisForCleanup - uriString
      state.copy(
        retainedOverrideByGroup = nextOverrides,
        selectedUrisForCleanup = nextSelection
      )
    }
  }

  fun clearSelection() {
    _uiState.update { it.copy(selectedUrisForCleanup = emptySet()) }
  }

  fun protectFolder(path: String) {
    viewModelScope.launch {
      repository.addProtectedFolder(path)
      _uiState.update { it.copy(statusMessage = "Protected folder: $path") }
    }
  }

  fun removeProtectedFolder(path: String) {
    viewModelScope.launch {
      repository.removeProtectedFolder(path)
    }
  }

  fun addExcludedExtension(ext: String) {
    repository.addExcludedExtension(ext)
  }

  fun removeExcludedExtension(ext: String) {
    repository.removeExcludedExtension(ext)
  }

  fun updateThemeMode(mode: ThemeMode) = repository.updateThemeMode(mode)
  fun updateReducedMotion(enabled: Boolean) = repository.updateReducedMotion(enabled)
  fun updateLargeFileThreshold(mb: Int) = repository.updateLargeFileThreshold(mb)
  fun updateOldFileAgeDays(days: Int) = repository.updateOldFileAgeDays(days)
  fun updateSimilarPhotos(enabled: Boolean) = repository.updateSimilarPhotosEnabled(enabled)

  fun clearDiskPrismCache() {
    viewModelScope.launch(Dispatchers.IO) {
      val freed = volumeInspector.clearDiskPrismCache()
      repository.recordHistory(
        HistoryEntry(
          planId = "cache_${UUID.randomUUID().toString().take(8)}",
          timestampMs = System.currentTimeMillis(),
          outcome = HistoryOutcome.CACHE_CLEARED,
          itemCount = 1,
          reportedBytes = freed,
          observedFreeDeltaBytes = freed,
          summary = "Cleared DiskPrism regenerable cache",
          detail = "Removed ${ByteFormat.format(freed)} owned strictly by DiskPrism."
        )
      )
      _uiState.update {
        it.copy(
          appCacheBytes = volumeInspector.diskPrismCacheBytes(),
          statusMessage = "Cleared ${ByteFormat.format(freed)} of DiskPrism cache."
        )
      }
    }
  }

  fun clearHistoryAndIndex() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.clearAllHistoryAndIndex()
      _uiState.update {
        it.copy(
          scanResult = null,
          selectedUrisForCleanup = emptySet(),
          statusMessage = "Local index and history cleared."
        )
      }
    }
  }

  fun runSyntheticBenchmark() {
    if (_uiState.value.isBenchmarkRunning) return
    _uiState.update { it.copy(isBenchmarkRunning = true) }
    viewModelScope.launch(Dispatchers.Default) {
      val result = DiskPrismAnalyzer.runSyntheticBenchmark(100_000)
      _uiState.update {
        it.copy(benchmarkResult = result, isBenchmarkRunning = false)
      }
    }
  }

  fun initiateTrashForSelected() {
    val plan = _uiState.value.selectedReviewPlan ?: return
    val trashCandidates = plan.trashItems
    if (trashCandidates.isEmpty()) return
    val planId = UUID.randomUUID().toString()
    viewModelScope.launch {
      val checked = cleanupExecutor.recheckPlanBeforeAction(
        plan.copy(items = trashCandidates),
        _uiState.value.protectedFolders
      )
      if (checked.validItems.isEmpty()) {
        _uiState.update {
          it.copy(
            showReviewSheet = false,
            statusMessage = "Skipped all selected items because files changed or access was revoked. Please rescan."
          )
        }
        return@launch
      }
      val pendingIntent = cleanupExecutor.prepareTrashRequestIntent(planId, checked.validItems)
      if (pendingIntent == null) {
        _uiState.update {
          it.copy(statusMessage = "System Trash request is unavailable for these items.")
        }
        return@launch
      }
      val confirmation = PendingTrashConfirmation(
        planId = planId,
        items = checked.validItems,
        skippedReasons = checked.skippedReasons,
        pendingIntent = pendingIntent
      )
      lastTrashPending = confirmation
      _uiState.update { it.copy(pendingTrashPrompt = confirmation, showReviewSheet = false) }
    }
  }

  fun onTrashPromptLaunched() {
    _uiState.update { it.copy(pendingTrashPrompt = null) }
  }

  fun onTrashPromptResult(approved: Boolean) {
    val pending = lastTrashPending ?: return
    lastTrashPending = null
    viewModelScope.launch {
      cleanupExecutor.finalizeTrashResult(
        planId = pending.planId,
        items = pending.items,
        userConfirmed = approved,
        skippedCount = pending.skippedReasons.size
      )
      if (approved) {
        val removedUris = pending.items.map { it.file.uriString }.toSet()
        _uiState.update { state ->
          val prunedFindings = state.scanResult?.findings?.mapNotNull { group ->
            val remaining = group.items.filterNot { it.uriString in removedUris }
            if (group.category == CleanCategory.EXACT_DUPLICATES && remaining.size < 2) null
            else if (group.category != CleanCategory.APP_CACHE && remaining.isEmpty()) null
            else group.copy(items = remaining)
          }
          state.copy(
            selectedUrisForCleanup = state.selectedUrisForCleanup - removedUris,
            scanResult = state.scanResult?.copy(findings = prunedFindings.orEmpty()),
            activeTab = AppTab.HISTORY,
            statusMessage = "Moved ${pending.items.size} item(s) to Android Trash."
          )
        }
      } else {
        _uiState.update { it.copy(statusMessage = "Trash request cancelled. Nothing was changed.") }
      }
      refreshEnvironment()
    }
  }

  fun requestPermanentDeleteConfirmation() {
    val plan = _uiState.value.selectedReviewPlan ?: return
    val permItems = plan.permanentOnlyItems
    if (permItems.isEmpty()) return
    _uiState.update { it.copy(pendingPermanentDeleteItems = permItems, showReviewSheet = false) }
  }

  fun dismissPermanentDeleteConfirmation() {
    _uiState.update { it.copy(pendingPermanentDeleteItems = emptyList()) }
  }

  fun confirmPermanentDeleteDocuments() {
    val items = _uiState.value.pendingPermanentDeleteItems
    if (items.isEmpty()) return
    val planId = UUID.randomUUID().toString()
    _uiState.update { it.copy(pendingPermanentDeleteItems = emptyList()) }
    viewModelScope.launch {
      val checked = cleanupExecutor.recheckPlanBeforeAction(
        ReviewPlan(planId, System.currentTimeMillis(), items),
        _uiState.value.protectedFolders
      )
      val deleted = cleanupExecutor.executePermanentDocumentDeletes(planId, checked.validItems)
      val removedUris = checked.validItems.map { it.file.uriString }.toSet()
      _uiState.update { state ->
        state.copy(
          selectedUrisForCleanup = state.selectedUrisForCleanup - removedUris,
          activeTab = AppTab.HISTORY,
          statusMessage = if (deleted > 0) "Permanently deleted $deleted document(s)." else "Could not delete selected document(s)."
        )
      }
      refreshEnvironment()
    }
  }

  fun initiateRestore(entry: HistoryEntry) {
    if (entry.restorableUris.isEmpty()) return
    viewModelScope.launch {
      val intent = cleanupExecutor.prepareRestoreRequestIntent(entry.restorableUris)
      if (intent == null) {
        _uiState.update { it.copy(statusMessage = "Restore unavailable for these items.") }
        return@launch
      }
      _uiState.update { it.copy(pendingRestoreIntent = intent) }
    }
  }

  fun onRestoreLaunched() {
    _uiState.update { it.copy(pendingRestoreIntent = null) }
  }

  fun onRestoreResult(approved: Boolean, count: Int) {
    viewModelScope.launch {
      if (approved) {
        repository.recordHistory(
          HistoryEntry(
            planId = "restore_${UUID.randomUUID().toString().take(8)}",
            timestampMs = System.currentTimeMillis(),
            outcome = HistoryOutcome.RESTORED,
            itemCount = count,
            reportedBytes = 0L,
            observedFreeDeltaBytes = null,
            summary = "Restore request confirmed via Android Trash",
            detail = "System restored eligible items back to their original MediaStore collections."
          )
        )
        _uiState.update { it.copy(statusMessage = "Items restored from Android Trash.") }
      }
      refreshEnvironment()
    }
  }

  private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
