package com.example.core.engine

import com.example.core.model.AppSettings
import com.example.core.model.BenchmarkResult
import com.example.core.model.CleanCategory
import com.example.core.model.FindingGroup
import com.example.core.model.FreeSpaceGoalSummary
import com.example.core.model.MapGrouping
import com.example.core.model.MediaTypeBucket
import com.example.core.model.ScanMode
import com.example.core.model.ScanResultSummary
import com.example.core.model.ScanSnapshot
import com.example.core.model.ScannedFile
import com.example.core.model.StorageBreakdown
import com.example.core.model.TreemapNode
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Pure deterministic grouping, single-count accounting, treemap builder (Folder/Type/Age with Other rollup),
 * free-space goal ranking, and synthetic benchmark runner.
 */
object DiskPrismAnalyzer {

  fun deduplicateAliases(files: List<ScannedFile>): Pair<List<ScannedFile>, Int> {
    val chosen = LinkedHashMap<String, ScannedFile>(files.size)
    var aliasesRemoved = 0
    for (file in files) {
      val existing = chosen[file.canonicalId]
      if (existing == null) {
        chosen[file.canonicalId] = file
      } else {
        aliasesRemoved += 1
        val replace = (!existing.supportsTrash && file.supportsTrash) ||
          (!existing.isWritable && file.isWritable && existing.supportsTrash == file.supportsTrash)
        if (replace) {
          chosen[file.canonicalId] = file
        }
      }
    }
    return chosen.values.toList() to aliasesRemoved
  }

  fun pickRetainedCopy(
    items: List<ScannedFile>,
    protectedFolders: List<String>
  ): ScannedFile {
    return items.sortedWith(
      compareByDescending<ScannedFile> { isProtected(it, protectedFolders) }
        .thenByDescending { it.relativeFolder.contains("DCIM", ignoreCase = true) || it.relativeFolder.contains("Camera", ignoreCase = true) }
        .thenByDescending { !it.isDownload && !it.isMessagingMedia }
        .thenBy { if (it.lastModifiedMs > 0L) it.lastModifiedMs else Long.MAX_VALUE }
        .thenBy { it.uriString }
    ).first()
  }

  fun isProtected(file: ScannedFile, protectedFolders: List<String>): Boolean {
    if (protectedFolders.isEmpty()) return false
    val path = "${file.volumeKey}/${file.relativeFolder}".lowercase()
    return protectedFolders.any { folder ->
      val needle = folder.trim().lowercase()
      needle.isNotEmpty() && (
        path.startsWith(needle) ||
          file.uriString.lowercase().startsWith(needle) ||
          file.relativeFolder.lowercase().contains(needle)
        )
    }
  }

  fun isExcludedExtension(file: ScannedFile, excludedExtensions: List<String>): Boolean {
    if (excludedExtensions.isEmpty()) return false
    val lower = file.displayName.lowercase()
    return excludedExtensions.any { ext ->
      val clean = ext.trim().lowercase().removePrefix(".")
      clean.isNotEmpty() && lower.endsWith(".$clean")
    }
  }

