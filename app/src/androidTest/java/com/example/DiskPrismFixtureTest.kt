package com.example

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.core.data.DiskPrismDatabase
import com.example.core.data.DiskPrismRepository
import com.example.core.engine.Blake3Hasher
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.model.AppSettings
import com.example.core.model.MapGrouping
import com.example.core.model.MediaTypeBucket
import com.example.core.model.ScanMode
import com.example.core.model.ScannedFile
import com.example.core.platform.CleanupExecutor
import com.example.core.platform.StoragePermissions
import com.example.core.platform.StorageScanner
import com.example.core.platform.VolumeInspector
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.OutputStream

/**
 * Device/Emulator instrumentation QA suite using ONLY disposable MediaStore fixtures
 * created under Pictures/DiskPrismQA and Downloads/DiskPrismQA.
 *
 * Host execution (API 30, 33, 34+ emulators):
 *   ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.DiskPrismFixtureTest
 */
@RunWith(AndroidJUnit4::class)
class DiskPrismFixtureTest {

  private val createdUris = mutableListOf<Uri>()
  private val context: Context
    get() = InstrumentationRegistry.getInstrumentation().targetContext

  @After
  fun cleanupDisposableFixtures() {
    val resolver = context.contentResolver
    for (uri in createdUris) {
      runCatching { resolver.delete(uri, null, null) }
    }
    createdUris.clear()
  }

  @Test
  fun read_only_review_guard_is_enforced_at_execution_layer() = runBlocking {
    val db = DiskPrismDatabase.getInstance(context)
    val prefs = context.getSharedPreferences("dp_it_prefs", Context.MODE_PRIVATE)
    val repo = DiskPrismRepository(db.dao(), prefs)
    val executor = CleanupExecutor(context, repo, VolumeInspector(context), readOnlyMode = true)
    assertNull(executor.prepareTrashRequestIntent("it_ro", emptyList()))
    assertNull(executor.prepareRestoreRequestIntent(emptyList()))
    assertEquals(0, executor.executePermanentDocumentDeletes("it_ro_perm", emptyList()))
  }

