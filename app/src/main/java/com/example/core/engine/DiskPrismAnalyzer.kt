package com.example.core.engine

import com.example.core.model.AppSettings
import com.example.core.model.BenchmarkResult
import com.example.core.model.CleanCategory
import com.example.core.model.FindingGroup
import com.example.core.model.ScanResultSummary
import com.example.core.model.ScannedFile
import com.example.core.model.StorageBreakdown
import com.example.core.model.TreemapNode
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Pure deterministic grouping, single-count accounting, treemap builder, and synthetic
 * benchmark runner mirroring the portable Rust crate (`rust/diskprism_core`).
 */
object DiskPrismAnalyzer {

  /**
   * Deduplicates overlapping provider URIs by canonical physical identity.
   * Prefers MediaStore entries that support recoverable Trash over read-only/duplicate aliases.
   */
  fun deduplicateAliases(files: List<ScannedFile>): Pair<List<ScannedFile>, Int> {
    val chosen = LinkedHashMap<String, ScannedFile>(files.size)
    var aliasesRemoved = 0
    for (file in files) {
      val existing = chosen[file.canonicalId]
      if (existing == null) {
        chosen[file.canonicalId] = file
      } else {
        aliasesRemoved += 1
        // Prefer trash-supported MediaStore or writable entry as the canonical handle
        val replace = (!existing.supportsTrash && file.supportsTrash) ||
          (!existing.isWritable && file.isWritable && existing.supportsTrash == file.supportsTrash)
        if (replace) {
          chosen[file.canonicalId] = file
        }
      }
    }
    return chosen.values.toList() to aliasesRemoved
  }

  /**
   * Picks the best retained copy in an exact duplicate group:
   * 1. Any file inside a user-protected folder
   * 2. MediaStore / DCIM / Pictures original over Download/Messaging copy
   * 3. Oldest modification timestamp (likely original)
   */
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

  /**
   * Builds ranked findings with strict single-count accounting:
   * - For N distinct identical files of size S, potential duplicate savings = (N - 1) * S.
   * - Each physical item is counted at most once in confirmed duplicate savings.
   * - Exploratory review categories are tracked strictly separately from confirmed reclaimable bytes.
   */
  fun buildSummary(
    rawFiles: List<ScannedFile>,
    scopeLabel: String,
    skippedCount: Int,
    settings: AppSettings,
    appCacheBytes: Long,
    nowMs: Long = System.currentTimeMillis(),
    wasInterrupted: Boolean = false
  ): ScanResultSummary {
    val (uniqueFiles, aliasDeduplicatedCount) = deduplicateAliases(rawFiles)
    val findings = mutableListOf<FindingGroup>()
    val claimedAsDuplicateRemovable = mutableSetOf<String>()

    // 1. Exact duplicates (strictly: known size > 0, non-virtual, non-null BLAKE3, byte-verified)
    val eligibleForDup = uniqueFiles.filter {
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

    // 2. Large files & recordings (exploratory, never double-counted with confirmed dup savings)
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

    // 3. Old downloads, APKs & archives
    val ageCutoffMs = nowMs - TimeUnit.DAYS.toMillis(settings.oldFileAgeDays.toLong())
    val claimedExploratory = largeFiles.map { it.canonicalId }.toSet()
    val oldDownloadsAndPackages = uniqueFiles.filter {
      it.isSizeKnown &&
        it.sizeBytes > 0L &&
        it.canonicalId !in claimedAsDuplicateRemovable &&
        !isExcludedExtension(it, settings.excludedExtensions) &&
        it.lastModifiedMs in 1..ageCutoffMs &&
        (it.isDownload || it.isApk || it.isArchive)
    }.sortedByDescending { it.sizeBytes }

    val oldFilesBytes = oldDownloadsAndPackages
      .filter { it.canonicalId !in claimedExploratory }
      .sumOf { it.sizeBytes }

    if (oldDownloadsAndPackages.isNotEmpty()) {
      findings.add(
        FindingGroup(
          id = "old_downloads",
          category = CleanCategory.OLD_DOWNLOADS_AND_INSTALLERS,
          title = "${oldDownloadsAndPackages.size} older download, APK & archive item${if (oldDownloadsAndPackages.size == 1) "" else "s"}",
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

    // 5. Optional similar photos (perceptual hash, strictly separate from exact duplicates)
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
          val hashA = anchor.dHash!!
          val hashB = candidate.dHash!!
          if (anchor.blake3Hex != null && anchor.blake3Hex == candidate.blake3Hex) continue
          if (PerceptualHash.hammingDistance(hashA, hashB) <= 6) {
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
            reason = "Perceptual dHash distance ≤ 6. Visually similar images are NOT byte-identical — compare side by side before choosing.",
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
      scannedFileCount = uniqueFiles.size,
      totalAccessibleBytes = totalAccessibleBytes,
      skippedCount = skippedCount,
      aliasDeduplicatedCount = aliasDeduplicatedCount,
      confirmedDuplicateSavingsBytes = confirmedDuplicateBytes,
      findings = rankedFindings,
      breakdown = breakdown,
      rootTreemap = buildTreemap(uniqueFiles),
      wasInterrupted = wasInterrupted
    )
  }

  /**
   * Builds a hierarchical folder treemap from accessible scanned files.
   */
  fun buildTreemap(files: List<ScannedFile>): TreemapNode {
    val folderMap = LinkedHashMap<String, MutableList<ScannedFile>>()
    for (file in files) {
      if (!file.isSizeKnown || file.sizeBytes <= 0L) continue
      val key = file.relativeFolder.trim('/').ifEmpty { "Root" }
      folderMap.getOrPut(key) { mutableListOf() }.add(file)
    }

    val children = folderMap.entries.map { (folderPath, items) ->
      val leafNodes = items
        .sortedByDescending { it.sizeBytes }
        .take(40)
        .map { f ->
          TreemapNode(
            id = "f_${f.canonicalId}",
            name = f.displayName,
            path = "$folderPath/${f.displayName}",
            sizeBytes = f.sizeBytes,
            fileCount = 1,
            isDirectory = false
          )
        }
      TreemapNode(
        id = "d_$folderPath",
        name = folderPath.substringAfterLast('/'),
        path = folderPath,
        sizeBytes = items.sumOf { it.sizeBytes },
        fileCount = items.size,
        isDirectory = true,
        children = leafNodes
      )
    }.sortedByDescending { it.sizeBytes }

    return TreemapNode(
      id = "root",
      name = "Accessible storage",
      path = "/",
      sizeBytes = children.sumOf { it.sizeBytes },
      fileCount = files.size,
      isDirectory = true,
      children = children
    )
  }

  /**
   * Separate synthetic metadata benchmark (default 100,000 rows).
   * Reports real measured timing and heap delta — never invents numbers.
   */
  fun runSyntheticBenchmark(rowCount: Int = 100_000): BenchmarkResult {
    val runtime = Runtime.getRuntime()
    val heapBefore = (runtime.totalMemory() - runtime.freeMemory()) / 1024L
    val startNs = System.nanoTime()

    // Synthetic deterministic metadata rows (size + synthetic bucket hash)
    val sizeBuckets = HashMap<Long, MutableList<String>>(rowCount / 2)
    val folders = arrayOf("DCIM/Camera", "Download", "Documents", "Movies", "Pictures/Screenshots")
    for (i in 0 until rowCount) {
      val size = if (i % 10 == 0) {
        // Intentional duplicate size groups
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

    // Measure cancellation flag check latency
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