  fun buildSummary(
    rawFiles: List<ScannedFile>,
    scopeLabel: String,
    skippedCount: Int,
    settings: AppSettings,
    appCacheBytes: Long,
    nowMs: Long = System.currentTimeMillis(),
    wasInterrupted: Boolean = false,
    scanMode: ScanMode = ScanMode.DEEP,
    scopeSignature: String = scopeLabel
  ): ScanResultSummary {
    val (deduped, aliasDeduplicatedCount) = deduplicateAliases(rawFiles)
    val dupSizeLookup = HashMap<String, Int>()
    val findings = mutableListOf<FindingGroup>()
    val claimedAsDuplicateRemovable = mutableSetOf<String>()

    // 1. Exact duplicates (Deep/Custom with full-stream BLAKE3 + byte compare)
    val eligibleForDup = deduped.filter {
      it.isSizeKnown &&
        it.sizeBytes > 0L &&
        !it.isVirtualOrRemote &&
        it.blake3Hex != null &&
        it.isByteVerifiedDuplicate &&
        !isExcludedExtension(it, settings.excludedExtensions)
    }

    var confirmedDuplicateBytes = 0L
    eligibleForDup
      .groupBy { it.sizeBytes to it.blake3Hex!! }
      .values
      .filter { it.size >= 2 }
      .sortedByDescending { group -> group.first().sizeBytes * (group.size - 1) }
      .forEachIndexed { idx, group ->
        val retained = pickRetainedCopy(group, settings.protectedFolders)
        val distinctSavings = group.first().sizeBytes * (group.size - 1)
        confirmedDuplicateBytes += distinctSavings
        group.forEach { dupSizeLookup[it.canonicalId] = group.size }
        group.filter { it.canonicalId != retained.canonicalId }
          .forEach { claimedAsDuplicateRemovable.add(it.canonicalId) }

        val anyProtected = group.any { isProtected(it, settings.protectedFolders) }
        findings.add(
          FindingGroup(
            id = "dup_${group.first().blake3Hex!!.take(12)}_$idx",
            category = CleanCategory.EXACT_DUPLICATES,
            title = "${group.size} identical copies · ${group.first().displayName}",
            reason = "Matched exact size (${ByteFormat.format(group.first().sizeBytes)}), full-stream BLAKE3 hash, and byte-for-byte check against retained copy.",
            items = group.sortedBy { if (it.canonicalId == retained.canonicalId) 0 else 1 },
            retainedUri = retained.uriString,
            potentialSavingsBytes = distinctSavings,
            warningNote = if (anyProtected) {
              "Protected copy retained. Removing another copy may still break a folder reference."
            } else {
              "Removing a copy can break a folder or album reference. One distinct copy is always kept."
            },
            hashPreview = group.first().blake3Hex?.take(16)
          )
        )
      }

    // Annotate distinctFiles with their exact duplicate group size for List sorting & search
    val uniqueFiles = deduped.map { f ->
      val gSize = dupSizeLookup[f.canonicalId] ?: 1
      if (gSize > 1) f.copy(duplicateGroupSize = gSize) else f
    }

    // 2. Large files & recordings (single-counted across exploratory categories)
    val largeThresholdBytes = settings.largeFileThresholdMb.toLong() * 1_000_000L
    val largeFiles = uniqueFiles.filter {
      it.isSizeKnown &&
        it.sizeBytes >= largeThresholdBytes &&
        it.canonicalId !in claimedAsDuplicateRemovable &&
        !isExcludedExtension(it, settings.excludedExtensions)
    }.sortedByDescending { it.sizeBytes }

    val largeFilesBytes = largeFiles.sumOf { it.sizeBytes }
    if (largeFiles.isNotEmpty()) {
      findings.add(
        FindingGroup(
          id = "large_files",
          category = CleanCategory.LARGE_FILES,
          title = "${largeFiles.size} large file${if (largeFiles.size == 1) "" else "s"} (≥ ${settings.largeFileThresholdMb} MB)",
          reason = "At or above your ${settings.largeFileThresholdMb} MB threshold. Review videos, recordings, and downloads manually.",
          items = largeFiles,
          potentialSavingsBytes = 0L,
          exploratoryBytes = largeFilesBytes
        )
      )
    }

    // 3. Old downloads, APKs, archives & PDFs (items already counted in largeFiles are NOT double-counted in breakdown)
    val ageCutoffMs = nowMs - TimeUnit.DAYS.toMillis(settings.oldFileAgeDays.toLong())
    val claimedExploratory = largeFiles.map { it.canonicalId }.toSet()
    val oldDownloadsAndPackages = uniqueFiles.filter {
      it.isSizeKnown &&
        it.sizeBytes > 0L &&
        it.canonicalId !in claimedAsDuplicateRemovable &&
        !isExcludedExtension(it, settings.excludedExtensions) &&
        it.lastModifiedMs in 1..ageCutoffMs &&
        (it.isDownload || it.isApk || it.isArchive || it.isPdf)
    }.sortedByDescending { it.sizeBytes }

    val oldFilesBytes = oldDownloadsAndPackages
      .filter { it.canonicalId !in claimedExploratory }
      .sumOf { it.sizeBytes }

    if (oldDownloadsAndPackages.isNotEmpty()) {
      findings.add(
        FindingGroup(
          id = "old_downloads",
          category = CleanCategory.OLD_DOWNLOADS_AND_INSTALLERS,
          title = "${oldDownloadsAndPackages.size} older download, APK, PDF & archive item${if (oldDownloadsAndPackages.size == 1) "" else "s"}",
          reason = "Older than ${settings.oldFileAgeDays} days. Age and extension are review signals only — backups and installers are never assumed obsolete.",
          items = oldDownloadsAndPackages,
          potentialSavingsBytes = 0L,
          exploratoryBytes = oldDownloadsAndPackages.sumOf { it.sizeBytes }
        )
      )
    }

    // 4. Screenshots & accessible messaging media
    val screenshotsAndMessaging = uniqueFiles.filter {
      it.isSizeKnown &&
        it.sizeBytes > 0L &&
        it.canonicalId !in claimedAsDuplicateRemovable &&
        !isExcludedExtension(it, settings.excludedExtensions) &&
        it.lastModifiedMs in 1..ageCutoffMs &&
        (it.isScreenshot || it.isMessagingMedia)
    }.sortedByDescending { it.sizeBytes }

    val claimedAfterOld = claimedExploratory + oldDownloadsAndPackages.map { it.canonicalId }
    val screenshotsBytes = screenshotsAndMessaging
      .filter { it.canonicalId !in claimedAfterOld }
      .sumOf { it.sizeBytes }

    if (screenshotsAndMessaging.isNotEmpty()) {
      findings.add(
        FindingGroup(
          id = "screenshots_messaging",
          category = CleanCategory.SCREENSHOTS_AND_MESSAGING,
          title = "${screenshotsAndMessaging.size} older screenshot & messaging item${if (screenshotsAndMessaging.size == 1) "" else "s"}",
          reason = "Older than ${settings.oldFileAgeDays} days in accessible Screenshots or messaging folders.",
          items = screenshotsAndMessaging,
          potentialSavingsBytes = 0L,
          exploratoryBytes = screenshotsAndMessaging.sumOf { it.sizeBytes }
        )
      )
    }

    // 5. Optional similar photos (perceptual dHash, separate from exact duplicates)
    var similarPhotoBytes = 0L
    if (settings.enableSimilarPhotos) {
      val photosWithHash = uniqueFiles.filter {
        it.isImage &&
          it.dHash != null &&
          it.isSizeKnown &&
          it.sizeBytes > 0L &&
          it.canonicalId !in claimedAsDuplicateRemovable &&
          !isExcludedExtension(it, settings.excludedExtensions)
      }
      val visited = mutableSetOf<String>()
      val similarGroups = mutableListOf<List<ScannedFile>>()
      for (i in photosWithHash.indices) {
        val anchor = photosWithHash[i]
        if (anchor.canonicalId in visited) continue
        val cluster = mutableListOf(anchor)
        for (j in i + 1 until photosWithHash.size) {
          val candidate = photosWithHash[j]
          if (candidate.canonicalId in visited) continue
          if (anchor.blake3Hex != null && anchor.blake3Hex == candidate.blake3Hex) continue
          if (PerceptualHash.hammingDistance(anchor.dHash!!, candidate.dHash!!) <= 6) {
            cluster.add(candidate)
          }
        }
        if (cluster.size >= 2) {
          cluster.forEach { visited.add(it.canonicalId) }
          similarGroups.add(cluster)
        }
      }
      similarGroups.forEachIndexed { idx, cluster ->
        val clusterExploratory = cluster.sortedByDescending { it.sizeBytes }.drop(1).sumOf { it.sizeBytes }
        similarPhotoBytes += clusterExploratory
        findings.add(
          FindingGroup(
            id = "similar_$idx",
            category = CleanCategory.SIMILAR_PHOTOS,
            title = "${cluster.size} visually similar photos",
            reason = "Perceptual dHash distance ≤ 6. Visually similar images are NOT exact duplicates — compare side by side before choosing.",
            items = cluster,
            potentialSavingsBytes = 0L,
            exploratoryBytes = clusterExploratory,
            warningNote = "Never auto-selected. Keep the sharpest or preferred shot."
          )
        )
      }
    }

    // 6. DiskPrism regenerable cache (explicit consent only)
    if (appCacheBytes > 0L) {
      findings.add(
        FindingGroup(
          id = "diskprism_cache",
          category = CleanCategory.APP_CACHE,
          title = "DiskPrism regenerable cache",
          reason = "Temporary thumbnails and working files owned solely by DiskPrism. Safe to regenerate later.",
          items = emptyList(),
          potentialSavingsBytes = appCacheBytes,
          exploratoryBytes = 0L
        )
      )
    }

    val totalAccessibleBytes = uniqueFiles.filter { it.isSizeKnown && it.sizeBytes > 0L }.sumOf { it.sizeBytes }
    val accountedOther = (totalAccessibleBytes - confirmedDuplicateBytes - largeFilesBytes - oldFilesBytes - screenshotsBytes)
      .coerceAtLeast(0L)

    val breakdown = StorageBreakdown(
      accessibleTotalBytes = totalAccessibleBytes,
      confirmedDuplicateBytes = confirmedDuplicateBytes,
      largeFilesBytes = largeFilesBytes,
      oldFilesBytes = oldFilesBytes,
      screenshotsMessagingBytes = screenshotsBytes,
      similarPhotosBytes = similarPhotoBytes,
      otherAccessibleBytes = accountedOther,
      distinctItemCount = uniqueFiles.size,
      aliasDeduplicatedCount = aliasDeduplicatedCount
    )

    val rankedFindings = findings.sortedWith(
      compareByDescending<FindingGroup> { it.category.isConfirmedSavings }
        .thenByDescending { max(it.potentialSavingsBytes, it.exploratoryBytes) }
    )

    return ScanResultSummary(
      lastScanMs = nowMs,
      scopeLabel = scopeLabel,
      scopeSignature = scopeSignature,
      scanMode = scanMode,
      scannedFileCount = uniqueFiles.size,
      totalAccessibleBytes = totalAccessibleBytes,
      skippedCount = skippedCount,
      aliasDeduplicatedCount = aliasDeduplicatedCount,
      confirmedDuplicateSavingsBytes = confirmedDuplicateBytes,
      distinctFiles = uniqueFiles,
      findings = rankedFindings,
      breakdown = breakdown,
      rootTreemap = buildGroupedTreemap(uniqueFiles, MapGrouping.FOLDER, nowMs),
      wasInterrupted = wasInterrupted
    )
  }

