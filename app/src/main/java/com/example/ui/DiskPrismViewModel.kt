package com.example.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.core.data.DiskPrismRepository
import com.example.core.data.ScanSummaryEntity
import com.example.core.engine.ByteFormat
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.engine.GrowthAnalyzer
import com.example.core.engine.LocalSearchParser
import com.example.core.engine.NativeRustBridge
import com.example.core.model.AppSettings
import com.example.core.model.AppTab
import com.example.core.model.BenchmarkResult
import com.example.core.model.CleanCategory
import com.example.core.model.EngineBackendInfo
import com.example.core.model.ExploreView
import com.example.core.model.FindingGroup
import com.example.core.model.FreeSpaceGoalSummary
import com.example.core.model.GrowthReport
import com.example.core.model.HistoryEntry
import com.example.core.model.HistoryOutcome
import com.example.core.model.HistoryView
import com.example.core.model.MapGrouping
import com.example.core.model.ParsedSearchQuery
import com.example.core.model.PermissionState
import com.example.core.model.ReviewItem
import com.example.core.model.ReviewPlan
import com.example.core.model.SavedReviewRule
import com.example.core.model.ScanMode
import com.example.core.model.ScanProgress
import com.example.core.model.ScanResultSummary
import com.example.core.model.ScanSnapshot
import com.example.core.model.ScanStage
import com.example.core.model.ScannedFile
import com.example.core.model.SearchFilterChip
import com.example.core.model.SortOption
import com.example.core.model.ThemeMode
import com.example.core.model.TreemapNode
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
import java.util.UUID

data class PendingTrashConfirmation(
  val planId: String,
  val items: List<ReviewItem>,
  val skippedReasons: List<String>,
  val pendingIntent: PendingIntent
)

