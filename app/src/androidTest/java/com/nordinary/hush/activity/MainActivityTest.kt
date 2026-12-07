package com.nordinary.hush.activity

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario.launch
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.R
import com.nordinary.hush.models.Preset
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.service.SoundPlaybackService
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class MainActivityTest {

  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1)
  val composeRule = createEmptyComposeRule()

  @BindValue
  internal lateinit var mockPresetRepository: PresetRepository

  @BindValue
  internal lateinit var playbackServiceControllerMock: SoundPlaybackService.Controller

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Before
  fun setUp() {
    mockPresetRepository = mockk(relaxed = true)
    playbackServiceControllerMock = mockk(relaxed = true)
  }

  @Test
  fun tabIntent() {
    launch<MainActivity>(MainActivity.intent(context, HomeTab.PRESETS)).use {
      assertTabSelected(R.string.presets)
    }
  }

  @Test
  fun tappingATabSelectsIt() {
    launch<MainActivity>(MainActivity.intent(context, HomeTab.SOUNDS)).use {
      composeRule.onNode(hasText(context.getString(R.string.alarms)) and isSelectable()).performClick()
      assertTabSelected(R.string.alarms)
    }
  }

  @Test
  fun applicationPreferencesIntent() {
    Intent(context, MainActivity::class.java)
      .setAction(Intent.ACTION_APPLICATION_PREFERENCES)
      .let { launch<MainActivity>(it) }
      .use { composeRule.onNodeWithText(context.getString(R.string.settings)).assertExists() }
  }

  @Test
  fun showAlarmsIntent() {
    Intent(context, MainActivity::class.java)
      .setAction(AlarmClock.ACTION_SHOW_ALARMS)
      .let { launch<MainActivity>(it) }
      .use { assertTabSelected(R.string.alarms) }
  }

  @Test
  fun presetUriIntent() {
    val url = "hush://preset?v=1&n=test&s={}"
    val mockPreset = mockk<Preset>()
    every { mockPresetRepository.readFromUrl(url) } returns mockPreset
    Intent(context, MainActivity::class.java)
      .setAction(Intent.ACTION_VIEW)
      .setData(Uri.parse(url))
      .let { launch<MainActivity>(it) }
      .use {
        verify(exactly = 1, timeout = 5000L) {
          playbackServiceControllerMock.playPreset(mockPreset)
        }
      }
  }

  private fun assertTabSelected(@StringRes label: Int) {
    composeRule.onNode(hasText(context.getString(label)) and isSelectable()).assertIsSelected()
  }
}
