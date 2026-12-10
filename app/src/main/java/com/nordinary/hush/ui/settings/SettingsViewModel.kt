package com.nordinary.hush.ui.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonIOException
import com.google.gson.JsonSyntaxException
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.engine.SoundPlayerManager
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.net.HttpStatusException
import com.nordinary.hush.online.FreesoundProvider
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.service.SoundPlaybackService
import com.nordinary.hush.ui.onlineErrorText
import com.nordinary.hush.ui.theme.ColorSource
import com.nordinary.hush.ui.theme.Contrast
import com.nordinary.hush.ui.theme.NightWindow
import com.nordinary.hush.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  private val settings: SettingsRepository,
  private val presetRepository: PresetRepository,
  private val freesound: FreesoundProvider,
  private val playbackController: SoundPlaybackService.Controller,
  soundLibrary: SoundLibrary,
) : ViewModel() {

  /**
   * The sounds made from recordings, whose credits the about page lists.
   */
  val creditedSounds: StateFlow<List<SoundInfo>> = soundLibrary.entries
    .map { entries -> (entries ?: SoundCatalog.entries).map { it.info }.filter { it.credits.isNotEmpty() } }
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val appearance = settings.appearanceFlow().stateIn(viewModelScope, SharingStarted.Eagerly, settings.appearance())
  val startTab = settings.startTabFlow().stateIn(viewModelScope, SharingStarted.Eagerly, settings.startTab())
  val introEnabled = settings.introEnabledFlow()
    .stateIn(viewModelScope, SharingStarted.Eagerly, settings.isIntroEnabled())
  val playback = settings.playbackFlow().stateIn(viewModelScope, SharingStarted.Eagerly, null)
  val alarms = settings.alarmsFlow().stateIn(viewModelScope, SharingStarted.Eagerly, null)
  val freesoundApiKey = settings.freesoundApiKeyFlow()
    .stateIn(viewModelScope, SharingStarted.Eagerly, settings.getFreesoundApiKey())

  val isPlaying: StateFlow<Boolean> = playbackController.getState()
    .map { it == SoundPlayerManager.State.PLAYING }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  private val _keyTest = MutableStateFlow<KeyTest>(KeyTest.Idle)
  val keyTest: StateFlow<KeyTest> = _keyTest.asStateFlow()

  private val _messages = Channel<Int>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  private var keyTestJob: Job? = null
  private var fadePreviewJob: Job? = null

  fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)

  fun setColorSource(source: ColorSource) = settings.setColorSource(source)

  fun setPureBlack(enabled: Boolean) = settings.setPureBlack(enabled)

  fun setContrast(contrast: Contrast) = settings.setContrast(contrast)

  fun setNightWindow(window: NightWindow) = settings.setNightWindow(window)

  fun setAtmosphere(enabled: Boolean) = settings.setAtmosphere(enabled)

  fun setSkyMotion(enabled: Boolean) = settings.setSkyMotion(enabled)

  fun setSkyFollowsTime(enabled: Boolean) = settings.setSkyFollowsTime(enabled)

  fun setStartTab(tab: SettingsRepository.StartTab) = settings.setStartTab(tab)

  fun setIntroEnabled(enabled: Boolean) = settings.setIntroEnabled(enabled)

  fun setInt(@StringRes key: Int, value: Int) = settings.setInt(key, value)

  fun setBoolean(@StringRes key: Int, value: Boolean) = settings.setBoolean(key, value)

  /**
   * Fades the current mix out and back in, so the chosen fade durations can be heard.
   */
  fun previewFades() {
    fadePreviewJob?.cancel()
    fadePreviewJob = viewModelScope.launch {
      playbackController.pause()
      delay(settings.getSoundFadeOutSeconds() * 1000L + PREVIEW_GAP_MILLIS)
      playbackController.resume()
    }
  }

  fun setFreesoundApiKey(key: String) {
    keyTestJob?.cancel()
    _keyTest.value = KeyTest.Idle
    settings.setFreesoundApiKey(key)
  }

  fun testFreesoundApiKey() {
    keyTestJob?.cancel()
    keyTestJob = viewModelScope.launch {
      _keyTest.value = KeyTest.Running
      _keyTest.value = try {
        freesound.search(KEY_TEST_QUERY, 1)
        KeyTest.Passed
      } catch (e: CancellationException) {
        throw e
      } catch (e: HttpStatusException) {
        KeyTest.Failed(
          if (e.status ==
            401
          ) {
            context.getString(R.string.freesound_key_rejected)
          } else {
            onlineErrorText(context, e)
          },
        )
      } catch (e: IOException) {
        KeyTest.Failed(onlineErrorText(context, e))
      }
    }
  }

  fun removeAllAppShortcuts() {
    ShortcutManagerCompat.removeAllDynamicShortcuts(context)
    _messages.trySend(R.string.all_app_shortcuts_removed)
  }

  fun exportPresets(uri: Uri) = viewModelScope.launch {
    val message = try {
      withContext(Dispatchers.IO) {
        context.contentResolver.openFileDescriptor(uri, "w")?.use {
          FileOutputStream(it.fileDescriptor).use { os ->
            os.channel.truncate(0L)
            presetRepository.exportTo(os)
          }
        }
      }

      R.string.export_presets_successful
    } catch (e: IOException) {
      Log.w(TAG, "failed to export saved presets", e)
      R.string.failed_to_write_file
    } catch (e: JsonIOException) {
      Log.w(TAG, "failed to export saved presets", e)
      R.string.failed_to_write_file
    }

    _messages.send(message)
  }

  fun importPresets(uri: Uri) = viewModelScope.launch {
    val message = try {
      withContext(Dispatchers.IO) {
        context.contentResolver.openFileDescriptor(uri, "r")?.use {
          presetRepository.importFrom(FileInputStream(it.fileDescriptor))
        }
      }

      R.string.import_presets_successful
    } catch (e: IOException) {
      Log.w(TAG, "failed to import saved presets", e)
      R.string.failed_to_read_file
    } catch (e: JsonIOException) {
      Log.w(TAG, "failed to import saved presets", e)
      R.string.failed_to_read_file
    } catch (e: JsonSyntaxException) {
      Log.w(TAG, "failed to import saved presets", e)
      R.string.invalid_import_file_format
    } catch (e: IllegalArgumentException) {
      Log.w(TAG, "failed to import saved presets", e)
      R.string.invalid_import_file_format
    }

    _messages.send(message)
  }

  sealed interface KeyTest {
    data object Idle : KeyTest

    data object Running : KeyTest

    data object Passed : KeyTest

    data class Failed(val message: String) : KeyTest
  }

  private companion object {
    const val TAG = "SettingsViewModel"
    const val KEY_TEST_QUERY = "rain"
    const val PREVIEW_GAP_MILLIS = 600L
  }
}
