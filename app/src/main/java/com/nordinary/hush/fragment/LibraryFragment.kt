package com.nordinary.hush.fragment

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.LayoutRes
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.Navigation
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.divider.MaterialDividerItemDecoration
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.databinding.LibraryFragmentBinding
import com.nordinary.hush.databinding.LibrarySoundGroupListItemBinding
import com.nordinary.hush.databinding.LibrarySoundListItemBinding
import com.nordinary.hush.databinding.LibraryUserSoundsEmptyItemBinding
import com.nordinary.hush.engine.SoundPlayer
import com.nordinary.hush.engine.SoundPlayerManager
import com.nordinary.hush.ext.launchAndRepeatOnStarted
import com.nordinary.hush.ext.showSuccessSnackBar
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.getString
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.repository.SoundRepository
import com.nordinary.hush.service.SoundPlaybackService
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.*
import javax.inject.Inject
import kotlin.math.roundToInt

@AndroidEntryPoint
class LibraryFragment : Fragment(), SoundViewHolder.ViewController {

  private lateinit var binding: LibraryFragmentBinding

  @set:Inject
  internal lateinit var playbackServiceController: SoundPlaybackService.Controller

  private val viewModel: LibraryViewModel by viewModels()
  private val adapter by lazy { LibraryListAdapter(layoutInflater, this) }
  private val homeNavController by lazy {
    Navigation.findNavController(requireActivity(), R.id.home_nav_host_fragment)
  }

  private val mainNavController by lazy {
    Navigation.findNavController(requireActivity(), R.id.main_nav_host_fragment)
  }

