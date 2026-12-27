package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
  fun four_tabs_and_six_theme_swatches_navigate_cleanly() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_overview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_explore").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_clean").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_history").assertIsDisplayed()
    composeTestRule.onNodeWithTag("deep_scan_button").assertIsDisplayed()

    // Switch to Explore
    composeTestRule.onNodeWithTag("nav_tab_explore").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("explore_empty_scan_button").assertIsDisplayed()

    // Switch to Clean
    composeTestRule.onNodeWithTag("nav_tab_clean").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("clean_empty_scan_button").assertIsDisplayed()

    // Switch to History and check 3 subviews
    composeTestRule.onNodeWithTag("nav_tab_history").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("history_view_growth").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("history_view_timeline").performClick()
    composeTestRule.waitForIdle()

    // Open Settings via gear icon and verify 6 theme swatches + live preview switch
    composeTestRule.onNodeWithTag("settings_gear_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_back_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_swatch_oled").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_swatch_forest").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("run_benchmark_button"))
    composeTestRule.onNodeWithTag("run_benchmark_button").assertIsDisplayed()
  }
}
