package com.example.core.model

import androidx.compose.runtime.Immutable

enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  OLED_DARK("OLED dark")
}

enum class AppTab(val route: String) {
  OVERVIEW("overview"),
  CLEAN("clean"),
  HISTORY("history")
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
  SIZE_DESC("Largest first"),
  SIZE_ASC("Smallest first"),
  NAME_ASC("Name A–Z"),
  MODIFIED_OLDEST("Oldest first")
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
  val providerAuthority: String,
  val isMediaStore: Boolean,
  val isWritable: Boolean,
  val supportsTrash: Boolean,
  val isVirtualOrRemote: Boolean = false,
  val blake3Hex: String? = null,
  val sampleSignature: String? = null,
  val dHash: Long? = null,
  val isByteVerifiedDuplicate: Boolean = false,
  val mediaTypeBucket: MediaTypeBucket = MediaTypeBucket.OTHER
) {
  val isVideo: Boolean get() = mimeType.startsWith("video/")
  val isImage: Boolean get() = mimeType.startsWith("image/")
  val isAudio: Boolean get() = mimeType.startsWith("audio/")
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
}

enum class MediaTypeBucket {
  IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE_APK, OTHER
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
data class AppSettings(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val reducedMotion: Boolean = false,
  val largeFileThresholdMb: Int = 100,
  val oldFileAgeDays: Int = 90,
  val enableSimilarPhotos: Boolean = true,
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
data class ScanResultSummary(
  val lastScanMs: Long,
  val scopeLabel: String,
  val scannedFileCount: Int,
  val totalAccessibleBytes: Long,
  val skippedCount: Int,
  val aliasDeduplicatedCount: Int,
  val confirmedDuplicateSavingsBytes: Long,
  val findings: List<FindingGroup>,
  val breakdown: StorageBreakdown,
  val rootTreemap: TreemapNode,
  val wasInterrupted: Boolean = false
)
