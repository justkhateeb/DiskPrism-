package com.example.core.model

import androidx.compose.runtime.Immutable

enum class ThemeMode(
  val label: String,
  val isSystem: Boolean = false
) {
  SYSTEM("Follow system", isSystem = true),
  PORCELAIN("Porcelain"),
  GRAPHITE("Graphite"),
  OLED("OLED"),
  FOREST("Forest"),
  MIDNIGHT("Midnight"),
  SAND("Sand")
}

enum class AppTab(val route: String) {
  OVERVIEW("overview"),
  EXPLORE("explore"),
  CLEAN("clean"),
  HISTORY("history")
}

enum class ExploreView(val label: String) {
  MAP("Map"),
  RINGS("Rings"),
  LIST("List")
}

enum class HistoryView(val label: String) {
  RECEIPTS("Receipts"),
  GROWTH("Growth"),
  TIMELINE("Timeline")
}

enum class MapGrouping(val label: String) {
  FOLDER("Folder"),
  TYPE("Type"),
  AGE("Age")
}

enum class ScanMode(val label: String, val subtitle: String) {
  QUICK("Quick scan", "Metadata only — fast size, age, and folder indexing"),
  DEEP("Deep scan", "Full-stream BLAKE3 & byte-for-byte duplicate verification"),
  CUSTOM("Custom scan", "Choose specific folders, categories, and thresholds")
}

enum class ScanScopeType(val label: String) {
  MEDIA_STORE("Accessible media"),
  SAF_TREE("Selected folder"),
  SAF_FILES("Selected files"),
  COMBINED("Combined scope")
}

enum class ScanStage(val label: String) {
  IDLE("Idle"),
  ENUMERATING("Listing accessible files"),
  DEDUPLICATING_ALIASES("Resolving provider aliases"),
  SIZE_GROUPING("Grouping candidates by size"),
  SAMPLE_FILTERING("Sampling candidate headers & tails"),
  HASHING_BLAKE3("Streaming full BLAKE3 hashes"),
  SIMILAR_PHOTOS("Computing perceptual image hashes"),
  RANKING("Ranking reclaimable findings"),
  PAUSED("Paused"),
  COMPLETED("Scan complete"),
  CANCELLED("Scan cancelled"),
  FAILED("Scan interrupted")
}

enum class CleanCategory(
  val title: String,
  val isConfirmedSavings: Boolean,
  val description: String
) {
  EXACT_DUPLICATES(
    title = "Exact duplicates",
    isConfirmedSavings = true,
    description = "Verified by identical size, full-stream BLAKE3 hash, and byte-for-byte comparison against a retained copy."
  ),
  LARGE_FILES(
    title = "Large files & recordings",
    isConfirmedSavings = false,
    description = "Exploratory review signal for files at or above your configured size threshold."
  ),
  OLD_DOWNLOADS_AND_INSTALLERS(
    title = "Old downloads, APKs & archives",
    isConfirmedSavings = false,
    description = "Age and file type are review signals only. DiskPrism never assumes a backup or installer is obsolete."
  ),
  SCREENSHOTS_AND_MESSAGING(
    title = "Screenshots & messaging media",
    isConfirmedSavings = false,
    description = "Older screenshots and accessible messaging media gathered for manual review."
  ),
  SIMILAR_PHOTOS(
    title = "Similar photos",
    isConfirmedSavings = false,
    description = "Perceptual hash matches kept strictly separate from exact duplicates. Never auto-selected."
  ),
  APP_CACHE(
    title = "DiskPrism cache",
    isConfirmedSavings = false,
    description = "Only DiskPrism's own regenerable thumbnail and temporary cache files."
  )
}

enum class SortOption(val label: String) {
  SIZE_DESC("Size"),
  NAME_ASC("Name"),
  MODIFIED_OLDEST("Date"),
  DUPLICATE_COUNT("Duplicates")
}

