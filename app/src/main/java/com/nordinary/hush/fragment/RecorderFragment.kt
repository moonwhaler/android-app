package com.nordinary.hush.fragment

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.databinding.RecorderFragmentBinding
import com.nordinary.hush.ext.launchAndRepeatOnStarted
import com.nordinary.hush.useraudio.MicRecorder
import com.nordinary.hush.useraudio.userSoundSource
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject
import kotlin.math.roundToInt

@AndroidEntryPoint
class RecorderFragment : Fragment() {

  private lateinit var binding: RecorderFragmentBinding
  private val viewModel: RecorderViewModel by viewModels()
  private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    viewModel.onPermissionResult(granted)
    bindPermission()
  }

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    binding = RecorderFragmentBinding.inflate(inflater, container, false)
    return binding.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    binding.toggle.setOnClickListener {
      when {
        viewModel.state.value == RecorderViewModel.State.RECORDING -> viewModel.stop()
        hasPermission() -> viewModel.start()
        else -> permissionRequest.launch(Manifest.permission.RECORD_AUDIO)
      }
    }

    binding.openSettings.setOnClickListener {
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", requireContext().packageName, null))
        .also { startActivity(it) }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.state.collect { state ->
        val isRecording = state == RecorderViewModel.State.RECORDING
        binding.root.keepScreenOn = isRecording
        binding.toggle.setText(if (isRecording) R.string.recorder_stop else R.string.recorder_start)
        binding.toggle.setIconResource(if (isRecording) R.drawable.round_stop_24 else R.drawable.ic_sound_mic)
        binding.failed.isVisible = state == RecorderViewModel.State.FAILED
        if (state == RecorderViewModel.State.FINISHED) {
          val args = UserSoundEditorFragmentArgs(viewModel.sessionId, UserSoundDto.Kind.RECORDING)
          findNavController().navigate(R.id.action_recorder_to_user_sound_editor, args.toBundle())
        }
      }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.level.collect { binding.level.setProgressCompat((it * 100).roundToInt(), true) }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.recordedSeconds.collect { binding.elapsed.text = DateUtils.formatElapsedTime(it.toLong()) }
    }
  }

  override fun onStart() {
    super.onStart()
    bindPermission()
  }

  override fun onStop() {
    super.onStop()
    if (!requireActivity().isChangingConfigurations) viewModel.stop()
  }

  private fun bindPermission() {
    binding.permissionDenied.isVisible = viewModel.wasPermissionDenied && !hasPermission()
    binding.openSettings.isVisible = binding.permissionDenied.isVisible &&
      !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
  }

  private fun hasPermission(): Boolean {
    return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  }
}

@HiltViewModel
class RecorderViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  val sessionId: String = savedStateHandle[KEY_SESSION_ID] ?: UUID.randomUUID().toString()
    .also { savedStateHandle[KEY_SESSION_ID] = it }

  private val file = userSoundSource(context, sessionId)
  private val recorder = MicRecorder(context)
  private var job: Job? = null

  var wasPermissionDenied = false
    private set

  private val stateFlow = MutableStateFlow(State.IDLE)
  val state: StateFlow<State> = stateFlow

  private val levelFlow = MutableStateFlow(0F)
  val level: StateFlow<Float> = levelFlow

  private val recordedSecondsFlow = MutableStateFlow(0)
  val recordedSeconds: StateFlow<Int> = recordedSecondsFlow

  fun onPermissionResult(granted: Boolean) {
    wasPermissionDenied = !granted
    if (granted) start()
  }

  fun start() {
    if (job != null) return
    stateFlow.value = State.RECORDING
    job = viewModelScope.launch {
      try {
        recorder.record(file, MAX_SECONDS * MicRecorder.SAMPLE_RATE) { level, frames ->
          levelFlow.value = level
          recordedSecondsFlow.value = frames / MicRecorder.SAMPLE_RATE
        }

        stateFlow.value = State.FINISHED
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "start: recording failed", e)
        file.delete()
        stateFlow.value = State.FAILED
      } finally {
        job = null
        levelFlow.value = 0F
      }
    }
  }

  fun stop() {
    val job = job ?: return
    viewModelScope.launch {
      job.cancel()
      job.join()
      if (stateFlow.value == State.RECORDING) stateFlow.value = State.FINISHED
    }
  }

  override fun onCleared() {
    if (stateFlow.value != State.FINISHED) file.delete()
  }

  enum class State { IDLE, RECORDING, FINISHED, FAILED }

  private companion object {
    const val LOG_TAG = "RecorderViewModel"
    const val KEY_SESSION_ID = "sessionId"
    const val MAX_SECONDS = 600
  }
}
