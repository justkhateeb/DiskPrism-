package com.example

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.data.DiskPrismDatabase
import com.example.core.data.DiskPrismRepository
import com.example.core.data.PendingJournalEntity
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.engine.SquarifiedTreemap
import com.example.core.model.CleanCategory
import com.example.core.model.HistoryOutcome
import com.example.core.model.MediaTypeBucket
import com.example.core.model.ReviewItem
import com.example.core.model.ScannedFile
import com.example.core.platform.CleanupExecutor
import com.example.core.platform.VolumeInspector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
class DiskPrismQaSafetyTest {

  private lateinit var context: Context
  private lateinit var db: DiskPrismDatabase
  private lateinit var prefs: SharedPreferences
  private lateinit var repo: DiskPrismRepository
  private lateinit var volumes: VolumeInspector

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, DiskPrismDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    prefs = context.getSharedPreferences("diskprism_qa_test_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()
    repo = DiskPrismRepository(db.dao(), prefs)
    volumes = VolumeInspector(context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun read_only_executor_blocks_all_mutations_and_never_journals() = runBlocking {
    val executor = CleanupExecutor(context, repo, volumes, readOnlyMode = true)
    assertTrue(executor.isReadOnly)

    val dummy = ScannedFile(
      uriString = "content://media/external/video/media/101",
      canonicalId = "vol|movies|clip.mp4|41943040|1700000000",
      displayName = "clip.mp4",
      relativeFolder = "Movies",
      volumeKey = "external_primary",
      mimeType = "video/mp4",
      sizeBytes = 40L * 1024L * 1024L,
      isSizeKnown = true,
      lastModifiedMs = 1700000000_000L,
      providerAuthority = "media",
      isMediaStore = true,
      isWritable = true,
      supportsTrash = true,
      mediaTypeBucket = MediaTypeBucket.VIDEO
    )
    val item = ReviewItem(
      file = dummy,
      category = CleanCategory.EXACT_DUPLICATES,
      isTrashEligible = true,
      isPermanentDeleteEligible = false
    )

    assertNull(executor.prepareTrashRequestIntent("plan_ro_trash", listOf(item)))
    assertNull(executor.prepareRestoreRequestIntent(listOf(dummy.uriString)))
    assertEquals(0, executor.executePermanentDocumentDeletes("plan_ro_perm", listOf(item)))
    assertTrue("Read-only mode must never write pending journal rows", repo.getPendingSnapshot().isEmpty())
    assertTrue("Read-only mode must not fabricate history rows", repo.history.first().isEmpty())
  }

  @Test
  fun startup_reconciliation_clears_pending_journal_without_replay() = runBlocking {
    repo.journalPending(
      PendingJournalEntity(
        planId = "plan_interrupted_01",
        actionType = "TRASH",
        createdAtMs = 1700000000_000L,
        urisJoined = "content://media/external/images/media/77",
        reportedBytes = 12_345_678L,
        freeSpaceBeforeBytes = 100_000_000L,
        itemCount = 1
      )
    )
    val executor = CleanupExecutor(context, repo, volumes, readOnlyMode = true)
    executor.reconcilePendingJournalOnStartup()

    assertTrue("Interrupted pending entry must be cleared after reconcile", repo.getPendingSnapshot().isEmpty())
    val entries = repo.history.first()
    assertEquals(1, entries.size)
    assertEquals(HistoryOutcome.PENDING_RECONCILE, entries.first().outcome)
    assertTrue(entries.first().detail.contains("No request was replayed"))
  }

  @Test
  fun squarified_treemap_tiles_stay_inside_bounds_and_match_proportional_area() {
    val mb = 1024L * 1024L
    val files = listOf(
      ScannedFile("u1", "c1", "dup_a.mp4", "Movies", "v", "video/mp4", 40 * mb, true, 1L, providerAuthority = "m", isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = "aaa", isByteVerifiedDuplicate = true, mediaTypeBucket = MediaTypeBucket.VIDEO),
      ScannedFile("u2", "c2", "dup_b.mp4", "Downloads", "v", "video/mp4", 40 * mb, true, 2L, providerAuthority = "m", isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = "aaa", isByteVerifiedDuplicate = true, mediaTypeBucket = MediaTypeBucket.VIDEO),
      ScannedFile("u3", "c3", "dup_c.mp4", "DCIM", "v", "video/mp4", 40 * mb, true, 3L, providerAuthority = "m", isMediaStore = true, isWritable = true, supportsTrash = true, blake3Hex = "aaa", isByteVerifiedDuplicate = true, mediaTypeBucket = MediaTypeBucket.VIDEO),
      ScannedFile("u4", "c4", "big_unique.mp4", "Movies", "v", "video/mp4", 120 * mb, true, 4L, providerAuthority = "m", isMediaStore = true, isWritable = true, supportsTrash = true, mediaTypeBucket = MediaTypeBucket.VIDEO)
    )
    val root = DiskPrismAnalyzer.buildGroupedTreemap(files, com.example.core.model.MapGrouping.FOLDER)
    val rects = SquarifiedTreemap.layout(root.children, 360f, 250f, gutter = 2f)

    assertEquals(root.children.size, rects.size)
    rects.forEach { r ->
      assertTrue("x >= 0", r.x >= -0.01f)
      assertTrue("y >= 0", r.y >= -0.01f)
      assertTrue("right <= width", r.x + r.width <= 360.5f)
      assertTrue("bottom <= height", r.y + r.height <= 250.5f)
    }
    // Movies (160 MB) should have ~4x the area of Downloads (40 MB)
    val moviesArea = rects.first { it.node.name.contains("Movies") }.let { it.width * it.height }
    val dlArea = rects.first { it.node.name.contains("Downloads") }.let { it.width * it.height }
    assertTrue("Movies area ($moviesArea) should substantially exceed Downloads ($dlArea)", moviesArea > dlArea * 3.0f)
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi", fontScale = 2.0f)
class DiskPrismLargeFontRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun compact_360dp_at_200_percent_font_scale_renders_core_controls() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_overview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("deep_scan_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_gear_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_back_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_swatch_porcelain").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_swatch_midnight").performClick()
    composeTestRule.waitForIdle()
  }
}