  /**
   * Builds a hierarchical treemap grouped by Folder, Type, or Age.
   * Small files beyond top N are rolled up into an expandable "Other" group so map totals
   * ALWAYS match list totals exactly at every level.
   */
  fun buildGroupedTreemap(
    files: List<ScannedFile>,
    grouping: MapGrouping,
    nowMs: Long = System.currentTimeMillis()
  ): TreemapNode {
    val sized = files.filter { it.isSizeKnown && it.sizeBytes > 0L }
    if (sized.isEmpty()) {
      return TreemapNode(
        id = "root",
        name = "Scanned files",
        path = "/",
        sizeBytes = 0L,
        fileCount = 0,
        isDirectory = true
      )
    }

    val grouped: Map<String, List<ScannedFile>> = when (grouping) {
      MapGrouping.FOLDER -> sized.groupBy { it.relativeFolder.trim('/').ifEmpty { "Root" } }
      MapGrouping.TYPE -> sized.groupBy { it.mediaTypeBucket.label }
      MapGrouping.AGE -> sized.groupBy { ageBucketLabel(it.lastModifiedMs, nowMs) }
    }

    val allGroupNodes = grouped.entries.map { (groupKey, items) ->
      val sorted = items.sortedByDescending { it.sizeBytes }
      val topLeaves = sorted.take(16).map { f ->
        TreemapNode(
          id = "f_${f.canonicalId}",
          name = f.displayName,
          path = "${f.relativeFolder}/${f.displayName}",
          sizeBytes = f.sizeBytes,
          fileCount = 1,
          isDirectory = false,
          bucket = f.mediaTypeBucket,
          sampleUri = f.uriString
        )
      }
      val tail = sorted.drop(16)
      val childNodes = if (tail.isNotEmpty()) {
        val otherNode = TreemapNode(
          id = "other_${groupKey.hashCode()}",
          name = "Other (${tail.size} files)",
          path = "$groupKey/Other",
          sizeBytes = tail.sumOf { it.sizeBytes },
          fileCount = tail.size,
          isDirectory = true,
          bucket = dominantBucket(tail),
          isOtherRollup = true,
          children = tail.map { f ->
            TreemapNode(
              id = "f_${f.canonicalId}",
              name = f.displayName,
              path = "${f.relativeFolder}/${f.displayName}",
              sizeBytes = f.sizeBytes,
              fileCount = 1,
              isDirectory = false,
              bucket = f.mediaTypeBucket,
              sampleUri = f.uriString
            )
          }
        )
        topLeaves + otherNode
      } else {
        topLeaves
      }

      TreemapNode(
        id = "g_${grouping.name}_$groupKey",
        name = if (grouping == MapGrouping.FOLDER) groupKey.substringAfterLast('/') else groupKey,
        path = groupKey,
        sizeBytes = items.sumOf { it.sizeBytes },
        fileCount = items.size,
        isDirectory = true,
        bucket = dominantBucket(items),
        children = childNodes
      )
    }.sortedByDescending { it.sizeBytes }

    val topGroups = allGroupNodes.take(9)
    val overflowGroups = allGroupNodes.drop(9)
    val rootChildren = if (overflowGroups.isNotEmpty()) {
      topGroups + TreemapNode(
        id = "root_other",
        name = "Other (${overflowGroups.sumOf { it.fileCount }} files)",
        path = "Other",
        sizeBytes = overflowGroups.sumOf { it.sizeBytes },
        fileCount = overflowGroups.sumOf { it.fileCount },
        isDirectory = true,
        bucket = MediaTypeBucket.OTHER,
        isOtherRollup = true,
        children = overflowGroups
      )
    } else {
      topGroups
    }

    return TreemapNode(
      id = "root",
      name = "Scanned files",
      path = "/",
      sizeBytes = rootChildren.sumOf { it.sizeBytes },
      fileCount = sized.size,
      isDirectory = true,
      children = rootChildren
    )
  }

