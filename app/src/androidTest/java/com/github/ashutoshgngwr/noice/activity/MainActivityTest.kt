package com.github.ashutoshgngwr.noice.activity

import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.navigation.findNavController
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario.launch
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.github.ashutoshgngwr.noice.EspressoX.withBottomNavSelectedItem
import com.github.ashutoshgngwr.noice.R
import com.github.ashutoshgngwr.noice.models.Preset
import com.github.ashutoshgngwr.noice.repository.PresetRepository
import com.github.ashutoshgngwr.noice.repository.SettingsRepository
import com.github.ashutoshgngwr.noice.service.SoundPlaybackService
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class MainActivityTest {

  @get:Rule
  val hiltRule = HiltAndroidRule(this)

  @BindValue
  internal lateinit var mockPresetRepository: PresetRepository

  @BindValue
  internal lateinit var mockSettingsRepository: SettingsRepository

  @BindValue
  internal lateinit var playbackServiceControllerMock: SoundPlaybackService.Controller

  @Before
  fun setUp() {
    mockPresetRepository = mockk(relaxed = true)
    mockSettingsRepository = mockk(relaxed = true)
    playbackServiceControllerMock = mockk(relaxed = true)
  }

  @After
  fun tearDown() {
    PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
      .edit { clear() }
  }

  @Test
  fun appTheme() {
    arrayOf(
      AppCompatDelegate.MODE_NIGHT_NO,
      AppCompatDelegate.MODE_NIGHT_YES,
      AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    ).forEach { nightMode ->
      every { mockSettingsRepository.getAppThemeAsNightMode() } returns nightMode
      launch(MainActivity::class.java).use {
        assertEquals(nightMode, AppCompatDelegate.getDefaultNightMode())
      }
    }
  }

  @Test
  fun homeDestinationExtra() {
    Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
      .putExtra(MainActivity.EXTRA_HOME_DESTINATION, R.id.presets)
      .let { launch<MainActivity>(it) }
      .use { scenario ->
        onView(withId(R.id.bottom_nav))
          .check(matches(withBottomNavSelectedItem(R.id.presets)))

        scenario.onActivity {
          val mainNavController = it.findNavController(R.id.main_nav_host_fragment)
          assertEquals(R.id.home, mainNavController.currentDestination?.id)

          val homeNavController = it.findNavController(R.id.home_nav_host_fragment)
          assertEquals(R.id.presets, homeNavController.currentDestination?.id)
        }
      }
  }

  @Test
  fun applicationPreferencesIntent() {
    Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
      .setAction(Intent.ACTION_APPLICATION_PREFERENCES)
      .let { launch<MainActivity>(it) }
      .onActivity { activity ->
        val navController = activity.findNavController(R.id.main_nav_host_fragment)
        assertEquals(R.id.settings, navController.currentDestination?.id)
      }
  }

  @Test
  fun showAlarmsIntent() {
    Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
      .setAction(AlarmClock.ACTION_SHOW_ALARMS)
      .let { launch<MainActivity>(it) }
      .onActivity { activity ->
        val mainNavController = activity.findNavController(R.id.main_nav_host_fragment)
        assertEquals(R.id.home, mainNavController.currentDestination?.id)

        val homeNavController = activity.findNavController(R.id.home_nav_host_fragment)
        assertEquals(R.id.alarms, homeNavController.currentDestination?.id)
      }
  }

  @Test
  fun presetUriIntent() {
    val url = "noice://preset?v=1&n=test&s={}"
    val mockPreset = mockk<Preset>()
    every { mockPresetRepository.readFromUrl(url) } returns mockPreset
    Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
      .setAction(Intent.ACTION_VIEW)
      .setData(Uri.parse(url))
      .let { launch<MainActivity>(it) }
      .use {
        verify(exactly = 1, timeout = 5000L) {
          playbackServiceControllerMock.playPreset(mockPreset)
        }
      }
  }
}
