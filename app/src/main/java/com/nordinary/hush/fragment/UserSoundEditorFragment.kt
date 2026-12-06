package com.nordinary.hush.fragment

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.databinding.UserSoundEditorFragmentBinding
import com.nordinary.hush.engine.source.recorded.CLIP_SAMPLE_RATE
import com.nordinary.hush.ext.launchAndRepeatOnStarted
import com.nordinary.hush.ext.showErrorSnackBar
import com.nordinary.hush.ext.showSuccessSnackBar
import com.nordinary.hush.repository.UserSoundRepository
import com.nordinary.hush.useraudio.AudioScan
import com.nordinary.hush.useraudio.AudioScanner
import com.nordinary.hush.useraudio.LoopPreview
import com.nordinary.hush.useraudio.LoopRange
import com.nordinary.hush.useraudio.OpusFileWriter
import com.nordinary.hush.useraudio.RangeDecoder
import com.nordinary.hush.useraudio.userSoundSource
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.*
import javax.inject.Inject
import kotlin.math.roundToInt

@AndroidEntryPoint
class UserSoundEditorFragment : Fragment() {

  private lateinit var binding: UserSoundEditorFragmentBinding
  private val viewModel: UserSoundEditorViewModel by viewModels()

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    binding = UserSoundEditorFragmentBinding.inflate(inflater, container, false)
    return binding.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    binding.range.setLabelFormatter { formatTime(it.toDouble()) }
    binding.crossfade.setLabelFormatter { getString(R.string.seconds, it) }
    binding.range.addOnChangeListener { slider, _, fromUser ->
      if (!fromUser) return@addOnChangeListener
      viewModel.setLoop(slider.values[0].toDouble(), slider.values[1].toDouble())
    }

    binding.crossfade.addOnChangeListener { _, value, fromUser ->
      if (fromUser) viewModel.setCrossfade(value.toDouble())
    }

    binding.name.doAfterTextChanged { binding.nameLayout.error = null }
    binding.preview.setOnClickListener { viewModel.togglePreview() }
    binding.save.setOnClickListener {
      val name = binding.name.text.toString().trim()
      if (name.isEmpty()) {
        binding.nameLayout.error = getString(R.string.user_sound_name_missing)
      } else {
        viewModel.save(name)
      }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.state.collect { state ->
        binding.loading.isVisible = state is UserSoundEditorViewModel.State.Loading
        binding.error.isVisible = state is UserSoundEditorViewModel.State.Failed
        binding.content.isVisible = state is UserSoundEditorViewModel.State.Ready
        when (state) {
          is UserSoundEditorViewModel.State.Loading -> binding.loadingText.setText(state.textRes)

          is UserSoundEditorViewModel.State.Failed -> binding.error.setText(state.messageRes)

          is UserSoundEditorViewModel.State.Ready -> bindScan(state.scan)

          UserSoundEditorViewModel.State.Saved -> {
            showSuccessSnackBar(R.string.user_sound_saved)
            findNavController().navigateUp()
          }
        }
      }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.range.filterNotNull().collect(::bindRange)
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.isPreviewing.collect { isPreviewing ->
        binding.preview.setText(if (isPreviewing) R.string.user_sound_stop_preview else R.string.user_sound_preview)
        binding.preview.setIconResource(if (isPreviewing) R.drawable.round_stop_24 else R.drawable.round_play_arrow_24)
      }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.messages.collect { showErrorSnackBar(it) }
    }

    if (savedInstanceState == null) binding.name.setText(viewModel.defaultName)
  }

  private fun bindScan(scan: AudioScan) {
    binding.waveform.setPeaks(scan.peaks, scan.durationSeconds)
    binding.range.valueTo = (scan.durationSeconds / LoopRange.STEP).toInt() * LoopRange.STEP.toFloat()
    binding.range.setMinSeparationValue(LoopRange.MIN_LOOP.toFloat())
    viewModel.range.value?.let(::bindRange)
  }

  private fun bindRange(range: LoopRange) {
    if (binding.range.valueTo <= binding.range.valueFrom) return
    val values = listOf(range.start.toStepValue(), range.end.toStepValue())
    if (binding.range.values != values) binding.range.values = values
    val crossfade = range.crossfade.toStepValue()
    if (binding.crossfade.value != crossfade) binding.crossfade.value = crossfade
    binding.waveform.setLoop(range.start, range.end, range.crossfade)
    binding.crossfadeLabel.text = getString(
      R.string.user_sound_crossfade_value,
      getString(R.string.seconds, range.crossfade.toFloat()),
    )
    binding.rangeText.text = getString(
      R.string.user_sound_loop_range,
      formatTime(range.start),
      formatTime(range.end),
      getString(R.string.seconds, range.loopSeconds.toFloat()),
    )
  }

  private fun Double.toStepValue(): Float = (this / LoopRange.STEP).roundToInt() * LoopRange.STEP.toFloat()

  private fun formatTime(seconds: Double): String {
    val tenths = (seconds * 10).roundToInt()
    return String.format(Locale.getDefault(), "%d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10)
  }
}

@HiltViewModel
class UserSoundEditorViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  private val userSoundRepository: UserSoundRepository,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val args = UserSoundEditorFragmentArgs.fromSavedStateHandle(savedStateHandle)
  private val source = userSoundSource(context, args.sessionId)
  private val preview = LoopPreview(context)
  private var scan: AudioScan? = null
  private var previewJob: Job? = null
  private var isSaved = false

  private val stateFlow = MutableStateFlow<State>(State.Loading(R.string.user_sound_reading))
  val state: StateFlow<State> = stateFlow

  private val rangeFlow = MutableStateFlow<LoopRange?>(null)
  val range: StateFlow<LoopRange?> = rangeFlow

  private val isPreviewingFlow = MutableStateFlow(false)
  val isPreviewing: StateFlow<Boolean> = isPreviewingFlow

  private val messagesFlow = MutableSharedFlow<Int>(extraBufferCapacity = 1)
  val messages: SharedFlow<Int> = messagesFlow

  val defaultName: String = when (args.kind) {
    UserSoundDto.Kind.IMPORT -> args.sourceName?.substringBeforeLast('.') ?: ""

    UserSoundDto.Kind.RECORDING -> context.getString(
      R.string.user_sound_recording_name,
      DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date()),
    )
  }.take(context.resources.getInteger(R.integer.user_sound_name_max_length))

  init {
    viewModelScope.launch { load() }
  }

  fun setLoop(start: Double, end: Double) = updateRange { it.copy(start = start, end = end) }

  fun setCrossfade(seconds: Double) = updateRange { it.copy(crossfade = seconds) }

  fun togglePreview() {
    if (isPreviewingFlow.value) {
      stopPreview()
      return
    }

    val range = rangeFlow.value ?: return
    isPreviewingFlow.value = true
    previewJob = viewModelScope.launch {
      try {
        preview.play(decode(range), frames(range.crossfade)) { isPreviewingFlow.value = false }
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
        userSoundRepository.add(name, args.kind, args.sourceName, frames(range.crossfade), args.credit) { file ->
          val clip = decode(range)
          OpusFileWriter.write(clip, scan.channels.coerceAtMost(2), file)
          clip.frames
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
    rangeFlow.value = LoopRange.default(scan.durationSeconds)
    stateFlow.value = State.Ready(scan)
  }

  private suspend fun copySource() = withContext(Dispatchers.IO) {
    val uri = Uri.parse(args.sourceUri ?: throw IOException("no source for session ${args.sessionId}"))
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
  }
}