  private fun dominantBucket(items: List<ScannedFile>): MediaTypeBucket =
    items.groupBy { it.mediaTypeBucket }
      .maxByOrNull { (_, list) -> list.sumOf { it.sizeBytes } }
      ?.key ?: MediaTypeBucket.OTHER

  private fun ageBucketLabel(lastModifiedMs: Long, nowMs: Long): String {
    if (lastModifiedMs <= 0L) return "Unknown date"
    val days = TimeUnit.MILLISECONDS.toDays((nowMs - lastModifiedMs).coerceAtLeast(0L))
    return when {
      days <= 30 -> "Last 30 days"
      days <= 90 -> "31–90 days"
      days <= 365 -> "3–12 months"
      else -> "Over 1 year"
    }
  }

  /**
   * Ranks review opportunities against an optional free-space goal (e.g., 5 GB)
   * without auto-selecting anything.
   */
  fun evaluateFreeSpaceGoal(summary: ScanResultSummary, goalGb: Int): FreeSpaceGoalSummary {
    val goalBytes = goalGb.coerceAtLeast(1).toLong() * 1_000_000_000L
    val seenCanonical = mutableSetOf<String>()
    var availableReviewBytes = 0L

    for (group in summary.findings) {
      if (group.category == CleanCategory.APP_CACHE) {
        availableReviewBytes += group.potentialSavingsBytes
        continue
      }
      if (group.category == CleanCategory.EXACT_DUPLICATES) {
        for (item in group.items) {
          if (item.uriString != group.retainedUri && seenCanonical.add(item.canonicalId)) {
            availableReviewBytes += item.sizeBytes
          }
        }
      } else {
        for (item in group.items) {
          if (seenCanonical.add(item.canonicalId)) {
            availableReviewBytes += item.sizeBytes
          }
        }
      }
    }

    val meets = availableReviewBytes >= goalBytes
    val ranked = summary.findings
      .filter { it.potentialSavingsBytes > 0L || it.exploratoryBytes > 0L }
      .sortedByDescending { max(it.potentialSavingsBytes, it.exploratoryBytes) }

    val msg = if (meets) {
      "Goal of ${goalGb} GB is reachable across ${ranked.size} reviewable group(s). Nothing is selected automatically."
    } else {
      "Goal is ${goalGb} GB, but only ${ByteFormat.format(availableReviewBytes)} is available in accessible reviewable items."
    }

    return FreeSpaceGoalSummary(
      goalBytes = goalBytes,
      availableReviewBytes = availableReviewBytes,
      confirmedDuplicateBytes = summary.confirmedDuplicateSavingsBytes,
      meetsGoal = meets,
      message = msg,
      rankedSuggestions = ranked
    )
  }

