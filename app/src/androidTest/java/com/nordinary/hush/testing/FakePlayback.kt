package com.nordinary.hush.testing

import com.nordinary.hush.engine.SoundPlayer
import com.nordinary.hush.engine.SoundPlayerManager
import com.nordinary.hush.models.Preset
import com.nordinary.hush.service.SoundPlaybackService
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * A playback [controller] whose sounds start and stop in memory, so screens show the mix they asked for.
 */
class FakePlayback {

  private val state = MutableStateFlow(SoundPlayerManager.State.STOPPED)
  private val soundStates = MutableStateFlow<Map<String, SoundPlayer.State>>(emptyMap())
  val currentPreset = MutableStateFlow<Preset?>(null)
  val presetChanged = MutableStateFlow(false)

  val controller: SoundPlaybackService.Controller = mockk(relaxed = true) {
    every { getState() } returns state
    every { getVolume() } returns MutableStateFlow(1F)
    every { getSoundStates() } returns soundStates
    every { getSoundVolumes() } returns soundStates.map { states -> states.mapValues { VOLUME } }
    every { getMutedSounds() } returns MutableStateFlow(emptySet())
    every { getCurrentMix() } returns soundStates.map { states -> states.mapValues { VOLUME }.toSortedMap() }
    every { getCurrentPreset() } returns currentPreset
    every { isPresetChanged() } returns presetChanged
    every { getStopScheduleMillis() } returns MutableStateFlow<Long?>(null)
    every { playSound(any()) } answers { play(firstArg()) }
    every { stopSound(any()) } answers { stop(firstArg()) }
    every { playPreset(any()) } answers { firstArg<Preset>().soundStates.keys.forEach(::play) }
    every { pause(any()) } answers { state.value = SoundPlayerManager.State.PAUSED }
    every { resume() } answers { state.value = SoundPlayerManager.State.PLAYING }
  }

  fun play(soundId: String) {
    soundStates.update { it + (soundId to SoundPlayer.State.PLAYING) }
    state.value = SoundPlayerManager.State.PLAYING
  }

  private fun stop(soundId: String) {
    soundStates.update { it - soundId }
    if (soundStates.value.isEmpty()) state.value = SoundPlayerManager.State.STOPPED
  }

  companion object {
    const val VOLUME = 0.5F
  }
}
