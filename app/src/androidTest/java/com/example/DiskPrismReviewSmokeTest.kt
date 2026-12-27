package com.example

import android.os.Environment
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.core.engine.Blake3Hasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Strictly READ-ONLY emulator smoke test targeting `com.novarqsoft.diskprism.review`.
 * Refuses to silently pass against a mutation-enabled build.
 *
 * Host/CI execution against the staged review APK:
 *   Install DiskPrism-read-only-review.apk (never rebuilt under another key),
 *   verify external disposable fixtures exist before & after, and run this test class.
 */
@RunWith(AndroidJUnit4::class)
class DiskPrismReviewSmokeTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun review_apk_shows_read_only_banner_and_leaves_disposable_fixtures_unchanged() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    assertEquals(
      "Review smoke test must run against com.novarqsoft.diskprism.review",
      "com.novarqsoft.diskprism.review",
      context.packageName
    )
    assertTrue("BuildConfig.READ_ONLY_REVIEW must be true", BuildConfig.READ_ONLY_REVIEW)

    val fixtureHashesBefore = snapshotQaDirectoryHashes()

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("read_only_review_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_overview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_explore").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_clean").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_history").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("history_view_growth").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("history_view_timeline").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_gear_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("theme_swatch_oled").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("theme_swatch_porcelain").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_back_button").performClick()
    composeTestRule.waitForIdle()

    val fixtureHashesAfter = snapshotQaDirectoryHashes()
    assertEquals(
      "Read-only review navigation must never add, remove, or modify seeded fixtures",
      fixtureHashesBefore,
      fixtureHashesAfter
    )
  }

  private fun snapshotQaDirectoryHashes(): Map<String, String> {
    val root = File(
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
      "DiskPrismQA"
    )
    if (!root.exists() || !root.isDirectory) return emptyMap()
    return root.listFiles()
      ?.filter { it.isFile }
      ?.sortedBy { it.name }
      ?.associate { file ->
        val hasher = Blake3Hasher()
        file.inputStream().use { input ->
          val buf = ByteArray(64 * 1024)
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            hasher.update(buf, 0, n)
          }
        }
        file.name to hasher.digestHex()
      }
      .orEmpty()
  }
}
