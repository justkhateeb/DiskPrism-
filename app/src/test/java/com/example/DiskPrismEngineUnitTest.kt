package com.example

import com.example.core.engine.Blake3Hasher
import com.example.core.engine.ByteFormat
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.model.AppSettings
import com.example.core.model.CleanCategory
import com.example.core.model.ScannedFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiskPrismEngineUnitTest {

  private fun fakeFile(
    uri: String,
    canonicalId: String,
    name: String,
    folder: String = "DCIM/Camera",
    size: Long = 40_000_000L,
    known: Boolean = true,
    hash: String? = "abcd1234",
    verified: Boolean = true,
    supportsTrash: Boolean = true,
    lastModMs: Long = 1000L
  ) = ScannedFile(
    uriString = uri,
    canonicalId = canonicalId,
    displayName = name,
    relativeFolder = folder,
    volumeKey = "external_primary",
    mimeType = "video/mp4",
    sizeBytes = size,
    isSizeKnown = known,
    lastModifiedMs = lastModMs,
    providerAuthority = "media",
    isMediaStore = supportsTrash,
    isWritable = true,
    supportsTrash = supportsTrash,
    blake3Hex = hash,
    isByteVerifiedDuplicate = verified
  )

  @Test
  fun blake3_matches_official_vectors_and_incremental_streaming() {
    assertTrue("BLAKE3 self-test failed", Blake3Hasher.selfTest())
    assertEquals(Blake3Hasher.VECTOR_EMPTY_HEX, Blake3Hasher.hashHex(ByteArray(0)))
    assertEquals(Blake3Hasher.VECTOR_ABC_HEX, Blake3Hasher.hashHex("abc".toByteArray()))

    // Multi-chunk (> 1024 bytes) incremental vs single-shot equality
    val data = ByteArray(5000) { i -> (i * 31 and 0xFF).toByte() }
    val oneShot = Blake3Hasher.hashHex(data)
    val streaming = Blake3Hasher()
    var pos = 0
    while (pos < data.size) {
      val step = minOf(333, data.size - pos)
      streaming.update(data, pos, step)
      pos += step
    }
    assertEquals(oneShot, streaming.digestHex())
  }

  @Test
  fun three_identical_40mb_files_report_at_most_80mb_savings() {
    val files = listOf(
      fakeFile("content://ms/1", "id_1", "video.mp4", "DCIM/Camera", 40_000_000L, hash = "samehash"),
      fakeFile("content://ms/2", "id_2", "video_copy.mp4", "Download", 40_000_000L, hash = "samehash"),
      fakeFile("content://ms/3", "id_3", "video_wa.mp4", "WhatsApp/Video", 40_000_000L, hash = "samehash")
    )
    val summary = DiskPrismAnalyzer.buildSummary(files, "Test", 0, AppSettings(), 0L)
    assertEquals(80_000_000L, summary.confirmedDuplicateSavingsBytes)
    val dup = summary.findings.first { it.category == CleanCategory.EXACT_DUPLICATES }
    assertEquals(3, dup.items.size)
    // Original DCIM/Camera copy should be retained
    assertEquals("content://ms/1", dup.retainedUri)
  }

  @Test
  fun overlapping_provider_uri_alias_adds_zero_savings() {
    val files = listOf(
      fakeFile("content://media/external/video/10", "shared_canonical", "clip.mp4", "Movies", 40_000_000L, supportsTrash = true),
      fakeFile("content://com.android.externalstorage.documents/clip.mp4", "shared_canonical", "clip.mp4", "Movies", 40_000_000L, supportsTrash = false)
    )
    val summary = DiskPrismAnalyzer.buildSummary(files, "Overlap", 0, AppSettings(), 0L)
    assertEquals(0L, summary.confirmedDuplicateSavingsBytes)
    assertEquals(1, summary.aliasDeduplicatedCount)
    assertEquals(1, summary.scannedFileCount)
  }

  @Test
  fun identical_names_with_different_contents_are_not_duplicates() {
    val files = listOf(
      fakeFile("u1", "c1", "same_name.jpg", hash = "hash_a"),
      fakeFile("u2", "c2", "same_name.jpg", hash = "hash_b")
    )
    val summary = DiskPrismAnalyzer.buildSummary(files, "Test", 0, AppSettings(), 0L)
    assertEquals(0L, summary.confirmedDuplicateSavingsBytes)
    assertTrue(summary.findings.none { it.category == CleanCategory.EXACT_DUPLICATES })
  }

  @Test
  fun same_prefix_different_endings_fail_full_hash_and_are_not_duplicates() {
    val prefix = ByteArray(2048) { 0x42 }
    val endA = prefix.copyOf().also { it[2047] = 0x01 }
    val endB = prefix.copyOf().also { it[2047] = 0x02 }
    val hA = Blake3Hasher.hashHex(endA)
    val hB = Blake3Hasher.hashHex(endB)
    assertFalse("Hashes must differ for different tails", hA == hB)
  }

  @Test
  fun unknown_size_and_zero_byte_items_skipped_for_duplicates() {
    val files = listOf(
      fakeFile("u1", "c1", "empty1.bin", size = 0L, known = true, hash = Blake3Hasher.VECTOR_EMPTY_HEX),
      fakeFile("u2", "c2", "empty2.bin", size = 0L, known = true, hash = Blake3Hasher.VECTOR_EMPTY_HEX),
      fakeFile("u3", "c3", "unknown1.bin", size = 0L, known = false, hash = "h1"),
      fakeFile("u4", "c4", "unknown2.bin", size = 0L, known = false, hash = "h1")
    )
    val summary = DiskPrismAnalyzer.buildSummary(files, "Test", 0, AppSettings(), 0L)
    assertEquals(0L, summary.confirmedDuplicateSavingsBytes)
  }

  @Test
  fun files_over_4gb_format_and_group_correctly() {
    val fiveGb = 5_368_709_120L
    assertTrue(ByteFormat.format(fiveGb).contains("GB"))
    val files = listOf(
      fakeFile("u1", "c1", "raw1.mov", size = fiveGb, hash = "big5gb"),
      fakeFile("u2", "c2", "raw2.mov", size = fiveGb, hash = "big5gb")
    )
    val summary = DiskPrismAnalyzer.buildSummary(files, "4GB+", 0, AppSettings(), 0L)
    assertEquals(fiveGb, summary.confirmedDuplicateSavingsBytes)
  }

  @Test
  fun dynamic_trash_copy_matches_required_phrasing() {
    assertEquals(
      "Move 12 videos to trash? Space may stay occupied until trash is emptied.",
      ByteFormat.dynamicTrashPrompt(12, "videos")
    )
    assertEquals(
      "Move 1 video to trash? Space may stay occupied until trash is emptied.",
      ByteFormat.dynamicTrashPrompt(1, "videos")
    )
  }

  @Test
  fun protected_folder_is_always_preferred_as_retained_copy() {
    val protected = fakeFile("u_keep", "c1", "dup.mp4", folder = "Archives/Family", lastModMs = 99999L)
    val other = fakeFile("u_other", "c2", "dup.mp4", folder = "DCIM/Camera", lastModMs = 1L)
    val chosen = DiskPrismAnalyzer.pickRetainedCopy(listOf(other, protected), listOf("Archives/Family"))
    assertEquals("u_keep", chosen.uriString)
  }

  @Test
  fun synthetic_benchmark_100k_rows_executes_cleanly() {
    val res = DiskPrismAnalyzer.runSyntheticBenchmark(100_000)
    assertEquals(100_000, res.rowCount)
    assertTrue("Expected duplicate size groups in synthetic dataset", res.duplicateGroupsFound > 0)
    assertTrue("Expected non-negative elapsed time", res.elapsedMs >= 0L)
    assertTrue("Cancel latency should stay well under 1000ms", res.cancelLatencyMs < 1000L)
  }
}
