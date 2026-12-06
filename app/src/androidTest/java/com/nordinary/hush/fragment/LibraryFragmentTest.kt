package com.nordinary.hush.fragment

import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.nordinary.hush.EspressoX
import com.nordinary.hush.EspressoX.launchFragmentInHiltContainer
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundPlayerManager
import com.nordinary.hush.service.SoundPlaybackService
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class LibraryFragmentTest {

  @get:Rule
  val hiltRule = HiltAndroidRule(this)

  @BindValue
  internal lateinit var playbackServiceControllerMock: SoundPlaybackService.Controller

  @Before
  fun setup() {
    playbackServiceControllerMock = mockk(relaxed = true) {
      every { getState() } returns flowOf(SoundPlayerManager.State.STOPPED)
      every { getSoundStates() } returns flowOf(emptyMap())
      every { getSoundVolumes() } returns flowOf(emptyMap())
      every { getCurrentPreset() } returns flowOf(null)
    }

    launchFragmentInHiltContainer<LibraryFragment>()
  }

  @Test
  fun listsCatalogSoundsByGroup() {
    onView(withId(R.id.sound_list))
      .check(matches(hasDescendant(withText(R.string.sound_group_noise))))
      .check(matches(hasDescendant(withText(R.string.sound_noise_white))))
      .perform(RecyclerViewActions.scrollToPosition<RecyclerView.ViewHolder>(12))
      .check(matches(hasDescendant(withText(R.string.sound_group_nature))))
      .check(matches(hasDescendant(withText(R.string.sound_texture_wind))))
      .perform(RecyclerViewActions.scrollToPosition<RecyclerView.ViewHolder>(7))
      .check(matches(hasDescendant(withText(R.string.sound_group_water))))
      .check(matches(hasDescendant(withText(R.string.sound_texture_rain))))
  }

  @Test
  fun playButton_playsSound() {
    onView(withId(R.id.sound_list))
      .perform(RecyclerViewActions.actionOnItemAtPosition<RecyclerView.ViewHolder>(1, EspressoX.clickOn(R.id.play)))

    verify(exactly = 1) { playbackServiceControllerMock.playSound("noise.white") }
  }
}
