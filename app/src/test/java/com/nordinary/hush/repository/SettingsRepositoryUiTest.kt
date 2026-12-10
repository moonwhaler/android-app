package com.nordinary.hush.repository

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.R
import com.nordinary.hush.ext.defaultPreferences
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.repository.SettingsRepository.StartTab
import com.nordinary.hush.ui.theme.ColorSource
import com.nordinary.hush.ui.theme.Contrast
import com.nordinary.hush.ui.theme.HushPalette
import com.nordinary.hush.ui.theme.NightWindow
import com.nordinary.hush.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryUiTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val prefs = context.defaultPreferences()
  private val repository = SettingsRepository(context)

  @After
  fun tearDown() {
    prefs.edit { clear() }
  }

  @Test
  fun appearance_defaults() {
    val appearance = repository.appearance()
    assertEquals(ThemeMode.SYSTEM, appearance.mode)
    assertEquals(ColorSource.Palette(HushPalette.NIGHT), appearance.colorSource)
    assertEquals(Contrast.STANDARD, appearance.contrast)
    assertEquals(true, appearance.atmosphere)
    assertEquals(true, appearance.skyMotion)
    assertEquals(true, appearance.skyFollowsTime)
  }

  @Test
  fun atmosphere_roundTrip() = runTest {
    repository.setAtmosphere(false)
    repository.setSkyMotion(false)
    repository.setSkyFollowsTime(false)

    val appearance = repository.appearanceFlow().first()
    assertEquals(false, appearance.atmosphere)
    assertEquals(false, appearance.skyMotion)
    assertEquals(false, appearance.skyFollowsTime)
  }

  @Test
  fun appearance_roundTrip() = runTest {
    repository.setThemeMode(ThemeMode.DARK)
    repository.setColorSource(ColorSource.Custom(primary = 0xFF112233.toInt(), secondary = 0xFF445566.toInt()))
    repository.setPureBlack(true)
    repository.setContrast(Contrast.HIGH)
    repository.setNightWindow(NightWindow(enabled = true, startMinute = 60, endMinute = 120))

    val appearance = repository.appearanceFlow().first()
    assertEquals(ThemeMode.DARK, appearance.mode)
    assertEquals(ColorSource.Custom(0xFF112233.toInt(), 0xFF445566.toInt()), appearance.colorSource)
    assertEquals(true, appearance.pureBlack)
    assertEquals(Contrast.HIGH, appearance.contrast)
    assertEquals(NightWindow(enabled = true, startMinute = 60, endMinute = 120), appearance.nightWindow)
  }

  @Test
  fun intro_isEnabledUntilSwitchedOff() = runTest {
    assertEquals(true, repository.isIntroEnabled())

    repository.setIntroEnabled(false)
    assertEquals(false, repository.introEnabledFlow().first())
  }

  @Test
  fun startTab_migratesPresetsAsHomeScreen() {
    prefs.edit { putBoolean(context.getString(R.string.presets_as_home_screen_key), true) }
    assertEquals(StartTab.PRESETS, repository.startTab())
    assertEquals(HomeTab.PRESETS, repository.launchTab())

    repository.setStartTab(StartTab.SOUNDS)
    assertEquals(HomeTab.SOUNDS, repository.launchTab())
  }

  @Test
  fun launchTab_lastUsed() {
    repository.setStartTab(StartTab.LAST_USED)
    assertEquals(HomeTab.SOUNDS, repository.launchTab())
    repository.setLastTab(HomeTab.ALARMS)
    assertEquals(HomeTab.ALARMS, repository.launchTab())
  }

  @Test
  fun favouritesAndCollapsedGroups() = runTest {
    repository.setFavourite("rain", true)
    repository.setFavourite("wind", true)
    repository.setFavourite("rain", false)
    assertEquals(setOf("wind"), repository.favouriteSoundsFlow().first())

    repository.setGroupsCollapsed(listOf("NOISE"), true)
    assertEquals(setOf("NOISE"), repository.collapsedGroupsFlow().first())

    repository.setGroupsCollapsed(listOf("NOISE", "WATER", "NATURE"), true)
    assertEquals(setOf("NOISE", "WATER", "NATURE"), repository.collapsedGroupsFlow().first())

    repository.setGroupsCollapsed(listOf("NOISE", "WATER"), false)
    assertEquals(setOf("NATURE"), repository.collapsedGroupsFlow().first())
  }
}
