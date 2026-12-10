package com.nordinary.hush.ui.player

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundPlayer
import com.nordinary.hush.engine.SoundPlayerManager
import com.nordinary.hush.models.Preset
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.repository.SoundRepository
import com.nordinary.hush.service.SoundPlaybackService
import com.nordinary.hush.ui.sounds.isActive
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.max
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@HiltViewModel
class PlayerViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  soundRepository: SoundRepository,
  settings: SettingsRepository,
  private val presetRepository: PresetRepository,
  private val controller: SoundPlaybackService.Controller,
  private val savedState: SavedStateHandle,
) : ViewModel() {

  val isSheetOpen: StateFlow<Boolean> = savedState.getStateFlow(KEY_SHEET_OPEN, false)

  /**
   * The saved preset whose mix the player edits, or null. Editing lasts while the sheet is closed, so sounds can be
   * added from the sounds tab, and ends on saving or discarding, when the mix stops or when another saved preset
   * plays.
   */
  val editedPreset: StateFlow<Preset?> = savedState.getStateFlow(KEY_EDITED_PRESET, null)

  val state: StateFlow<SoundPlayerManager.State> = controller.getState()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SoundPlayerManager.State.STOPPED)

  val volume: StateFlow<Float> = controller.getVolume()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 1F)

  val presetName: StateFlow<String?> = controller.getCurrentPreset().map { it?.name }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

  val stopAtMillis: StateFlow<Long?> = controller.getStopScheduleMillis()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

  val stopStartMillis: StateFlow<Long?> = controller.getStopScheduleStartMillis()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

  private val library: StateFlow<List<SoundInfo>> = soundRepository.listInfo()
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  private val favourites: StateFlow<Set<String>> = settings.favouriteSoundsFlow()
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

  val sounds: StateFlow<List<PlayingSound>> = combine(
    library,
    controller.getSoundStates(),
    controller.getSoundVolumes(),
    controller.getMutedSounds(),
  ) { library, states, volumes, muted ->
    library
      .filter { states[it.id].isActive() }
      .map { PlayingSound(it, states.getValue(it.id), volumes[it.id] ?: 1F, it.id in muted) }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  init {
    viewModelScope.launch {
      editedPreset.collectLatest { edited ->
        if (edited == null) return@collectLatest
        // The edited preset starts playing after edit(); until then the previous mix may still show.
        var started = false
        combine(controller.getCurrentPreset(), controller.getState(), ::Pair).collect { (current, state) ->
          if (state.isShown && current?.id == edited.id) started = true
          if (started && (!state.isShown || (current != null && current.id != edited.id))) {
            savedState[KEY_EDITED_PRESET] = null
          }
        }
      }
    }
  }

  fun openSheet() {
    savedState[KEY_SHEET_OPEN] = true
  }

  fun closeSheet() {
    savedState[KEY_SHEET_OPEN] = false
  }

  /**
   * Plays [preset] and opens the sheet to change its mix and save it back.
   */
  fun edit(preset: Preset) {
    controller.playPreset(preset)
    savedState[KEY_EDITED_PRESET] = preset
    openSheet()
  }

  /**
   * Saves the playing mix to the edited preset. The preset keeps its sounds that are not in the library, such as
   * sounds of a pack that is not installed, since they cannot play and so cannot be part of the mix.
   */
  fun saveEditedPreset() = viewModelScope.launch {
    val preset = editedPreset.value ?: return@launch
    val mix = currentMix()
    if (mix.isEmpty()) return@launch

    val libraryIds = library.value.mapTo(HashSet()) { it.id }
    val unavailable = preset.soundStates.filterKeys { it !in libraryIds }
    presetRepository.save(preset.copy(soundStates = (unavailable + mix).toSortedMap()))
    savedState[KEY_EDITED_PRESET] = null
    _messages.send(context.getString(R.string.preset_changes_saved, preset.name))
  }

  /**
   * Ends editing without saving; a changed mix goes back to the edited preset's.
   */
  fun discardEdits() {
    val preset = editedPreset.value ?: return
    savedState[KEY_EDITED_PRESET] = null
    if (presetName.value != preset.name) controller.playPreset(preset)
  }

  fun togglePlayback() {
    if (state.value == SoundPlayerManager.State.PLAYING) controller.pause() else controller.resume()
  }

  fun stop() = controller.stop()

  fun setVolume(volume: Float) = controller.setVolume(volume)

  fun setSoundVolume(soundId: String, volume: Float) = controller.setSoundVolume(soundId, volume)

  fun setSoundMuted(soundId: String, muted: Boolean) = controller.setSoundMuted(soundId, muted)

  fun remove(soundId: String) = controller.stopSound(soundId)

  /**
   * Replaces the mix with two to four random sounds at random volumes, picked from the favourites when there are at
   * least two, else from the whole library.
   */
  fun playRandomMix() {
    val ids = library.value.map { it.id }
    val favouriteIds = ids.filter { it in favourites.value }
    val pool = if (favouriteIds.size >= 2) favouriteIds else ids
    if (pool.isEmpty()) return

    val mix = pool.shuffled()
      .take(Random.nextInt(2, 5))
      .associateWith { (Random.nextInt(7, 18) * 5) / 100F }
      .toSortedMap()

    controller.playPreset(Preset("", mix))
  }

  fun scheduleStop(after: Duration) = controller.scheduleStop(after.inWholeMilliseconds)

  fun extendStop(by: Duration) {
    val remaining = max((stopAtMillis.value ?: 0L) - System.currentTimeMillis(), 0L)
    controller.scheduleStop(remaining + by.inWholeMilliseconds, extend = true)
  }

  fun clearStop() = controller.clearStopSchedule()

  suspend fun presetNames(): Set<String> = presetRepository.names()

  fun saveAsPreset(name: String) = viewModelScope.launch {
    val mix = currentMix()
    if (mix.isEmpty()) return@launch

    presetRepository.save(Preset(name, mix))
    _messages.send(context.getString(R.string.preset_saved_as, name))
  }

  private fun currentMix() = sounds.value.associate { it.info.id to it.volume }.toSortedMap()

  data class PlayingSound(val info: SoundInfo, val state: SoundPlayer.State, val volume: Float, val muted: Boolean)

  companion object {
    val TIMER_PRESETS = listOf(15, 30, 45, 60, 90).map { it.minutes }
    val TIMER_EXTENSION = 5.minutes
    private const val STOP_TIMEOUT_MILLIS = 5000L
    private const val KEY_SHEET_OPEN = "sheetOpen"
    private const val KEY_EDITED_PRESET = "editedPreset"
  }
}