  private val importAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) openEditor(uri)
  }

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    binding = LibraryFragmentBinding.inflate(inflater, container, false)
    return binding.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    binding.soundList.adapter = adapter
    binding.soundList.setHasFixedSize(true)
    MaterialDividerItemDecoration(requireContext(), MaterialDividerItemDecoration.VERTICAL)
      .also { binding.soundList.addItemDecoration(it) }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.isLibraryIconsEnabled.collect(adapter::setIconsEnabled)
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.libraryItems.collect(adapter::setLibraryItems)
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.soundStates.collect(adapter::setSoundStates)
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.soundVolumes.collect(adapter::setSoundVolumes)
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.isSavePresetButtonVisible.collect { isVisible ->
        if (isVisible) {
          binding.savePresetButton.show()
        } else {
          binding.savePresetButton.hide()
        }

        binding.soundList.updatePadding(
          bottom = resources.getDimensionPixelSize(
            if (isVisible) R.dimen.sound_list_padding_extended else R.dimen.sound_list_padding_normal,
          ),
        )
      }
    }

    binding.savePresetButton.setOnClickListener {
      DialogFragment.show(childFragmentManager) {
        title(R.string.save_preset)
        val nameGetter = input(hintRes = R.string.name, validator = { name ->
          when {
            name.isBlank() -> R.string.preset_name_cannot_be_empty
            viewModel.doesPresetExistByName(name) -> R.string.preset_already_exists
            else -> 0
          }
        })

        negativeButton(R.string.cancel)
        positiveButton(R.string.save) {
          playbackServiceController.saveCurrentPreset(nameGetter.invoke())
          showSuccessSnackBar(R.string.preset_saved, snackBarAnchorView())
        }
      }
    }

    binding.savePresetButton.setOnLongClickListener {
      Toast.makeText(requireContext(), R.string.save_preset, Toast.LENGTH_LONG).show()
      true
    }
  }

  override fun onSoundInfoClicked(soundInfo: SoundInfo) {
    val args = LibrarySoundInfoFragmentArgs(soundInfo)
    homeNavController.navigate(R.id.library_sound_info, args.toBundle())
  }

  override fun onAddSoundClicked(anchor: View) {
    PopupMenu(requireContext(), anchor).apply {
      inflate(R.menu.user_sound_add)
      setOnMenuItemClickListener { item ->
        when (item.itemId) {
          R.id.import_file -> importAudio.launch(arrayOf("audio/*"))
          R.id.record -> mainNavController.navigate(R.id.recorder)
          R.id.browse_packs -> mainNavController.navigate(R.id.packs)
          R.id.search_freesound -> mainNavController.navigate(R.id.freesound_search)
        }

        true
      }
    }.show()
  }

  override fun onSoundPlayClicked(soundInfo: SoundInfo) {
    playbackServiceController.playSound(soundInfo.id)
  }

  override fun onSoundStopClicked(soundInfo: SoundInfo) {
    playbackServiceController.stopSound(soundInfo.id)
  }

  override fun onSoundVolumeClicked(soundInfo: SoundInfo, volume: Float) {
    DialogFragment.show(childFragmentManager) {
      title(requireContext().getString(soundInfo.name))
      message(
        resId = R.string.volume,
        textAppearance = com.google.android.material.R.style.TextAppearance_Material3_TitleLarge,
      )
      slider(
        viewID = R.id.volume_slider,
        to = 1F,
        step = 0.01F,
        value = (volume * 100).roundToInt() / 100F, // must be a multiplier of step size.
        labelFormatter = { "${(it * 100).roundToInt()}%" },
        changeListener = { playbackServiceController.setSoundVolume(soundInfo.id, it) },
      )

      positiveButton(R.string.okay)
    }
  }

  private fun openEditor(uri: Uri) {
    val name = requireContext().contentResolver
      .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    val args = UserSoundEditorFragmentArgs(UUID.randomUUID().toString(), UserSoundDto.Kind.IMPORT, uri.toString(), name)
    mainNavController.navigate(R.id.user_sound_editor, args.toBundle())
  }

  private fun snackBarAnchorView(): View? {
    return activity?.findViewById<View?>(R.id.playback_controller)
      ?.takeIf { it.isVisible }
  }
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
  soundRepository: SoundRepository,
  private val presetRepository: PresetRepository,
  settingsRepository: SettingsRepository,
  playbackServiceController: SoundPlaybackService.Controller,
) : ViewModel() {

  val isPlaying: StateFlow<Boolean> = playbackServiceController.getState()
    .map { it != SoundPlayerManager.State.STOPPING && it != SoundPlayerManager.State.STOPPED }
    .stateIn(viewModelScope, SharingStarted.Eagerly, false)

  internal val soundStates: StateFlow<Map<String, SoundPlayer.State>> = playbackServiceController
    .getSoundStates()
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

  internal val soundVolumes: StateFlow<Map<String, Float>> = playbackServiceController
    .getSoundVolumes()
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

  val libraryItems: StateFlow<List<LibraryListItem>> = soundRepository.listInfo().map { sounds ->
    val soundsByGroup = sounds.groupBy { it.group }
    SoundGroup.entries.flatMap { group ->
      val groupSounds = soundsByGroup[group].orEmpty()
      val header = LibraryListItem(R.layout.library_sound_group_list_item, group = group)
      when {
        group == SoundGroup.USER && groupSounds.isEmpty() ->
          listOf(header, LibraryListItem(R.layout.library_user_sounds_empty_item))

        groupSounds.isEmpty() -> emptyList()

        else -> listOf(header) + groupSounds.map { LibraryListItem(R.layout.library_sound_list_item, soundInfo = it) }
      }
    }
  }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val isSavePresetButtonVisible: StateFlow<Boolean> = playbackServiceController.getCurrentPreset()
    .combine(isPlaying) { preset, isPlaying -> preset == null && isPlaying }
    .stateIn(viewModelScope, SharingStarted.Eagerly, false)

  internal val isLibraryIconsEnabled: StateFlow<Boolean> = settingsRepository
    .shouldDisplaySoundIconsAsFlow()
    .stateIn(viewModelScope, SharingStarted.Eagerly, false)

  internal suspend fun doesPresetExistByName(name: String): Boolean {
    return presetRepository.existsByName(name)
  }
}

