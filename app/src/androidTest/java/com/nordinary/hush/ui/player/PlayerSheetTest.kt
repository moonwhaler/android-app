package com.nordinary.hush.ui.player

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nordinary.hush.R
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.testing.FakePlayback
import com.nordinary.hush.testing.clearSettings
import com.nordinary.hush.testing.launchHome
import com.nordinary.hush.testing.string
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class PlayerSheetTest {

  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1)
  val composeRule = createEmptyComposeRule()

  private val playback = FakePlayback()

  @BindValue
  @JvmField
  val controller = playback.controller

  @Before
  fun setUp() {
    clearSettings()
    playback.play(WHITE_NOISE)
  }

  @After
  fun tearDown() = clearSettings()

  @Test
  fun timerChipSchedulesTheStop() {
    launchHome(HomeTab.SOUNDS).use {
      openSheet()
      composeRule.onNodeWithText(string(R.string.minutes_short, 30)).performClick()
      verify(timeout = 5000) { controller.scheduleStop(30 * 60_000L) }
    }
  }

  @Test
  fun removeButtonStopsTheSound() {
    launchHome(HomeTab.SOUNDS).use {
      openSheet()
      composeRule
        .onNodeWithContentDescription(string(R.string.remove_sound, string(R.string.sound_noise_white)))
        .performClick()
      verify(timeout = 5000) { controller.stopSound(WHITE_NOISE) }
    }
  }

  @Test
  fun infoButtonShowsTheDescription() {
    launchHome(HomeTab.SOUNDS).use {
      openSheet()
      composeRule
        .onNodeWithContentDescription(string(R.string.sound_info, string(R.string.sound_noise_white)))
        .performClick()
      composeRule.onNodeWithText(string(R.string.sound_noise_white_description)).assertExists()
    }
  }

  @Test
  fun slidersAreLabelled() {
    launchHome(HomeTab.SOUNDS).use {
      openSheet()
      val sliders = composeRule
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        .fetchSemanticsNodes()
      assertTrue(sliders.isNotEmpty())
      sliders.forEach { assertTrue(it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().isNotEmpty()) }
    }
  }

  @Test
  fun moonSceneShowsTheMixAndPausesIt() {
    launchHome(HomeTab.SOUNDS).use {
      openSheet()
      val inScene = hasAnyAncestor(hasTestTag(PLAYER_SCENE_TAG))
      composeRule.onNode(hasText(string(R.string.unsaved_preset)) and inScene).assertExists()
      composeRule.onNode(hasContentDescription(string(R.string.pause)) and inScene).performClick()
      verify(timeout = 5000) { controller.pause() }
    }
  }

  private fun openSheet() {
    composeRule.onNodeWithText(string(R.string.unsaved_preset)).performClick()
    composeRule.onNodeWithText(string(R.string.sleep_timer)).assertExists()
  }

  private companion object {
    const val WHITE_NOISE = "noise.white"
  }
}