  fun toSnapshot(summary: ScanResultSummary, volumeIds: Set<String>): ScanSnapshot {
    val byBucket = summary.distinctFiles
      .filter { it.isSizeKnown && it.sizeBytes > 0L }
      .groupBy { it.mediaTypeBucket.name }
      .mapValues { (_, list) -> list.sumOf { it.sizeBytes } }
    val byFolder = summary.distinctFiles
      .filter { it.isSizeKnown && it.sizeBytes > 0L }
      .groupBy { it.relativeFolder.trim('/').ifEmpty { "Root" } }
      .mapValues { (_, list) -> list.sumOf { it.sizeBytes } }
    return ScanSnapshot(
      id = "snap_${summary.lastScanMs}",
      timestampMs = summary.lastScanMs,
      scopeSignature = summary.scopeSignature,
      scopeLabel = summary.scopeLabel,
      totalAccessibleBytes = summary.totalAccessibleBytes,
      fileCount = summary.scannedFileCount,
      bytesByBucket = byBucket,
      folderBytes = byFolder,
      activeVolumeIds = volumeIds
    )
  }

  fun largestFindingSentence(summary: ScanResultSummary): String {
    val topDup = summary.findings.firstOrNull { it.category == CleanCategory.EXACT_DUPLICATES }
    if (topDup != null) {
      return "Largest verified saving: ${ByteFormat.format(summary.confirmedDuplicateSavingsBytes)} in exact duplicates."
    }
    val topFolder = summary.rootTreemap.children.firstOrNull()
    return if (topFolder != null) {
      "Largest accessible region: ${topFolder.name} (${ByteFormat.format(topFolder.sizeBytes)} across ${topFolder.fileCount} files)."
    } else {
      "No accessible files found in the selected scope."
    }
  }