class LibraryListAdapter(
  private val layoutInflater: LayoutInflater,
  private val viewController: SoundViewHolder.ViewController,
) : RecyclerView.Adapter<LibraryListItemViewHolder>() {

  private var libraryItems = emptyList<LibraryListItem>()
  private var soundStates = emptyMap<String, SoundPlayer.State>()
  private var soundVolumes = emptyMap<String, Float>()
  private var isIconsEnabled = false

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LibraryListItemViewHolder {
    return when (viewType) {
      R.layout.library_sound_group_list_item -> {
        val binding = LibrarySoundGroupListItemBinding.inflate(layoutInflater, parent, false)
        SoundGroupViewHolder(binding, viewController)
      }

      R.layout.library_user_sounds_empty_item -> {
        UserSoundsEmptyViewHolder(LibraryUserSoundsEmptyItemBinding.inflate(layoutInflater, parent, false))
      }

      R.layout.library_sound_list_item -> {
        val binding = LibrarySoundListItemBinding.inflate(layoutInflater, parent, false)
        SoundViewHolder(binding, viewController)
      }

      else -> throw IllegalArgumentException("unknown view type: $viewType")
    }
  }

  override fun getItemCount(): Int {
    return libraryItems.size
  }

  override fun getItemViewType(position: Int): Int {
    return libraryItems[position].layoutId
  }

  override fun onBindViewHolder(holder: LibraryListItemViewHolder, position: Int) {
    val soundId = libraryItems[position].soundInfo?.id
    holder.bind(
      libraryItems[position],
      soundStates[soundId] ?: SoundPlayer.State.STOPPED,
      soundVolumes[soundId] ?: 1F,
      isIconsEnabled,
    )
  }

  fun setIconsEnabled(enabled: Boolean) {
    if (isIconsEnabled == enabled) {
      return
    }

    isIconsEnabled = enabled
    notifyItemRangeChanged(0, libraryItems.size)
  }

  fun setLibraryItems(items: List<LibraryListItem>) {
    if (libraryItems.isNotEmpty()) {
      val removedCount = libraryItems.size
      libraryItems = emptyList()
      notifyItemRangeRemoved(0, removedCount)
    }

    libraryItems = items
    notifyItemRangeInserted(0, items.size)
  }

  fun setSoundStates(states: Map<String, SoundPlayer.State>) {
    val oldStates = soundStates
    soundStates = states
    for (i in libraryItems.indices) {
      val soundId = libraryItems[i].soundInfo?.id ?: continue
      val oldState = oldStates[soundId]
      val newState = states[soundId]
      if (oldState != newState) {
        notifyItemChanged(i)
      }
    }
  }

  fun setSoundVolumes(volumes: Map<String, Float>) {
    val oldVolumes = soundVolumes
    soundVolumes = volumes
    for (i in libraryItems.indices) {
      val soundId = libraryItems[i].soundInfo?.id ?: continue
      val oldVolume = oldVolumes[soundId]
      val newVolume = volumes[soundId]
      if (oldVolume != newVolume) {
        notifyItemChanged(i)
      }
    }
  }
}

abstract class LibraryListItemViewHolder(view: View) : RecyclerView.ViewHolder(view) {

  fun bind(
    item: LibraryListItem,
    soundState: SoundPlayer.State,
    soundVolume: Float,
    isIconsEnabled: Boolean,
  ) {
    if (item.group != null) {
      bind(item.group)
    }

    if (item.soundInfo != null) {
      bind(
        item.soundInfo,
        soundState,
        soundVolume,
        isIconsEnabled,
      )
    }
  }

  abstract fun bind(soundGroup: SoundGroup)

  abstract fun bind(
    soundInfo: SoundInfo,
    soundState: SoundPlayer.State,
    soundVolume: Float,
    isIconsEnabled: Boolean,
  )
}

