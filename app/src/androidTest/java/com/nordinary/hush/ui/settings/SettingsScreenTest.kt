package com.nordinary.hush.ui.settings

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.R
import com.nordinary.hush.activity.MainActivity
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.testing.FakePlayback
import com.nordinary.hush.testing.clearSettings
import com.nordinary.hush.testing.string
import com.nordinary.hush.ui.theme.ThemeMode
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class SettingsScreenTest {

  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1)
  val composeRule = createEmptyComposeRule()

  private val playback = FakePlayback()

  @BindValue
  @JvmField
  val controller = playback.controller

  @Inject
  lateinit var settings: SettingsRepository

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Before
  fun setUp() {
    clearSettings()
    hiltRule.inject()
  }

  @After
  fun tearDown() {
    clearSettings()
    context.getSystemService(UiModeManager::class.java).setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
  }

  @Test
  fun darkThemeModeIsSaved() {
    launchSettings().use {
      composeRule.onNodeWithText(string(R.string.appearance)).performClick()
      composeRule.onNodeWithText(string(R.string.app_theme_dark)).performClick()
      composeRule.waitUntil(5000) { settings.appearance().mode == ThemeMode.DARK }
    }
  }

  @Test
  fun freesoundKeyIsSavedAsTyped() {
    launchSettings().use {
      composeRule.onNodeWithText(string(R.string.sounds)).performClick()
      composeRule.onNodeWithText(string(R.string.freesound)).performClick()
      composeRule.onNode(hasSetTextAction()).performTextInput(KEY)
      composeRule.waitUntil(5000) { settings.getFreesoundApiKey() == KEY }
    }
  }

  @Test
  fun ownSoundsAreSortedByWhereTheyComeFrom() {
    launchSettings().use {
      composeRule.onNodeWithText(string(R.string.sounds)).performClick()
      composeRule.onNodeWithText(string(R.string.recordings)).performClick()
      composeRule.onNodeWithText(string(R.string.user_sound_record)).assertExists()
    }
  }

  private fun launchSettings(): ActivityScenario<MainActivity> {
    return ActivityScenario.launch(
      Intent(context, MainActivity::class.java).setAction(Intent.ACTION_APPLICATION_PREFERENCES),
    )
  }

  private companion object {
    const val KEY = "test-key"
  }
}