  fun runSyntheticBenchmark(rowCount: Int = 100_000): BenchmarkResult {
    val runtime = Runtime.getRuntime()
    val heapBefore = (runtime.totalMemory() - runtime.freeMemory()) / 1024L
    val startNs = System.nanoTime()

    val sizeBuckets = HashMap<Long, MutableList<String>>(rowCount / 2)
    val folders = arrayOf("DCIM/Camera", "Download", "Documents", "Movies", "Pictures/Screenshots")
    for (i in 0 until rowCount) {
      val size = if (i % 10 == 0) {
        ((i % 500) + 1).toLong() * 4_096L
      } else {
        (i.toLong() + 1L) * 1_024L
      }
      val folder = folders[i % folders.size]
      sizeBuckets.getOrPut(size) { ArrayList(2) }.add("$folder/item_$i.bin")
    }
    var dupGroups = 0
    for (bucket in sizeBuckets.values) {
      if (bucket.size >= 2) dupGroups += 1
    }

    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
    val heapAfter = (runtime.totalMemory() - runtime.freeMemory()) / 1024L

    val cancelStartNs = System.nanoTime()
    val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
    for (i in 0 until 1_000) {
      if (i == 0) cancelled.set(true)
      if (cancelled.get()) break
    }
    val cancelLatencyMs = ((System.nanoTime() - cancelStartNs) / 1_000_000L).coerceAtLeast(0L)

    return BenchmarkResult(
      datasetLabel = "Synthetic metadata rows (no disk I/O)",
      rowCount = rowCount,
      duplicateGroupsFound = dupGroups,
      elapsedMs = elapsedMs,
      cancelLatencyMs = cancelLatencyMs,
      peakHeapDeltaKb = (heapAfter - heapBefore).coerceAtLeast(0L),
      timestampMs = System.currentTimeMillis()
    )
  }
}
