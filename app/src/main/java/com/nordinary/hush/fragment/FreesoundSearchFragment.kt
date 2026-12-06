package com.nordinary.hush.fragment

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.databinding.FreesoundResultItemBinding
import com.nordinary.hush.databinding.FreesoundSearchFragmentBinding
import com.nordinary.hush.ext.launchAndRepeatOnStarted
import com.nordinary.hush.ext.showErrorSnackBar
import com.nordinary.hush.net.HttpStatusException
import com.nordinary.hush.online.FreesoundProvider
import com.nordinary.hush.online.MissingApiKeyException
import com.nordinary.hush.online.RemoteSound
import com.nordinary.hush.online.SoundProvider
import com.nordinary.hush.useraudio.userSoundSource
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToInt

@AndroidEntryPoint
class FreesoundSearchFragment : Fragment() {

  private lateinit var binding: FreesoundSearchFragmentBinding
  private val viewModel: FreesoundSearchViewModel by viewModels()

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    binding = FreesoundSearchFragmentBinding.inflate(inflater, container, false)
    return binding.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    val adapter = ResultAdapter(
      onPreview = viewModel::togglePreview,
      onUse = viewModel::use,
      onLoadMore = viewModel::loadMore,
    )

    binding.results.adapter = adapter
    binding.query.setOnEditorActionListener { textView, actionId, event ->
      val isSearch = actionId == EditorInfo.IME_ACTION_SEARCH ||
        (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
      if (isSearch) viewModel.search(textView.text.toString())
      isSearch
    }

    binding.action.setOnClickListener {
      if (viewModel.state.value.status == FreesoundSearchViewModel.Status.MISSING_KEY) {
        findNavController().navigate(R.id.settings)
      } else {
        viewModel.retry()
      }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.state.collect { state -> render(state, adapter) }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.events.collect { event ->
        when (event) {
          is FreesoundSearchViewModel.Event.OpenEditor -> findNavController().navigate(
            R.id.action_freesound_search_to_user_sound_editor,
            event.args.toBundle(),
          )

          is FreesoundSearchViewModel.Event.Error -> showErrorSnackBar(event.message)
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshKey()
  }

  override fun onStop() {
    super.onStop()
    viewModel.stopPreview()
  }

  private fun render(state: FreesoundSearchViewModel.State, adapter: ResultAdapter) {
    val status = state.status
    binding.progress.isVisible = status == FreesoundSearchViewModel.Status.LOADING || state.downloading != null
    binding.query.isEnabled = status != FreesoundSearchViewModel.Status.MISSING_KEY
    binding.message.text = when (status) {
      FreesoundSearchViewModel.Status.MISSING_KEY -> getString(R.string.freesound_missing_key)
      FreesoundSearchViewModel.Status.FAILED -> state.error
      FreesoundSearchViewModel.Status.DONE -> getString(R.string.freesound_no_results).takeIf { state.sounds.isEmpty() }
      else -> null
    }

    binding.message.isVisible = !binding.message.text.isNullOrEmpty()
    binding.action.isVisible = status == FreesoundSearchViewModel.Status.MISSING_KEY ||
      status == FreesoundSearchViewModel.Status.FAILED
    binding.action.setText(
      if (status ==
        FreesoundSearchViewModel.Status.MISSING_KEY
      ) {
        R.string.freesound_open_settings
      } else {
        R.string.packs_retry
      },
    )

    val items = state.sounds.map { ResultItem.Sound(it, it.id == state.previewing, state.downloading) }
    adapter.submitList(
      if (state.hasMore &&
        status == FreesoundSearchViewModel.Status.DONE
      ) {
        items + ResultItem.More
      } else {
        items
      },
    )
  }
}

@HiltViewModel
class FreesoundSearchViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  private val provider: FreesoundProvider,
) : ViewModel() {

  private val stateFlow = MutableStateFlow(State(status = initialStatus()))
  val state: StateFlow<State> = stateFlow

  private val eventsFlow = MutableSharedFlow<Event>(extraBufferCapacity = 1)
  val events: SharedFlow<Event> = eventsFlow

  private var searchJob: Job? = null
  private var query = ""
  private var page = 0
  private var player: MediaPlayer? = null

  fun refreshKey() {
    val hasKey = initialStatus() == Status.IDLE
    val status = stateFlow.value.status
    if (!hasKey) {
      stateFlow.value = State(status = Status.MISSING_KEY)
    } else if (status == Status.MISSING_KEY) {
      stateFlow.value = State(status = Status.IDLE)
    }
  }

  fun search(query: String) {
    if (query.isBlank() || stateFlow.value.status == Status.MISSING_KEY) return
    this.query = query.trim()
    stopPreview()
    stateFlow.value = State(status = Status.LOADING)
    load(1)
  }

  fun loadMore() = load(page + 1)

  fun retry() = load(if (stateFlow.value.sounds.isEmpty()) 1 else page + 1)

  fun togglePreview(sound: RemoteSound) {
    val wasPlaying = stateFlow.value.previewing == sound.id
    stopPreview()
    if (wasPlaying) return

    stateFlow.value = stateFlow.value.copy(previewing = sound.id)
    player = MediaPlayer().apply {
      setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
      setOnPreparedListener { it.start() }
      setOnCompletionListener { stopPreview() }
      setOnErrorListener { _, what, extra ->
        Log.w(LOG_TAG, "preview failed: $what, $extra")
        stopPreview()
        eventsFlow.tryEmit(Event.Error(context.getString(R.string.freesound_preview_failed)))
        true
      }

      setDataSource(sound.previewUrl)
      prepareAsync()
    }
  }

  fun stopPreview() {
    player?.release()
    player = null
    if (stateFlow.value.previewing != null) stateFlow.value = stateFlow.value.copy(previewing = null)
  }

  fun use(sound: RemoteSound) {
    if (stateFlow.value.downloading != null) return
    stopPreview()
    stateFlow.value = stateFlow.value.copy(downloading = sound.id)
    viewModelScope.launch {
      val sessionId = UUID.randomUUID().toString()
      try {
        provider.download(sound, userSoundSource(context, sessionId)) { _, _ -> }
        val args =
          UserSoundEditorFragmentArgs(sessionId, UserSoundDto.Kind.IMPORT, null, sound.credit.title, sound.credit)
        eventsFlow.emit(Event.OpenEditor(args))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "use: download failed", e)
        eventsFlow.emit(Event.Error(errorText(e)))
      } finally {
        stateFlow.value = stateFlow.value.copy(downloading = null)
      }
    }
  }

  override fun onCleared() {
    player?.release()
  }

  private fun load(page: Int) {
    searchJob?.cancel()
    stateFlow.value = stateFlow.value.copy(status = Status.LOADING, error = null)
    searchJob = viewModelScope.launch {
      try {
        val result = provider.search(query, page)
        this@FreesoundSearchViewModel.page = page
        val sounds = if (page == 1) result.sounds else stateFlow.value.sounds + result.sounds
        stateFlow.value = stateFlow.value.copy(status = Status.DONE, sounds = sounds, hasMore = result.hasMore)
      } catch (e: CancellationException) {
        throw e
      } catch (e: MissingApiKeyException) {
        stateFlow.value = State(status = Status.MISSING_KEY)
      } catch (e: Exception) {
        Log.w(LOG_TAG, "load: search failed", e)
        stateFlow.value = stateFlow.value.copy(status = Status.FAILED, error = errorText(e))
      }
    }
  }

  private fun initialStatus(): Status {
    return if (provider.hasApiKey()) Status.IDLE else Status.MISSING_KEY
  }

  private fun errorText(error: Exception): String = when {
    error is HttpStatusException && error.status == 401 -> context.getString(R.string.freesound_key_rejected)
    error is HttpStatusException -> context.getString(R.string.online_error_http, error.status)
    else -> context.getString(R.string.online_error_offline)
  }

  data class State(
    val status: Status,
    val sounds: List<RemoteSound> = emptyList(),
    val hasMore: Boolean = false,
    val error: String? = null,
    val previewing: String? = null,
    val downloading: String? = null,
  )

  enum class Status { MISSING_KEY, IDLE, LOADING, DONE, FAILED }

  sealed interface Event {
    data class OpenEditor(val args: UserSoundEditorFragmentArgs) : Event
    data class Error(val message: String) : Event
  }

  private companion object {
    const val LOG_TAG = "FreesoundSearch"
  }
}

private sealed interface ResultItem {
  data class Sound(val sound: RemoteSound, val isPreviewing: Boolean, val downloading: String?) : ResultItem
  data object More : ResultItem
}

private class ResultAdapter(
  private val onPreview: (RemoteSound) -> Unit,
  private val onUse: (RemoteSound) -> Unit,
  private val onLoadMore: () -> Unit,
) : ListAdapter<ResultItem, RecyclerView.ViewHolder>(DIFF) {

  override fun getItemViewType(position: Int) = if (getItem(position) is ResultItem.More) TYPE_MORE else TYPE_SOUND

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
    if (viewType == TYPE_MORE) {
      val button = com.google.android.material.button.MaterialButton(
        parent.context,
        null,
        androidx.appcompat.R.attr.borderlessButtonStyle,
      )

      button.setText(R.string.freesound_load_more)
      button.setOnClickListener { onLoadMore() }
      return object : RecyclerView.ViewHolder(button) {}
    }

    return SoundViewHolder(FreesoundResultItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))
  }

  override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
    val item = getItem(position)
    if (holder is SoundViewHolder && item is ResultItem.Sound) holder.bind(item)
  }

  private inner class SoundViewHolder(private val binding: FreesoundResultItemBinding) :
    RecyclerView.ViewHolder(binding.root) {

    fun bind(item: ResultItem.Sound) {
      val context = binding.root.context
      val credit = item.sound.credit
      val seconds = item.sound.durationSeconds.roundToInt()
      binding.name.text = credit.title
      binding.meta.text = context.getString(
        R.string.freesound_result_meta,
        credit.author,
        String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60),
        credit.license,
      )

      binding.preview.setIconResource(
        if (item.isPreviewing) R.drawable.round_stop_24 else R.drawable.round_play_arrow_24,
      )
      binding.preview.contentDescription = context.getString(
        if (item.isPreviewing) R.string.freesound_stop_preview else R.string.freesound_preview,
      )

      binding.use.isEnabled = item.downloading == null
      binding.use.setText(
        if (item.downloading ==
          item.sound.id
        ) {
          R.string.freesound_downloading
        } else {
          R.string.freesound_use
        },
      )
      binding.preview.setOnClickListener { onPreview(item.sound) }
      binding.use.setOnClickListener { onUse(item.sound) }
    }
  }

  private companion object {
    const val TYPE_SOUND = 0
    const val TYPE_MORE = 1

    val DIFF = object : DiffUtil.ItemCallback<ResultItem>() {
      override fun areItemsTheSame(oldItem: ResultItem, newItem: ResultItem): Boolean {
        return oldItem == newItem ||
          (oldItem is ResultItem.Sound && newItem is ResultItem.Sound && oldItem.sound.id == newItem.sound.id)
      }

      override fun areContentsTheSame(oldItem: ResultItem, newItem: ResultItem) = oldItem == newItem
    }
  }
}