class SoundGroupViewHolder(
  private val binding: LibrarySoundGroupListItemBinding,
  controller: SoundViewHolder.ViewController,
) : LibraryListItemViewHolder(binding.root) {

  init {
    binding.add.setOnClickListener { controller.onAddSoundClicked(it) }
  }

  override fun bind(soundGroup: SoundGroup) {
    binding.title.setText(soundGroup.titleRes)
    binding.add.isVisible = soundGroup == SoundGroup.USER
  }

  override fun bind(
    soundInfo: SoundInfo,
    soundState: SoundPlayer.State,
    soundVolume: Float,
    isIconsEnabled: Boolean,
  ) {
    throw UnsupportedOperationException()
  }
}

class UserSoundsEmptyViewHolder(binding: LibraryUserSoundsEmptyItemBinding) : LibraryListItemViewHolder(binding.root) {

  override fun bind(soundGroup: SoundGroup) {
    throw UnsupportedOperationException()
  }

  override fun bind(
    soundInfo: SoundInfo,
    soundState: SoundPlayer.State,
    soundVolume: Float,
    isIconsEnabled: Boolean,
  ) {
    throw UnsupportedOperationException()
  }
}

class SoundViewHolder(
  private val binding: LibrarySoundListItemBinding,
  private val controller: ViewController,
) : LibraryListItemViewHolder(binding.root) {

  private lateinit var soundInfo: SoundInfo
  private var soundState = SoundPlayer.State.STOPPED
  private var soundVolume = 1F

  init {
    binding.info.setOnClickListener { controller.onSoundInfoClicked(soundInfo) }
    binding.play.setOnClickListener {
      if (soundState == SoundPlayer.State.STOPPING || soundState == SoundPlayer.State.STOPPED) {
        controller.onSoundPlayClicked(soundInfo)
      } else {
        controller.onSoundStopClicked(soundInfo)
      }
    }

    binding.volume.setOnClickListener {
      controller.onSoundVolumeClicked(soundInfo, soundVolume)
    }
  }

  override fun bind(soundGroup: SoundGroup) {
    throw UnsupportedOperationException()
  }

  override fun bind(
    soundInfo: SoundInfo,
    soundState: SoundPlayer.State,
    soundVolume: Float,
    isIconsEnabled: Boolean,
  ) {
    this.soundInfo = soundInfo
    this.soundState = soundState
    this.soundVolume = soundVolume

    binding.bufferingIndicator.isInvisible = soundState != SoundPlayer.State.BUFFERING
    binding.title.text = binding.root.context.getString(soundInfo.name)
    binding.title.contentDescription = soundInfo.pack?.let {
      binding.root.context.getString(R.string.sound_title_with_pack, binding.title.text, it)
    }

    binding.title.setCompoundDrawablesRelativeWithIntrinsicBounds(
      0,
      0,
      if (soundInfo.pack == null) 0 else R.drawable.round_inventory_18,
      0,
    )
    binding.icon.isVisible = isIconsEnabled
    binding.icon.setImageResource(soundInfo.iconRes)

    binding.play.setIconResource(
      if (soundState == SoundPlayer.State.STOPPING || soundState == SoundPlayer.State.STOPPED) {
        R.drawable.round_play_arrow_24
      } else {
        R.drawable.round_stop_24
      },
    )

    @SuppressLint("SetTextI18n")
    binding.volume.text = "${(soundVolume * 100).roundToInt()}%"
  }

  interface ViewController {
    fun onAddSoundClicked(anchor: View)
    fun onSoundInfoClicked(soundInfo: SoundInfo)
    fun onSoundPlayClicked(soundInfo: SoundInfo)
    fun onSoundStopClicked(soundInfo: SoundInfo)
    fun onSoundVolumeClicked(soundInfo: SoundInfo, volume: Float)
  }
}

data class LibraryListItem(
  @LayoutRes val layoutId: Int,
  val group: SoundGroup? = null,
  val soundInfo: SoundInfo? = null,
)
