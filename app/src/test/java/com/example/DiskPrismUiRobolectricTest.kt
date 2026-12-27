package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class DiskPrismUiRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun app_name_matches_diskprism() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("DiskPrism", context.getString(R.string.app_name))
  }

  @Test
  fun three_tabs_and_settings_gear_navigate_cleanly() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_overview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_clean").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_history").assertIsDisplayed()
    composeTestRule.onNodeWithTag("deep_scan_button").assertIsDisplayed()

    // Switch to Clean
    composeTestRule.onNodeWithTag("nav_tab_clean").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("clean_empty_scan_button").assertIsDisplayed()

    // Switch to History
    composeTestRule.onNodeWithTag("nav_tab_history").performClick()
    composeTestRule.waitForIdle()

    // Open Settings via gear icon and scroll to benchmark runner
    composeTestRule.onNodeWithTag("settings_gear_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("run_benchmark_button"))
    composeTestRule.onNodeWithTag("run_benchmark_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_back_button").performClick()
    composeTestRule.waitForIdle()
  }
}