  @Test
  fun disposable_fixture_blake3_and_accounting_invariants_hold() = runBlocking {
    val fortyMb = 40L * 1024L * 1024L
    val oneMb = 1024 * 1024
    val patternA = ByteArray(oneMb) { i -> (i % 251).toByte() }
    val tailDiff = ByteArray(oneMb) { i -> (if (i == oneMb - 1) 0x7F else (i % 251)).toByte() }

    val uri1 = writeDisposableDownload("dp_qa_dup_a.bin", patternA, repeats = 40)
    val uri2 = writeDisposableDownload("dp_qa_dup_b.bin", patternA, repeats = 40)
    val uri3 = writeDisposableDownload("dp_qa_dup_c.bin", patternA, repeats = 40)
    val uriPrefix = writeDisposableDownload("dp_qa_prefix_diff.bin", patternA, repeats = 39, lastChunk = tailDiff)

    val h1 = hashUri(uri1)
    val h2 = hashUri(uri2)
    val h3 = hashUri(uri3)
    val hDiff = hashUri(uriPrefix)

    assertEquals(h1, h2)
    assertEquals(h1, h3)
    assertTrue("Same-prefix file with differing last byte must have distinct BLAKE3", h1 != hDiff)

    // Verify 3x40 MB + alias => 80 MB confirmed savings and exact map/list parity
    val files = listOf(
      ScannedFile(uri1.toString(), "c1", "dp_qa_dup_a.bin", "Downloads/DiskPrismQA", "external_primary", "application/octet-stream", fortyMb, true, 1700000000_000L, providerAuthority = MediaStore.AUTHORITY, isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = h1, isByteVerifiedDuplicate = true, mediaTypeBucket = MediaTypeBucket.OTHER),
      ScannedFile(uri1.toString(), "c1", "dp_qa_dup_a.bin", "Downloads/DiskPrismQA", "external_primary", "application/octet-stream", fortyMb, true, 1700000000_000L, providerAuthority = MediaStore.AUTHORITY, isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = h1, isByteVerifiedDuplicate = true, mediaTypeBucket = MediaTypeBucket.OTHER),
      ScannedFile(uri2.toString(), "c2", "dp_qa_dup_b.bin", "Downloads/DiskPrismQA", "external_primary", "application/octet-stream", fortyMb, true, 1700000001_000L, providerAuthority = MediaStore.AUTHORITY, isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = h2, isByteVerifiedDuplicate = true, mediaTypeBucket = MediaTypeBucket.OTHER),
      ScannedFile(uri3.toString(), "c3", "dp_qa_dup_c.bin", "Downloads/DiskPrismQA", "external_primary", "application/octet-stream", fortyMb, true, 1700000002_000L, providerAuthority = MediaStore.AUTHORITY, isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = h3, isByteVerifiedDuplicate = true, mediaTypeBucket = MediaTypeBucket.OTHER),
      ScannedFile(uriPrefix.toString(), "c4", "dp_qa_prefix_diff.bin", "Downloads/DiskPrismQA", "external_primary", "application/octet-stream", fortyMb, true, 1700000003_000L, providerAuthority = MediaStore.AUTHORITY, isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = hDiff, isByteVerifiedDuplicate = false, mediaTypeBucket = MediaTypeBucket.OTHER)
    )
    val summary = DiskPrismAnalyzer.buildSummary(
      rawFiles = files,
      scopeLabel = "DiskPrismQA",
      skippedCount = 0,
      settings = AppSettings(),
      appCacheBytes = 0L,
      scanMode = ScanMode.DEEP,
      scopeSignature = "it_qa"
    )
    assertEquals(80L * 1024L * 1024L, summary.confirmedDuplicateSavingsBytes)
    assertEquals(1, summary.aliasDeduplicatedCount)
    MapGrouping.entries.forEach { g ->
      val root = DiskPrismAnalyzer.buildGroupedTreemap(summary.distinctFiles, g)
      assertEquals(summary.totalAccessibleBytes, root.sizeBytes)
    }

    // Read-only scan must leave fixture hashes intact
    val perm = StoragePermissions.queryState(context)
    val db = DiskPrismDatabase.getInstance(context)
    val repo = DiskPrismRepository(db.dao(), context.getSharedPreferences("dp_it_prefs", Context.MODE_PRIVATE))
    val scanner = StorageScanner(context, repo, VolumeInspector(context))
    scanner.runScan(perm, includeMediaStore = false, safTreeUris = emptyList(), safFileUris = listOf(uri1, uri2, uri3, uriPrefix), settings = AppSettings(), scanMode = ScanMode.DEEP) {}
    assertEquals(h1, hashUri(uri1))
    assertEquals(h2, hashUri(uri2))
    assertEquals(h3, hashUri(uri3))
    assertEquals(hDiff, hashUri(uriPrefix))
  }

  private fun writeDisposableDownload(
    name: String,
    chunk: ByteArray,
    repeats: Int,
    lastChunk: ByteArray? = null
  ): Uri {
    val values = ContentValues().apply {
      put(MediaStore.Downloads.DISPLAY_NAME, name)
      put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DiskPrismQA")
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
    }
    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
      ?: error("Could not insert disposable MediaStore fixture: $name")
    createdUris.add(uri)
    context.contentResolver.openOutputStream(uri)?.use { out: OutputStream ->
      repeat(repeats) { out.write(chunk) }
      if (lastChunk != null) out.write(lastChunk)
    } ?: error("Could not open OutputStream for $uri")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      values.clear()
      values.put(MediaStore.Downloads.IS_PENDING, 0)
      context.contentResolver.update(uri, values, null, null)
    }
    return uri
  }

  private fun hashUri(uri: Uri): String {
    val hasher = Blake3Hasher()
    val buf = ByteArray(64 * 1024)
    context.contentResolver.openInputStream(uri)?.use { input ->
      while (true) {
        val n = input.read(buf)
        if (n <= 0) break
        hasher.update(buf, 0, n)
      }
    } ?: error("Could not read $uri")
    return hasher.digestHex()
  }
}