@Immutable
data class VolumeInfo(
  val id: String,
  val label: String,
  val isPrimary: Boolean,
  val isRemovable: Boolean,
  val totalBytes: Long,
  val freeBytes: Long,
  val usedBytes: Long,
  val isLowStorage: Boolean
) {
  val usedFraction: Float
    get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class ScannedFile(
  val uriString: String,
  val canonicalId: String,
  val displayName: String,
  val relativeFolder: String,
  val volumeKey: String,
  val mimeType: String,
  val sizeBytes: Long,
  val isSizeKnown: Boolean,
  val lastModifiedMs: Long,
  val durationMs: Long = 0L,
  val widthPx: Int = 0,
  val heightPx: Int = 0,
  val providerAuthority: String,
  val isMediaStore: Boolean,
  val isWritable: Boolean,
  val supportsTrash: Boolean,
  val isVirtualOrRemote: Boolean = false,
  val blake3Hex: String? = null,
  val sampleSignature: String? = null,
  val dHash: Long? = null,
  val isByteVerifiedDuplicate: Boolean = false,
  val mediaTypeBucket: MediaTypeBucket = MediaTypeBucket.OTHER,
  val duplicateGroupSize: Int = 1,
  val dateSourceLabel: String = "Modified"
) {
  val isVideo: Boolean get() = mimeType.startsWith("video/")
  val isImage: Boolean get() = mimeType.startsWith("image/")
  val isAudio: Boolean get() = mimeType.startsWith("audio/")
  val isPdf: Boolean get() = displayName.endsWith(".pdf", ignoreCase = true) || mimeType == "application/pdf"
  val isApk: Boolean get() = displayName.endsWith(".apk", ignoreCase = true) ||
    mimeType == "application/vnd.android.package-archive"
  val isArchive: Boolean get() {
    val lower = displayName.lowercase()
    return lower.endsWith(".zip") || lower.endsWith(".tar") || lower.endsWith(".gz") ||
      lower.endsWith(".7z") || lower.endsWith(".rar") || lower.endsWith(".xz")
  }
  val isScreenshot: Boolean get() = relativeFolder.contains("screenshot", ignoreCase = true) ||
    displayName.contains("screenshot", ignoreCase = true)
  val isMessagingMedia: Boolean get() {
    val f = relativeFolder.lowercase()
    return f.contains("whatsapp") || f.contains("telegram") || f.contains("signal") || f.contains("messages")
  }
  val isDownload: Boolean get() = relativeFolder.contains("download", ignoreCase = true)
  val bytesPerMinute: Long get() = if (durationMs >= 1_000L && sizeBytes > 0L) {
    (sizeBytes * 60_000L) / durationMs
  } else 0L
  val resolutionLabel: String get() = if (widthPx > 0 && heightPx > 0) "${widthPx}×${heightPx}" else ""
}

enum class MediaTypeBucket(val label: String) {
  IMAGE("Photos"),
  VIDEO("Videos"),
  AUDIO("Audio"),
  DOCUMENT("Documents"),
  ARCHIVE_APK("APKs & archives"),
  OTHER("Other")
}

@Immutable
data class SkippedItem(
  val name: String,
  val reason: String
)

@Immutable
data class ScanProgress(
  val isActive: Boolean = false,
  val isPaused: Boolean = false,
  val scanMode: ScanMode = ScanMode.DEEP,
  val scopeLabel: String = "No scope selected",
  val stage: ScanStage = ScanStage.IDLE,
  val filesExamined: Int = 0,
  val totalFilesEstimate: Int? = null,
  val bytesRead: Long = 0L,
  val totalBytesEstimate: Long? = null,
  val skippedCount: Int = 0,
  val skippedSample: List<SkippedItem> = emptyList(),
  val activeReaders: Int = 2,
  val thermalThrottled: Boolean = false,
  val completedStages: List<String> = emptyList(),
  val elapsedMs: Long = 0L,
  val errorMessage: String? = null,
  val partialResultsReady: Boolean = false
)

@Immutable
data class FindingGroup(
  val id: String,
  val category: CleanCategory,
  val title: String,
  val reason: String,
  val items: List<ScannedFile>,
  val retainedUri: String? = null,
  val potentialSavingsBytes: Long,
  val exploratoryBytes: Long = 0L,
  val warningNote: String? = null,
  val hashPreview: String? = null
)

@Immutable
data class StorageBreakdown(
  val accessibleTotalBytes: Long = 0L,
  val confirmedDuplicateBytes: Long = 0L,
  val largeFilesBytes: Long = 0L,
  val oldFilesBytes: Long = 0L,
  val screenshotsMessagingBytes: Long = 0L,
  val similarPhotosBytes: Long = 0L,
  val otherAccessibleBytes: Long = 0L,
  val distinctItemCount: Int = 0,
  val aliasDeduplicatedCount: Int = 0
)

@Immutable
data class TreemapNode(
  val id: String,
  val name: String,
  val path: String,
  val sizeBytes: Long,
  val fileCount: Int,
  val isDirectory: Boolean,
  val bucket: MediaTypeBucket = MediaTypeBucket.OTHER,
  val isOtherRollup: Boolean = false,
  val sampleUri: String? = null,
  val children: List<TreemapNode> = emptyList()
)

@Immutable
data class ReviewItem(
  val file: ScannedFile,
  val category: CleanCategory,
  val isTrashEligible: Boolean,
  val isPermanentDeleteEligible: Boolean,
  val retainedCopyUri: String? = null
)

@Immutable
data class ReviewPlan(
  val id: String,
  val createdAtMs: Long,
  val items: List<ReviewItem>
) {
  val distinctItemCount: Int get() = items.map { it.file.canonicalId }.toSet().size
  val totalBytes: Long get() = items.distinctBy { it.file.canonicalId }.sumOf { it.file.sizeBytes }
  val trashItems: List<ReviewItem> get() = items.filter { it.isTrashEligible }
  val permanentOnlyItems: List<ReviewItem> get() = items.filter { !it.isTrashEligible && it.isPermanentDeleteEligible }
  val reviewOnlyItems: List<ReviewItem> get() = items.filter { !it.isTrashEligible && !it.isPermanentDeleteEligible }
  val potentialEventualSavingsBytes: Long get() = totalBytes
  val expectedImmediateFreeBytes: Long get() = permanentOnlyItems.distinctBy { it.file.canonicalId }.sumOf { it.file.sizeBytes }
}

enum class HistoryOutcome(val label: String) {
  TRASHED("Moved to trash"),
  PERMANENTLY_DELETED("Permanently deleted"),
  RESTORED("Restored"),
  CACHE_CLEARED("Cache cleared"),
  CANCELLED("Cancelled"),
  SKIPPED("Skipped (changed)"),
  FAILED("Failed"),
  PENDING_RECONCILE("Pending reconciliation")
}

@Immutable
data class HistoryEntry(
  val id: Long = 0,
  val planId: String,
  val timestampMs: Long,
  val outcome: HistoryOutcome,
  val itemCount: Int,
  val reportedBytes: Long,
  val observedFreeDeltaBytes: Long?,
  val summary: String,
  val detail: String,
  val restorableUris: List<String> = emptyList()
)

enum class MediaAccessLevel(val label: String) {
  NONE("No media access granted"),
  PARTIAL_SELECTED("Partial photo/video access"),
  GRANTED_FULL_MEDIA("Media library access granted")
}

@Immutable
data class PermissionState(
  val mediaAccess: MediaAccessLevel = MediaAccessLevel.NONE,
  val hasImagesAccess: Boolean = false,
  val hasVideoAccess: Boolean = false,
  val hasAudioAccess: Boolean = false,
  val isApi34Partial: Boolean = false,
  val persistedFolderUris: List<String> = emptyList(),
  val sdkInt: Int = 30
)

@Immutable
data class SavedReviewRule(
  val id: String,
  val title: String,
  val queryText: String,
  val minSizeMb: Int = 0,
  val minAgeDays: Int = 0,
  val cadenceLabel: String = "Monthly review"
)

@Immutable
data class AppSettings(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val reducedMotion: Boolean = false,
  val hapticsEnabled: Boolean = true,
  val hiddenPreviews: Boolean = false,
  val largeFileThresholdMb: Int = 100,
  val oldFileAgeDays: Int = 90,
  val enableSimilarPhotos: Boolean = true,
  val freeSpaceGoalGb: Int = 5,
  val protectedFolders: List<String> = emptyList(),
  val excludedExtensions: List<String> = emptyList()
)

@Immutable
data class BenchmarkResult(
  val datasetLabel: String,
  val rowCount: Int,
  val duplicateGroupsFound: Int,
  val elapsedMs: Long,
  val cancelLatencyMs: Long,
  val peakHeapDeltaKb: Long,
  val timestampMs: Long
)

@Immutable
data class EngineBackendInfo(
  val activeEngine: String,
  val blake3SelfTestPassed: Boolean,
  val rustJniLoaded: Boolean,
  val rustBridgeNote: String
)

@Immutable
data class ScanSnapshot(
  val id: String,
  val timestampMs: Long,
  val scopeSignature: String,
  val scopeLabel: String,
  val totalAccessibleBytes: Long,
  val fileCount: Int,
  val bytesByBucket: Map<String, Long>,
  val folderBytes: Map<String, Long>,
  val activeVolumeIds: Set<String>
)

@Immutable
data class GrowthDeltaRow(
  val label: String,
  val addedBytes: Long,
  val removedBytes: Long,
  val netBytes: Long,
  val isScopeChangeWarning: Boolean = false,
  val note: String = ""
)

@Immutable
data class GrowthReport(
  val olderScanMs: Long,
  val newerScanMs: Long,
  val summarySentence: String,
  val rows: List<GrowthDeltaRow>,
  val scopeChanged: Boolean,
  val scopeWarning: String? = null,
  val forecastSentence: String? = null
)

@Immutable
data class TimelineMonthCell(
  val year: Int,
  val month: Int, // 1..12, or 0 for Unknown dates
  val label: String,
  val totalBytes: Long,
  val fileCount: Int,
  val usesCaptureDate: Boolean,
  val topFiles: List<ScannedFile>
)

@Immutable
data class SearchFilterChip(
  val id: String,
  val label: String,
  val kind: SearchChipKind,
  val valueText: String
)

enum class SearchChipKind {
  MEDIA_TYPE,
  MIN_SIZE_BYTES,
  MIN_AGE_DAYS,
  DUPLICATES_ONLY,
  FOLDER_CONTAINS,
  SCREENSHOTS_ONLY,
  KEYWORD
}

@Immutable
data class ParsedSearchQuery(
  val rawQuery: String,
  val chips: List<SearchFilterChip>,
  val unrecognizedTokens: List<String> = emptyList()
)

@Immutable
data class FreeSpaceGoalSummary(
  val goalBytes: Long,
  val availableReviewBytes: Long,
  val confirmedDuplicateBytes: Long,
  val meetsGoal: Boolean,
  val message: String,
  val rankedSuggestions: List<FindingGroup>
)

@Immutable
data class ScanResultSummary(
  val lastScanMs: Long,
  val scopeLabel: String,
  val scopeSignature: String = scopeLabel,
  val scanMode: ScanMode = ScanMode.DEEP,
  val scannedFileCount: Int,
  val totalAccessibleBytes: Long,
  val skippedCount: Int,
  val aliasDeduplicatedCount: Int,
  val confirmedDuplicateSavingsBytes: Long,
  val distinctFiles: List<ScannedFile> = emptyList(),
  val findings: List<FindingGroup>,
  val breakdown: StorageBreakdown,
  val rootTreemap: TreemapNode,
  val wasInterrupted: Boolean = false
)
