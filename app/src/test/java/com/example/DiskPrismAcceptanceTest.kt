package com.example

import com.example.core.engine.Blake3Hasher
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.engine.GrowthAnalyzer
import com.example.core.engine.LocalSearchParser
import com.example.core.engine.SquarifiedTreemap
import com.example.core.model.AppSettings
import com.example.core.model.MapGrouping
import com.example.core.model.MediaTypeBucket
import com.example.core.model.ScanSnapshot
import com.example.core.model.ScannedFile
import com.example.core.model.SearchChipKind
import com.example.ui.theme.ContrastUtils
import com.example.ui.theme.ForestPalette
import com.example.ui.theme.GraphitePalette
import com.example.ui.theme.MidnightPalette
import com.example.ui.theme.OledPalette
import com.example.ui.theme.PorcelainPalette
import com.example.ui.theme.SandPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class DiskPrismAcceptanceTest {

  private fun item(
    uri: String,
    id: String,
    name: String,
    folder: String,
    size: Long,
    hash: String? = null,
    verified: Boolean = false,
    modMs: Long = 1000L,
    bucket: MediaTypeBucket = MediaTypeBucket.VIDEO,
    mime: String = "video/mp4"
  ) = ScannedFile(
    uriString = uri,
    canonicalId = id,
    displayName = name,
    relativeFolder = folder,
    volumeKey = "external_primary",
    mimeType = mime,
    sizeBytes = size,
    isSizeKnown = true,
    lastModifiedMs = modMs,
    providerAuthority = "media",
    isMediaStore = true,
    isWritable = true,
    supportsTrash = true,
    blake3Hex = hash,
    isByteVerifiedDuplicate = verified,
    mediaTypeBucket = bucket
  )

  @Test
  fun acceptance_fixture_three_identical_40mb_plus_alias_and_shared_prefix() {
    val fortyMb = 40_000_000L
    val files = listOf(
      item("u1", "c1", "dup.mp4", "DCIM/Camera", fortyMb, hash = "h_dup", verified = true),
      item("u1_alias", "c1", "dup.mp4", "DCIM/Camera", fortyMb, hash = "h_dup", verified = true),
      item("u2", "c2", "dup_dl.mp4", "Download", fortyMb, hash = "h_dup", verified = true),
      item("u3", "c3", "dup_wa.mp4", "WhatsApp/Video", fortyMb, hash = "h_dup", verified = true),
      item("u4", "c4", "prefix_diff.mp4", "Download", fortyMb, hash = "h_diff", verified = false)
    )
    val summary = DiskPrismAnalyzer.buildSummary(files, "Acceptance", 0, AppSettings(), 0L)
    assertEquals(80_000_000L, summary.confirmedDuplicateSavingsBytes)
    assertEquals(1, summary.aliasDeduplicatedCount)
    assertEquals(4, summary.scannedFileCount)
    assertEquals(160_000_000L, summary.totalAccessibleBytes)
  }

  @Test
  fun acceptance_900mb_video_large_and_old_counts_once() {
    val now = 1_800_000_000_000L
    val oldMs = now - TimeUnit.DAYS.toMillis(120)
    val video900Mb = item(
      uri = "content://ms/900",
      id = "vid_900",
      name = "recording.mp4",
      folder = "Download",
      size = 900_000_000L,
      modMs = oldMs
    )
    val summary = DiskPrismAnalyzer.buildSummary(listOf(video900Mb), "Scope", 0, AppSettings(), 0L, nowMs = now)
    assertEquals(900_000_000L, summary.totalAccessibleBytes)
    assertEquals(900_000_000L, summary.breakdown.largeFilesBytes)
    assertEquals(0L, summary.breakdown.oldFilesBytes)
    val goal = DiskPrismAnalyzer.evaluateFreeSpaceGoal(summary, goalGb = 2)
    assertEquals(900_000_000L, goal.availableReviewBytes)
    assertFalse(goal.meetsGoal)
    assertTrue(goal.message.contains("900 MB"))
  }

  @Test
  fun acceptance_revoked_folder_access_never_counts_as_cleaned_in_growth() {
    val older = ScanSnapshot(
      id = "s1",
      timestampMs = 1_000L,
      scopeSignature = "ms:true,t:download",
      scopeLabel = "Media + Download",
      totalAccessibleBytes = 900_000_000L,
      fileCount = 1,
      bytesByBucket = mapOf(MediaTypeBucket.VIDEO.name to 900_000_000L),
      folderBytes = emptyMap(),
      activeVolumeIds = setOf("primary")
    )
    val newer = ScanSnapshot(
      id = "s2",
      timestampMs = 100_000L,
      scopeSignature = "ms:true",
      scopeLabel = "Media only",
      totalAccessibleBytes = 0L,
      fileCount = 0,
      bytesByBucket = emptyMap(),
      folderBytes = emptyMap(),
      activeVolumeIds = setOf("primary")
    )
    val report = GrowthAnalyzer.compareSnapshots(older, newer)
    assertTrue(report.scopeChanged)
    assertNotNull(report.scopeWarning)
    assertEquals(0L, report.rows.sumOf { it.removedBytes })
    assertTrue(report.rows.first().isScopeChangeWarning)
  }

  @Test
  fun acceptance_map_totals_equal_list_totals_across_all_groupings() {
    val files = (1..25).map { idx ->
      item(
        uri = "u_$idx",
        id = "c_$idx",
        name = "file_$idx.mp4",
        folder = if (idx % 3 == 0) "DCIM/Camera" else if (idx % 3 == 1) "Download" else "Movies/Exports",
        size = idx.toLong() * 10_000_000L,
        bucket = if (idx % 2 == 0) MediaTypeBucket.VIDEO else MediaTypeBucket.IMAGE
      )
    }
    val expectedTotal = files.sumOf { it.sizeBytes }
    for (grouping in MapGrouping.entries) {
      val root = DiskPrismAnalyzer.buildGroupedTreemap(files, grouping)
      assertEquals("Root total mismatch for $grouping", expectedTotal, root.sizeBytes)
      assertEquals("Children sum mismatch for $grouping", expectedTotal, root.children.sumOf { it.sizeBytes })
    }
    val rects = SquarifiedTreemap.layout(
      DiskPrismAnalyzer.buildGroupedTreemap(files, MapGrouping.FOLDER).children,
      360f,
      240f
    )
    assertTrue(rects.isNotEmpty())
    assertTrue(rects.all { it.width >= 0f && it.height >= 0f && it.x + it.width <= 361f && it.y + it.height <= 241f })
  }

  @Test
  fun local_search_grammar_parses_brief_examples() {
    val q1 = LocalSearchParser.parse("videos over 500 MB")
    assertTrue(q1.chips.any { it.kind == SearchChipKind.MEDIA_TYPE && it.valueText == MediaTypeBucket.VIDEO.name })
    assertTrue(q1.chips.any { it.kind == SearchChipKind.MIN_SIZE_BYTES && it.valueText == "500000000" })

    val q2 = LocalSearchParser.parse("screenshots older than 90 days")
    assertTrue(q2.chips.any { it.kind == SearchChipKind.SCREENSHOTS_ONLY })
    assertTrue(q2.chips.any { it.kind == SearchChipKind.MIN_AGE_DAYS && it.valueText == "90" })

    val q3 = LocalSearchParser.parse("duplicates in Downloads")
    assertTrue(q3.chips.any { it.kind == SearchChipKind.DUPLICATES_ONLY })
    assertTrue(q3.chips.any { it.kind == SearchChipKind.FOLDER_CONTAINS && it.valueText == "Downloads" })
  }

  @Test
  fun growth_forecast_suppressed_under_4_scans_and_emitted_when_stable() {
    val day = TimeUnit.DAYS.toMillis(1)
    val base = listOf(
      ScanSnapshot("1", 0 * day, "s", "S", 1_000_000_000L, 10, emptyMap(), emptyMap(), setOf("p")),
      ScanSnapshot("2", 5 * day, "s", "S", 1_200_000_000L, 11, emptyMap(), emptyMap(), setOf("p")),
      ScanSnapshot("3", 10 * day, "s", "S", 1_400_000_000L, 12, emptyMap(), emptyMap(), setOf("p"))
    )
    assertNull(GrowthAnalyzer.compareSnapshots(base[1], base[2], base).forecastSentence)

    val fourScans = base + ScanSnapshot("4", 20 * day, "s", "S", 1_800_000_000L, 14, emptyMap(), emptyMap(), setOf("p"))
    val report = GrowthAnalyzer.compareSnapshots(fourScans[2], fourScans[3], fourScans)
    assertNotNull(report.forecastSentence)
  }

  @Test
  fun all_six_themes_meet_wcag_contrast_ratios() {
    val palettes = listOf(
      "Porcelain" to PorcelainPalette,
      "Graphite" to GraphitePalette,
      "OLED" to OledPalette,
      "Forest" to ForestPalette,
      "Midnight" to MidnightPalette,
      "Sand" to SandPalette
    )
    for ((name, p) in palettes) {
      val textCanvas = ContrastUtils.contrastRatio(p.text, p.canvas)
      val textSurface = ContrastUtils.contrastRatio(p.text, p.surface)
      val onAccent = ContrastUtils.contrastRatio(p.onAccent, p.accent)
      val accentSurface = ContrastUtils.contrastRatio(p.accent, p.surface)
      assertTrue("$name text/canvas $textCanvas < 4.5", textCanvas >= 4.5)
      assertTrue("$name text/surface $textSurface < 4.5", textSurface >= 4.5)
      assertTrue("$name onAccent/accent $onAccent < 4.5", onAccent >= 4.5)
      assertTrue("$name accent/surface $accentSurface < 3.0", accentSurface >= 3.0)
    }
  }

  @Test
  fun blake3_vectors_remain_verified() {
    assertTrue(Blake3Hasher.selfTest())
  }
}
