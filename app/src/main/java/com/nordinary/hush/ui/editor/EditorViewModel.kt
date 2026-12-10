package com.nordinary.hush.ui.editor

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.engine.source.recorded.CLIP_SAMPLE_RATE
import com.nordinary.hush.repository.UserSoundRepository
import com.nordinary.hush.ui.nav.EditorRoute
import com.nordinary.hush.useraudio.AudioScan
import com.nordinary.hush.useraudio.AudioScanner
import com.nordinary.hush.useraudio.LoopFinder
import com.nordinary.hush.useraudio.LoopPreview
import com.nordinary.hush.useraudio.LoopRange
import com.nordinary.hush.useraudio.OpusFileWriter
import com.nordinary.hush.useraudio.OriginalAudio
import com.nordinary.hush.useraudio.RangeDecoder
import com.nordinary.hush.useraudio.userSoundSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.*
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class EditorViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  private val userSoundRepository: UserSoundRepository,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val args = savedStateHandle.toRoute<EditorRoute>()
  private val source = userSoundSource(context, args.sessionId)
  private val preview = LoopPreview(context)
  private var scan: AudioScan? = null
  private var previewJob: Job? = null
  private var isSaved = false

  /**
   * The loop of the sound being edited as it was saved, or null for a new sound.
   */
  private var loadedRange: LoopRange? = null

  /**
   * The crossfade the user chose, which a short loop may shorten for as long as it is short.
   */
  private var crossfade = LoopRange.DEFAULT_CROSSFADE

  private val stateFlow = MutableStateFlow<State>(State.Loading(R.string.user_sound_reading))
  val state: StateFlow<State> = stateFlow

  private val rangeFlow = MutableStateFlow<LoopRange?>(null)
  val range: StateFlow<LoopRange?> = rangeFlow

  private val isPreviewingFlow = MutableStateFlow(false)
  val isPreviewing: StateFlow<Boolean> = isPreviewingFlow

  private val messagesFlow = MutableSharedFlow<Int>(extraBufferCapacity = 1)
  val messages: SharedFlow<Int> = messagesFlow

  val isEditing: Boolean = args.soundId != null

  val defaultName: String = args.soundName ?: when (args.kind) {
    UserSoundDto.Kind.IMPORT -> args.sourceName?.substringBeforeLast('.') ?: ""

    UserSoundDto.Kind.RECORDING -> context.getString(
      R.string.user_sound_recording_name,
      DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date()),
    )
  }.take(context.resources.getInteger(R.integer.user_sound_name_max_length))

  init {
    viewModelScope.launch { load() }
  }

  /**
   * The share of the loop the preview has played, from 0 to 1, or null while no preview plays.
   */
  fun previewProgress(): Float? = preview.progress()

  fun setLoop(start: Double, end: Double) = updateRange { LoopRange(start, end, crossfade) }

  fun setCrossfade(seconds: Double) {
    crossfade = seconds
    updateRange { it.copy(crossfade = seconds) }
  }

  /**
   * Moves the loop end to where the crossfade blends most smoothly into the loop's start, or tells the user that the
   * current end already is that point.
   */
  fun smoothLoop() {
    val scan = scan ?: return
    val range = rangeFlow.value ?: return
    val end = LoopFinder.smoothLoopEnd(scan.peaks, range, scan.durationSeconds)
    if (abs(end - range.end) < LoopRange.STEP / 2) {
      messagesFlow.tryEmit(R.string.user_sound_smooth_loop_none)
    } else {
      setLoop(range.start, end)
    }
  }

  fun togglePreview() {
    if (isPreviewingFlow.value) {
      stopPreview()
      return
    }

    val range = rangeFlow.value ?: return
    isPreviewingFlow.value = true
    previewJob = viewModelScope.launch {
      try {
        preview.play(decode(range), frames(range.crossfade), PREVIEW_LEAD_IN) { isPreviewingFlow.value = false }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "togglePreview: failed to decode the loop", e)
        isPreviewingFlow.value = false
        messagesFlow.tryEmit(R.string.user_sound_preview_failed)
      }
    }
  }

  fun save(name: String) {
    val range = rangeFlow.value ?: return
    val scan = scan ?: return
    stopPreview()
    stateFlow.value = State.Loading(R.string.user_sound_saving)
    viewModelScope.launch {
      try {
        val write: suspend (File) -> Int = { file ->
          val clip = decode(range)
          OpusFileWriter.write(clip, scan.channels.coerceAtMost(2), file)
          clip.frames
        }

        val original = UserSoundRepository.Original(range.start) { OriginalAudio.write(source, it) }
        when {
          args.soundId == null -> userSoundRepository.add(
            name,
            args.kind,
            args.sourceName,
            frames(range.crossfade),
            args.credit,
            original,
            write,
          )

          range == loadedRange -> userSoundRepository.rename(args.soundId, name)

          else -> userSoundRepository.replace(args.soundId, name, frames(range.crossfade), original, write)
        }

        isSaved = true
        source.delete()
        stateFlow.value = State.Saved
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "save: failed to save the sound", e)
        stateFlow.value = State.Ready(scan)
        messagesFlow.tryEmit(R.string.user_sound_save_failed)
      }
    }
  }

  override fun onCleared() {
    preview.release()
    if (!isSaved) source.delete()
  }

  private suspend fun load() {
    val scan = try {
      if (!source.exists()) copySource()
      AudioScanner.scan(source)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(LOG_TAG, "load: failed to read the audio", e)
      stateFlow.value = State.Failed(R.string.user_sound_unreadable)
      return
    }

    if (scan.durationSeconds < LoopRange.MIN_DURATION) {
      stateFlow.value = State.Failed(R.string.user_sound_too_short)
      return
    }

    this.scan = scan
    loadedRange = args.loop?.constrainedTo(scan.durationSeconds)
    val range = loadedRange ?: LoopFinder.initialRange(scan, recording = args.kind == UserSoundDto.Kind.RECORDING)
    crossfade = range.crossfade
    rangeFlow.value = range
    stateFlow.value = State.Ready(scan)
  }

  private suspend fun copySource() = withContext(Dispatchers.IO) {
    val uri = (args.sourceUri ?: throw IOException("no source for session ${args.sessionId}")).toUri()
    val partial = File("${source.path}.part")
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("cannot open $uri")
    input.use { partial.outputStream().use { output -> it.copyTo(output) } }
    if (!partial.renameTo(source)) throw IOException("cannot move $partial")
  }

  private fun updateRange(change: (LoopRange) -> LoopRange) {
    val duration = scan?.durationSeconds ?: return
    val current = rangeFlow.value ?: return
    val next = change(current).constrainedTo(duration)
    if (next == current) return
    stopPreview()
    rangeFlow.value = next
  }

  private fun stopPreview() {
    previewJob?.cancel()
    preview.stop()
    isPreviewingFlow.value = false
  }

  private suspend fun decode(range: LoopRange) = RangeDecoder.decode(
    source,
    range.start,
    range.loopSeconds + range.crossfade,
  )

  private fun frames(seconds: Double): Int = (seconds * CLIP_SAMPLE_RATE).roundToInt()

  sealed interface State {
    data class Loading(@StringRes val textRes: Int) : State
    data class Failed(@StringRes val messageRes: Int) : State
    data class Ready(val scan: AudioScan) : State
    data object Saved : State
  }

  private companion object {
    const val LOG_TAG = "UserSoundEditor"
    val PREVIEW_LEAD_IN = 3.seconds
  }
}