data class DiskPrismUiState(
  val activeTab: AppTab = AppTab.OVERVIEW,
  val exploreView: ExploreView = ExploreView.MAP,
  val historyView: HistoryView = HistoryView.RECEIPTS,
  val mapGrouping: MapGrouping = MapGrouping.FOLDER,
  val mapBreadcrumbIds: List<String> = emptyList(),
  val previewCleanupEnabled: Boolean = false,
  val listSortOption: SortOption = SortOption.SIZE_DESC,
  val searchText: String = "",
  val parsedSearch: ParsedSearchQuery = ParsedSearchQuery("", emptyList()),
  val activeSearchChips: List<SearchFilterChip> = emptyList(),
  val selectedVolumeId: String? = null,
  val selectedScanMode: ScanMode = ScanMode.DEEP,
  val showSettings: Boolean = false,
  val showCustomScanDialog: Boolean = false,
  val openGroupId: String? = null,
  val inspectedFile: ScannedFile? = null,
  val showReviewSheet: Boolean = false,
  val volumes: List<VolumeInfo> = emptyList(),
  val permissionState: PermissionState = PermissionState(),
  val settings: AppSettings = AppSettings(),
  val savedRules: List<SavedReviewRule> = emptyList(),
  val snapshots: List<ScanSnapshot> = emptyList(),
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
  val isReadOnlyReview: Boolean = BuildConfig.READ_ONLY_REVIEW,
  val isActionInFlight: Boolean = false,
  val pendingTrashPrompt: PendingTrashConfirmation? = null,
  val pendingRestoreIntent: PendingIntent? = null,
  val pendingPermanentDeleteItems: List<ReviewItem> = emptyList()
) {
  val hasAnyAccess: Boolean
    get() = permissionState.mediaAccess.name != "NONE" ||
      selectedSafTreeUris.isNotEmpty() ||
      selectedSafFileUris.isNotEmpty()

  val activeVolume: VolumeInfo?
    get() = volumes.firstOrNull { it.id == selectedVolumeId }
      ?: volumes.firstOrNull { it.isPrimary }
      ?: volumes.firstOrNull()

  val groupedTreemapRoot: TreemapNode?
    get() = scanResult?.let {
      DiskPrismAnalyzer.buildGroupedTreemap(it.distinctFiles, mapGrouping)
    }

  val currentTreemapNode: TreemapNode?
    get() {
      var cur = groupedTreemapRoot ?: return null
      for (id in mapBreadcrumbIds) {
        cur = cur.children.firstOrNull { it.id == id } ?: break
      }
      return cur
    }

  val filteredAndSortedFiles: List<ScannedFile>
    get() {
      val files = scanResult?.distinctFiles.orEmpty()
      val filtered = if (activeSearchChips.isEmpty()) {
        files
      } else {
        files.filter { LocalSearchParser.matchesAll(it, activeSearchChips) }
      }
      return when (listSortOption) {
        SortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
        SortOption.NAME_ASC -> filtered.sortedBy { it.displayName.lowercase() }
        SortOption.MODIFIED_OLDEST -> filtered.sortedBy { if (it.lastModifiedMs > 0L) it.lastModifiedMs else Long.MAX_VALUE }
        SortOption.DUPLICATE_COUNT -> filtered.sortedWith(
          compareByDescending<ScannedFile> { it.duplicateGroupSize }.thenByDescending { it.sizeBytes }
        )
      }
    }

  val latestGrowthReport: GrowthReport?
    get() {
      if (snapshots.size < 2) return null
      val older = snapshots[snapshots.size - 2]
      val newer = snapshots[snapshots.size - 1]
      return GrowthAnalyzer.compareSnapshots(older, newer, snapshots)
    }

  val goalSummary: FreeSpaceGoalSummary?
    get() = scanResult?.let { DiskPrismAnalyzer.evaluateFreeSpaceGoal(it, settings.freeSpaceGoalGb) }

  val selectedReviewPlan: ReviewPlan?
    get() {
      val result = scanResult ?: return null
      if (selectedUrisForCleanup.isEmpty()) return null
      val picked = mutableListOf<ReviewItem>()
      val seenCanonical = mutableSetOf<String>()

      // First collect from findings (preserves retained duplicate copy safety!)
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
      // Also allow explicit single-item selections from Explore List (not part of exact dup retained set)
      for (file in result.distinctFiles) {
        if (file.uriString in selectedUrisForCleanup && seenCanonical.add(file.canonicalId)) {
          val dupGroup = result.findings.firstOrNull { g ->
            g.category == CleanCategory.EXACT_DUPLICATES && g.items.any { it.canonicalId == file.canonicalId }
          }
          val retained = dupGroup?.let { retainedOverrideByGroup[it.id] ?: it.retainedUri }
          if (retained == file.uriString) continue
          picked.add(
            ReviewItem(
              file = file,
              category = dupGroup?.category ?: CleanCategory.LARGE_FILES,
              isTrashEligible = file.supportsTrash,
              isPermanentDeleteEligible = !file.supportsTrash && file.isWritable && !file.isMediaStore,
              retainedCopyUri = retained
            )
          )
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
  private val cleanupExecutor = CleanupExecutor(
    context = application,
    repository = repository,
    volumeInspector = volumeInspector,
    readOnlyMode = BuildConfig.READ_ONLY_REVIEW
  )

  private val _uiState = MutableStateFlow(DiskPrismUiState())
  val uiState: StateFlow<DiskPrismUiState> = _uiState.asStateFlow()

  private var scanJob: Job? = null
  private var lastTrashPending: PendingTrashConfirmation? = null

  init {
    refreshEnvironment()
    viewModelScope.launch { cleanupExecutor.reconcilePendingJournalOnStartup() }
    viewModelScope.launch {
      combine(
        repository.settings,
        repository.protectedPaths,
        repository.history,
        repository.lastSummary,
        repository.savedRules
      ) { settings, protectedPaths, history, lastSummary, rules ->
        listOf<Any?>(settings, protectedPaths, history, lastSummary, rules)
      }.collect { tuple ->
        val settings = tuple[0] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val protectedPaths = tuple[1] as List<String>
        @Suppress("UNCHECKED_CAST")
        val history = tuple[2] as List<HistoryEntry>
        val lastSummary = tuple[3] as ScanSummaryEntity?
        @Suppress("UNCHECKED_CAST")
        val rules = tuple[4] as List<SavedReviewRule>
        _uiState.update { state ->
          state.copy(
            settings = settings.copy(protectedFolders = protectedPaths),
            protectedFolders = protectedPaths,
            history = history,
            lastPersistedSummary = lastSummary,
            savedRules = rules
          )
        }
      }
    }
    viewModelScope.launch {
      repository.snapshots.collect { snaps ->
        _uiState.update { it.copy(snapshots = snaps) }
      }
    }
  }

  fun refreshEnvironment() {
    viewModelScope.launch(Dispatchers.IO) {
      val volumes = volumeInspector.inspectVolumes()
      val perm = StoragePermissions.queryState(getApplication())
      val cacheBytes = volumeInspector.diskPrismCacheBytes()
      val persistedTrees = perm.persistedFolderUris.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
      _uiState.update { state ->
        state.copy(
          volumes = volumes,
          selectedVolumeId = state.selectedVolumeId ?: volumes.firstOrNull { it.isPrimary }?.id ?: volumes.firstOrNull()?.id,
          permissionState = perm,
          appCacheBytes = cacheBytes,
          selectedSafTreeUris = (state.selectedSafTreeUris + persistedTrees).distinctBy { u -> u.toString() }
        )
      }
    }
  }

  fun selectTab(tab: AppTab) {
    _uiState.update {
      it.copy(activeTab = tab, showSettings = false, openGroupId = null, inspectedFile = null)
    }
  }

  fun selectExploreView(view: ExploreView) {
    _uiState.update { it.copy(activeTab = AppTab.EXPLORE, exploreView = view) }
  }

  fun selectHistoryView(view: HistoryView) {
    _uiState.update { it.copy(activeTab = AppTab.HISTORY, historyView = view) }
  }

  fun selectVolume(volumeId: String) {
    _uiState.update { it.copy(selectedVolumeId = volumeId) }
  }

  fun setMapGrouping(grouping: MapGrouping) {
    _uiState.update { it.copy(mapGrouping = grouping, mapBreadcrumbIds = emptyList()) }
  }

  fun drillDownTreemap(node: TreemapNode) {
    if (node.isDirectory && node.children.isNotEmpty()) {
      _uiState.update { it.copy(mapBreadcrumbIds = it.mapBreadcrumbIds + node.id) }
    } else if (node.sampleUri != null) {
      val file = _uiState.value.scanResult?.distinctFiles?.firstOrNull { it.uriString == node.sampleUri }
      if (file != null) _uiState.update { it.copy(inspectedFile = file) }
    }
  }

  fun popTreemapBreadcrumb(toIndex: Int? = null) {
    _uiState.update { state ->
      val next = when {
        toIndex == null -> state.mapBreadcrumbIds.dropLast(1)
        toIndex < 0 -> emptyList()
        else -> state.mapBreadcrumbIds.take(toIndex + 1)
      }
      state.copy(mapBreadcrumbIds = next)
    }
  }

  fun setPreviewCleanup(enabled: Boolean) {
    _uiState.update { it.copy(previewCleanupEnabled = enabled) }
  }

  fun setListSort(sort: SortOption) {
    _uiState.update { it.copy(listSortOption = sort) }
  }

  fun onSearchTextChanged(text: String) {
    val parsed = LocalSearchParser.parse(text)
    _uiState.update {
      it.copy(
        searchText = text,
        parsedSearch = parsed,
        activeSearchChips = parsed.chips
      )
    }
  }

  fun removeSearchChip(chipId: String) {
    _uiState.update { state ->
      state.copy(activeSearchChips = state.activeSearchChips.filterNot { it.id == chipId })
    }
  }

  fun applySavedRule(rule: SavedReviewRule) {
    onSearchTextChanged(rule.queryText)
    _uiState.update {
      it.copy(
        activeTab = AppTab.EXPLORE,
        exploreView = ExploreView.LIST,
        showSettings = false,
        statusMessage = "Applied review rule: ${rule.title}"
      )
    }
  }

  fun addSavedRule(title: String, query: String) {
    if (title.isBlank() || query.isBlank()) return
    repository.addSavedRule(
      SavedReviewRule(
        id = "rule_${UUID.randomUUID().toString().take(8)}",
        title = title.trim(),
        queryText = query.trim()
      )
    )
    _uiState.update { it.copy(statusMessage = "Saved review rule locally.") }
  }

  fun deleteSavedRule(ruleId: String) = repository.deleteSavedRule(ruleId)

  fun setScanMode(mode: ScanMode) {
    _uiState.update { it.copy(selectedScanMode = mode) }
  }

  fun openCustomScanDialog(open: Boolean) {
    _uiState.update { it.copy(showCustomScanDialog = open) }
  }

  fun inspectFile(file: ScannedFile?) {
    _uiState.update { it.copy(inspectedFile = file) }
  }

  fun openSettings(open: Boolean) {
    _uiState.update { it.copy(showSettings = open) }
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

  /**
   * Hierarchical Back contract:
   * 1. close open sheet/dialog
   * 2. exit selection
   * 3. zoom out treemap
   * 4. return to Overview
   */
  fun handleBackPress(): Boolean {
    val s = _uiState.value
    return when {
      s.showReviewSheet -> { openReviewSheet(false); true }
      s.inspectedFile != null -> { inspectFile(null); true }
      s.openGroupId != null -> { openGroup(null); true }
      s.showCustomScanDialog -> { openCustomScanDialog(false); true }
      s.showSettings -> { openSettings(false); true }
      s.showScanScreen -> { openScanScreen(false); true }
      s.selectedUrisForCleanup.isNotEmpty() -> { clearSelection(); true }
      s.activeTab == AppTab.EXPLORE && s.mapBreadcrumbIds.isNotEmpty() -> { popTreemapBreadcrumb(); true }
      s.activeTab != AppTab.OVERVIEW -> { selectTab(AppTab.OVERVIEW); true }
      else -> false
    }
  }

  fun onSafFolderPicked(uri: Uri?) {
    if (uri == null) return
    val flags = if (BuildConfig.READ_ONLY_REVIEW) {
      Intent.FLAG_GRANT_READ_URI_PERMISSION
    } else {
      Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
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
        statusMessage = if (BuildConfig.READ_ONLY_REVIEW) {
          "Folder added to read-only scan scope."
        } else {
          "Folder added to scan scope."
        }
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

  fun startDeepScan(
    includeMediaStore: Boolean = true,
    mode: ScanMode = _uiState.value.selectedScanMode
  ) {
    val state = _uiState.value
    val perm = StoragePermissions.queryState(getApplication())
    val hasAnyScope = (includeMediaStore && perm.mediaAccess.name != "NONE") ||
      state.selectedSafTreeUris.isNotEmpty() ||
      state.selectedSafFileUris.isNotEmpty()

    if (!hasAnyScope) {
      _uiState.update {
        it.copy(
          permissionState = perm,
          statusMessage = "Choose folders or grant media access before scanning."
        )
      }
      return
    }

    scanJob?.cancel()
    scanner.setPaused(false)
    _uiState.update {
      it.copy(
        permissionState = perm,
        selectedScanMode = mode,
        showCustomScanDialog = false,
        showScanScreen = true,
        selectedUrisForCleanup = emptySet(),
        scanProgress = ScanProgress(
          isActive = true,
          scanMode = mode,
          stage = ScanStage.ENUMERATING,
          scopeLabel = "Preparing read-only ${mode.label.lowercase()}..."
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
        scanMode = mode,
        onProgress = { progress ->
          _uiState.update { it.copy(scanProgress = progress.copy(scanMode = mode)) }
        }
      )
      _uiState.update {
        it.copy(
          scanResult = summary,
          mapBreadcrumbIds = emptyList(),
          selectedUrisForCleanup = emptySet(),
          appCacheBytes = volumeInspector.diskPrismCacheBytes()
        )
      }
      refreshEnvironment()
    }
  }

  fun togglePauseScan() {
    val next = !_uiState.value.scanProgress.isPaused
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
    _uiState.update { it.copy(showScanScreen = false, activeTab = AppTab.CLEAN) }
  }

  fun toggleItemSelected(groupId: String, file: ScannedFile) {
    val group = _uiState.value.scanResult?.findings?.firstOrNull { it.id == groupId }
    val retainedUri = group?.let { _uiState.value.retainedOverrideByGroup[groupId] ?: it.retainedUri }
    if (group?.category == CleanCategory.EXACT_DUPLICATES && file.uriString == retainedUri) {
      _uiState.update { it.copy(statusMessage = "At least one distinct copy must stay retained.") }
      return
    }
    _uiState.update { state ->
      val next = state.selectedUrisForCleanup.toMutableSet()
      if (!next.add(file.uriString)) next.remove(file.uriString)
      state.copy(selectedUrisForCleanup = next)
    }
  }

  fun toggleDirectFileSelection(file: ScannedFile) {
    if (DiskPrismAnalyzer.isProtected(file, _uiState.value.protectedFolders)) {
      _uiState.update { it.copy(statusMessage = "Protected folder item cannot be selected.") }
      return
    }
    val dupGroup = _uiState.value.scanResult?.findings?.firstOrNull { g ->
      g.category == CleanCategory.EXACT_DUPLICATES && g.items.any { it.canonicalId == file.canonicalId }
    }
    if (dupGroup != null) {
      val retained = _uiState.value.retainedOverrideByGroup[dupGroup.id] ?: dupGroup.retainedUri
      if (retained == file.uriString) {
        _uiState.update { it.copy(statusMessage = "Keep copy is pinned. Change keep copy inside Clean to select this file.") }
        return
      }
    }
    _uiState.update { state ->
      val next = state.selectedUrisForCleanup.toMutableSet()
      if (!next.add(file.uriString)) next.remove(file.uriString)
      state.copy(selectedUrisForCleanup = next)
    }
  }

  fun setRetainedCopy(groupId: String, uriString: String) {
    _uiState.update { state ->
      state.copy(
        retainedOverrideByGroup = state.retainedOverrideByGroup + (groupId to uriString),
        selectedUrisForCleanup = state.selectedUrisForCleanup - uriString
      )
    }
  }

  fun clearSelection() {
    _uiState.update { it.copy(selectedUrisForCleanup = emptySet(), previewCleanupEnabled = false) }
  }

  fun protectFolder(path: String) {
    viewModelScope.launch {
      repository.addProtectedFolder(path)
      _uiState.update { it.copy(statusMessage = "Protected folder: $path") }
    }
  }

  fun removeProtectedFolder(path: String) {
    viewModelScope.launch { repository.removeProtectedFolder(path) }
  }

  fun addExcludedExtension(ext: String) = repository.addExcludedExtension(ext)
  fun removeExcludedExtension(ext: String) = repository.removeExcludedExtension(ext)

  fun updateThemeMode(mode: ThemeMode) = repository.updateThemeMode(mode)
  fun resetAppearance() = repository.resetAppearance()
  fun updateReducedMotion(enabled: Boolean) = repository.updateReducedMotion(enabled)
  fun updateHapticsEnabled(enabled: Boolean) = repository.updateHapticsEnabled(enabled)
  fun updateHiddenPreviews(enabled: Boolean) = repository.updateHiddenPreviews(enabled)
  fun updateLargeFileThreshold(mb: Int) = repository.updateLargeFileThreshold(mb)
  fun updateOldFileAgeDays(days: Int) = repository.updateOldFileAgeDays(days)
  fun updateSimilarPhotos(enabled: Boolean) = repository.updateSimilarPhotosEnabled(enabled)
  fun updateFreeSpaceGoalGb(gb: Int) = repository.updateFreeSpaceGoalGb(gb)

  fun clearDiskPrismCache() {
    if (BuildConfig.READ_ONLY_REVIEW) {
      _uiState.update { it.copy(statusMessage = "Cache cleanup is disabled in the read-only review build.") }
      return
    }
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
          mapBreadcrumbIds = emptyList(),
          selectedUrisForCleanup = emptySet(),
          statusMessage = "Local index, snapshots, and history cleared."
        )
      }
    }
  }

  fun runSyntheticBenchmark() {
    if (_uiState.value.isBenchmarkRunning) return
    _uiState.update { it.copy(isBenchmarkRunning = true) }
    viewModelScope.launch(Dispatchers.Default) {
      val result = DiskPrismAnalyzer.runSyntheticBenchmark(100_000)
      _uiState.update { it.copy(benchmarkResult = result, isBenchmarkRunning = false) }
    }
  }

  fun initiateTrashForSelected() {
    if (BuildConfig.READ_ONLY_REVIEW) {
      _uiState.update {
        it.copy(
          showReviewSheet = false,
          statusMessage = "Read-only review build: Trash is disabled at the execution layer."
        )
      }
      return
    }
    if (_uiState.value.isActionInFlight) return
    val plan = _uiState.value.selectedReviewPlan ?: return
    val trashCandidates = plan.trashItems
    if (trashCandidates.isEmpty()) return
    val planId = UUID.randomUUID().toString()
    _uiState.update { it.copy(isActionInFlight = true) }
    viewModelScope.launch {
      try {
        val checked = cleanupExecutor.recheckPlanBeforeAction(
          plan.copy(items = trashCandidates),
          _uiState.value.protectedFolders
        )
        if (checked.validItems.isEmpty()) {
          _uiState.update {
            it.copy(
              showReviewSheet = false,
              isActionInFlight = false,
              statusMessage = "Skipped all selected items because files changed or access was revoked."
            )
          }
          return@launch
        }
        val pendingIntent = cleanupExecutor.prepareTrashRequestIntent(planId, checked.validItems)
        if (pendingIntent == null) {
          _uiState.update {
            it.copy(
              isActionInFlight = false,
              statusMessage = "System Trash request is unavailable for these items."
            )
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
      } catch (_: Exception) {
        _uiState.update {
          it.copy(
            isActionInFlight = false,
            statusMessage = "Could not prepare system Trash request."
          )
        }
      }
    }
  }

  fun onTrashPromptLaunched() {
    _uiState.update { it.copy(pendingTrashPrompt = null) }
  }

  fun onTrashPromptResult(approved: Boolean) {
    if (BuildConfig.READ_ONLY_REVIEW) {
      lastTrashPending = null
      _uiState.update { it.copy(isActionInFlight = false) }
      return
    }
    val pending = lastTrashPending ?: run {
      _uiState.update { it.copy(isActionInFlight = false) }
      return
    }
    lastTrashPending = null
    viewModelScope.launch {
      try {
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
            val prunedFiles = state.scanResult?.distinctFiles?.filterNot { it.uriString in removedUris }.orEmpty()
            state.copy(
              selectedUrisForCleanup = state.selectedUrisForCleanup - removedUris,
              previewCleanupEnabled = false,
              scanResult = state.scanResult?.copy(findings = prunedFindings.orEmpty(), distinctFiles = prunedFiles),
              activeTab = AppTab.HISTORY,
              historyView = HistoryView.RECEIPTS,
              isActionInFlight = false,
              statusMessage = "Moved ${pending.items.size} item(s) to Android Trash."
            )
          }
        } else {
          _uiState.update {
            it.copy(
              isActionInFlight = false,
              statusMessage = "Trash request cancelled. Nothing was changed."
            )
          }
        }
      } finally {
        _uiState.update { it.copy(isActionInFlight = false) }
      }
      refreshEnvironment()
    }
  }

  fun requestPermanentDeleteConfirmation() {
    if (BuildConfig.READ_ONLY_REVIEW) {
      _uiState.update {
        it.copy(
          showReviewSheet = false,
          statusMessage = "Read-only review build: permanent delete is disabled."
        )
      }
      return
    }
    val plan = _uiState.value.selectedReviewPlan ?: return
    if (plan.permanentOnlyItems.isEmpty()) return
    _uiState.update { it.copy(pendingPermanentDeleteItems = plan.permanentOnlyItems, showReviewSheet = false) }
  }

  fun dismissPermanentDeleteConfirmation() {
    _uiState.update { it.copy(pendingPermanentDeleteItems = emptyList()) }
  }

  fun confirmPermanentDeleteDocuments() {
    if (BuildConfig.READ_ONLY_REVIEW || _uiState.value.isActionInFlight) {
      _uiState.update { it.copy(pendingPermanentDeleteItems = emptyList()) }
      return
    }
    val items = _uiState.value.pendingPermanentDeleteItems
    if (items.isEmpty()) return
    val planId = UUID.randomUUID().toString()
    _uiState.update { it.copy(pendingPermanentDeleteItems = emptyList(), isActionInFlight = true) }
    viewModelScope.launch {
      try {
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
            historyView = HistoryView.RECEIPTS,
            isActionInFlight = false,
            statusMessage = if (deleted > 0) "Permanently deleted $deleted document(s)." else "Could not delete selected document(s)."
          )
        }
      } finally {
        _uiState.update { it.copy(isActionInFlight = false) }
      }
      refreshEnvironment()
    }
  }

  fun initiateRestore(entry: HistoryEntry) {
    if (BuildConfig.READ_ONLY_REVIEW) {
      _uiState.update { it.copy(statusMessage = "Read-only review build: restore is disabled.") }
      return
    }
    if (_uiState.value.isActionInFlight || entry.restorableUris.isEmpty()) return
    _uiState.update { it.copy(isActionInFlight = true) }
    viewModelScope.launch {
      val intent = cleanupExecutor.prepareRestoreRequestIntent(entry.restorableUris)
      if (intent == null) {
        _uiState.update {
          it.copy(
            isActionInFlight = false,
            statusMessage = "Restore unavailable for these items."
          )
        }
        return@launch
      }
      _uiState.update { it.copy(pendingRestoreIntent = intent) }
    }
  }

  fun onRestoreLaunched() {
    _uiState.update { it.copy(pendingRestoreIntent = null) }
  }

  fun onRestoreResult(approved: Boolean, count: Int) {
    if (BuildConfig.READ_ONLY_REVIEW) {
      _uiState.update { it.copy(isActionInFlight = false) }
      return
    }
    viewModelScope.launch {
      try {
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
      } finally {
        _uiState.update { it.copy(isActionInFlight = false) }
      }
      refreshEnvironment()
    }
  }
}
