package com.nordinary.hush.ui.presets

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import com.nordinary.hush.R
import com.nordinary.hush.models.Preset
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.testing.FakePlayback
import com.nordinary.hush.testing.clearSettings
import com.nordinary.hush.testing.launchHome
import com.nordinary.hush.testing.string
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class PresetsTabTest {

  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1)
  val composeRule = createEmptyComposeRule()

  private val playback = FakePlayback()

  @BindValue
  @JvmField
  val controller = playback.controller

  @Inject
  lateinit var presetRepository: PresetRepository

  private val alpha = Preset("Alpha", sortedMapOf("noise.white" to 0.5F))
  private val beta = Preset("Beta", sortedMapOf("noise.pink" to 0.5F))

  @Before
  fun setUp() = runBlocking {
    clearSettings()
    hiltRule.inject()
    presetRepository.save(alpha)
    presetRepository.save(beta)
  }

  @After
  fun tearDown() = clearSettings()

  @Test
  fun tappingAPresetPlaysIt() {
    launchHome(HomeTab.PRESETS).use {
      composeRule.onNode(card("Alpha")).performClick()
      verify(timeout = 5000) { controller.playPreset(match { it.id == alpha.id }) }
    }
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun moveDownReordersThePresets() {
    launchHome(HomeTab.PRESETS).use {
      composeRule.onNode(card("Alpha")).performCustomAccessibilityActionWithLabel(string(R.string.move_down))
      composeRule.waitUntil(5000) { names() == listOf("Beta", "Alpha") }
    }
  }

  @Test
  fun savingAnEditedMixKeepsUnavailableSounds() {
    val gamma = Preset("Gamma", sortedMapOf("noise.white" to 0.5F, UNAVAILABLE to 0.7F))
    runBlocking { presetRepository.save(gamma) }
    launchHome(HomeTab.PRESETS).use {
      composeRule.onNodeWithContentDescription(string(R.string.preset_options, "Gamma")).performClick()
      composeRule.onNodeWithText(string(R.string.edit_mix)).performClick()
      composeRule.onNodeWithText(string(R.string.save_changes)).performClick()
      composeRule.waitUntil(5000) { soundsOf("Gamma") == setOf("noise.white", UNAVAILABLE) }
    }
  }

  private fun card(name: String) = hasText(name) and hasClickAction()

  private fun names() = runBlocking { presetRepository.listFlow().first().map { it.name } }

  private fun soundsOf(name: String) =
    runBlocking { presetRepository.listFlow().first().first { it.name == name }.soundStates.keys }

  private companion object {
    const val UNAVAILABLE = "pack.missing.sound"
  }
}
