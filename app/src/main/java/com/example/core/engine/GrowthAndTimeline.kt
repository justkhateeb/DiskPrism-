package com.example.core.engine

import com.example.core.model.GrowthDeltaRow
import com.example.core.model.GrowthReport
import com.example.core.model.MediaTypeBucket
import com.example.core.model.ScannedFile
import com.example.core.model.ScanSnapshot
import com.example.core.model.TimelineMonthCell
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Compares two completed ScanSnapshots with strict scope-change safety:
 * - Removing access to a folder, revoking permission, or unplugging an SD card is
 *   flagged separately and NEVER counted as deletions or cleaned bytes.
 * - Offers a rough space forecast only when >= 4 comparable scans span >= 14 days
 *   with stable positive net growth.
 */
object GrowthAnalyzer {

  fun compareSnapshots(
    older: ScanSnapshot,
    newer: ScanSnapshot,
    allComparableScans: List<ScanSnapshot> = emptyList()
  ): GrowthReport {
    val scopeChanged = older.scopeSignature != newer.scopeSignature ||
      older.activeVolumeIds != newer.activeVolumeIds

    val rows = mutableListOf<GrowthDeltaRow>()
    val allBuckets = (older.bytesByBucket.keys + newer.bytesByBucket.keys).distinct()

    for (bucketKey in allBuckets) {
      val oldB = older.bytesByBucket[bucketKey] ?: 0L
      val newB = newer.bytesByBucket[bucketKey] ?: 0L
      val net = newB - oldB
      if (net == 0L) continue
      val label = MediaTypeBucket.entries.firstOrNull { it.name == bucketKey }?.label ?: bucketKey
      val removed = if (net < 0L && !scopeChanged) -net else 0L
      val added = if (net > 0L) net else 0L
      rows.add(
        GrowthDeltaRow(
          label = label,
          addedBytes = added,
          removedBytes = removed,
          netBytes = net,
          isScopeChangeWarning = scopeChanged && net < 0L,
          note = if (scopeChanged && net < 0L) {
            "Scope or volume changed — not counted as cleaned or deleted."
          } else ""
        )
      )
    }

    val sortedRows = rows.sortedByDescending { abs(it.netBytes) }
    val top = sortedRows.firstOrNull()
    val summary = when {
      scopeChanged -> "Scan scope or mounted volume changed between snapshots. Drops are excluded from deletion totals."
      top == null -> "No measurable byte change between these two scans."
      top.netBytes > 0L -> "${top.label} grew by ${ByteFormat.format(top.netBytes)} since the previous scan."
      else -> "${top.label} decreased by ${ByteFormat.format(-top.netBytes)} since the previous scan."
    }

    val forecast = computeForecast(allComparableScans.filter { it.scopeSignature == newer.scopeSignature })

    return GrowthReport(
      olderScanMs = older.timestampMs,
      newerScanMs = newer.timestampMs,
      summarySentence = summary,
      rows = sortedRows,
      scopeChanged = scopeChanged,
      scopeWarning = if (scopeChanged) {
        "Scope mismatch: \"${older.scopeLabel}\" vs \"${newer.scopeLabel}\". Missing folders are not treated as deleted files."
      } else null,
      forecastSentence = forecast
    )
  }

  private fun computeForecast(comparable: List<ScanSnapshot>): String? {
    if (comparable.size < 4) return null
    val ordered = comparable.sortedBy { it.timestampMs }
    val spanDays = TimeUnit.MILLISECONDS.toDays(ordered.last().timestampMs - ordered.first().timestampMs)
    if (spanDays < 14L) return null
    val growth = ordered.last().totalAccessibleBytes - ordered.first().totalAccessibleBytes
    if (growth <= 0L) return null
    // Verify monotonic/stable positive trend (at least 2/3 of steps positive)
    val steps = ordered.zipWithNext { a, b -> b.totalAccessibleBytes - a.totalAccessibleBytes }
    val positiveSteps = steps.count { it > 0L }
    if (positiveSteps * 3 < steps.size * 2) return null
    val bytesPerDay = growth / spanDays.coerceAtLeast(1L)
    val monthly = bytesPerDay * 30L
    return "Rough trend from ${ordered.size} comparable scans over ${spanDays}d: ~${ByteFormat.format(monthly)} / month growth."
  }
}

/**
 * Builds a month-by-month storage heatmap (with year switching + explicit Unknown date bucket).
 * Always labels whether dates are capture metadata or modification dates — never equates age with last use.
 */
object TimelineAnalyzer {

  private val MONTH_NAMES = arrayOf(
    "Unknown", "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
  )

  fun availableYears(files: List<ScannedFile>): List<Int> {
    val cal = Calendar.getInstance()
    val years = mutableSetOf<Int>()
    for (f in files) {
      if (f.lastModifiedMs > 0L) {
        cal.timeInMillis = f.lastModifiedMs
        years.add(cal.get(Calendar.YEAR))
      }
    }
    return years.sortedDescending()
  }

  fun buildYearGrid(files: List<ScannedFile>, year: Int): List<TimelineMonthCell> {
    val cal = Calendar.getInstance()
    val monthBuckets = Array(13) { mutableListOf<ScannedFile>() } // 0 = unknown, 1..12 = months

    for (f in files) {
      if (!f.isSizeKnown || f.sizeBytes <= 0L) continue
      if (f.lastModifiedMs <= 0L) {
        monthBuckets[0].add(f)
      } else {
        cal.timeInMillis = f.lastModifiedMs
        if (cal.get(Calendar.YEAR) == year) {
          val m = cal.get(Calendar.MONTH) + 1
          if (m in 1..12) monthBuckets[m].add(f)
        }
      }
    }

    val cells = (1..12).map { m ->
      val items = monthBuckets[m].sortedByDescending { it.sizeBytes }
      TimelineMonthCell(
        year = year,
        month = m,
        label = String.format(Locale.US, "%s %d", MONTH_NAMES[m], year),
        totalBytes = items.sumOf { it.sizeBytes },
        fileCount = items.size,
        usesCaptureDate = items.any { it.dateSourceLabel.equals("Captured", ignoreCase = true) },
        topFiles = items.take(20)
      )
    }

    val unknownItems = monthBuckets[0].sortedByDescending { it.sizeBytes }
    return if (unknownItems.isNotEmpty()) {
      cells + TimelineMonthCell(
        year = 0,
        month = 0,
        label = "Unknown dates",
        totalBytes = unknownItems.sumOf { it.sizeBytes },
        fileCount = unknownItems.size,
        usesCaptureDate = false,
        topFiles = unknownItems.take(20)
      )
    } else {
      cells
    }
  }
}
