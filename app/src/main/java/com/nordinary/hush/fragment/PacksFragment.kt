package com.nordinary.hush.fragment

import android.content.Context
import android.net.ConnectivityManager
import android.os.Bundle
import android.text.format.Formatter
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nordinary.hush.R
import com.nordinary.hush.databinding.PackListItemBinding
import com.nordinary.hush.databinding.PacksFragmentBinding
import com.nordinary.hush.databinding.PacksHeaderItemBinding
import com.nordinary.hush.ext.launchAndRepeatOnStarted
import com.nordinary.hush.ext.showErrorSnackBar
import com.nordinary.hush.ext.showSuccessSnackBar
import com.nordinary.hush.net.HttpStatusException
import com.nordinary.hush.packs.IndexPack
import com.nordinary.hush.packs.InstalledPack
import com.nordinary.hush.packs.InvalidPackException
import com.nordinary.hush.packs.NoPackInReleaseException
import com.nordinary.hush.packs.NotEnoughSpaceException
import com.nordinary.hush.packs.PackCatalog
import com.nordinary.hush.packs.PackDownload
import com.nordinary.hush.packs.PackInstaller
import com.nordinary.hush.packs.PackRepository
import com.nordinary.hush.packs.PackSource
import com.nordinary.hush.packs.RepoPack
import com.nordinary.hush.repository.PresetSoundRemover
import com.nordinary.hush.service.SoundPlaybackService
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@AndroidEntryPoint
class PacksFragment : Fragment() {

  @set:Inject
  internal lateinit var playbackServiceController: SoundPlaybackService.Controller

  @set:Inject
  internal lateinit var presetSoundRemover: PresetSoundRemover

  private lateinit var binding: PacksFragmentBinding
  private val viewModel: PacksViewModel by viewModels()

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    binding = PacksFragmentBinding.inflate(inflater, container, false)
    return binding.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    val adapter = PacksAdapter(
      onAddFromGitHub = ::showAddFromGitHubDialog,
      onPrimary = ::onPrimaryClicked,
      onSecondary = ::onSecondaryClicked,
    )

    binding.list.adapter = adapter
    binding.retry.setOnClickListener { viewModel.loadIndex() }
    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.items.collect { adapter.submitList(listOf(null) + it) }
    }

    viewLifecycleOwner.launchAndRepeatOnStarted {
      viewModel.indexState.collect { state ->
        binding.progress.isVisible = state == PacksViewModel.IndexState.LOADING
        binding.indexFailed.isVisible = state == PacksViewModel.IndexState.FAILED
      }
    }
  }

  private fun onPrimaryClicked(item: PackItem) {
    val state = item.installState
    when {
      state is PackInstaller.State.AwaitingConfirmation -> viewModel.installer.confirm(item.key)
      state is PackInstaller.State.Failed || item.download != null -> item.download?.let(::install)
    }
  }

  private fun onSecondaryClicked(item: PackItem) {
    when {
      item.installState != null -> viewModel.installer.cancel(item.key)
      item.installed != null -> lifecycleScope.launch { showRemoveDialog(item.installed) }
    }
  }

  private fun install(download: PackDownload) {
    val isMetered = requireContext().getSystemService<ConnectivityManager>()?.isActiveNetworkMetered == true
    if (!isMetered || download.size <= METERED_CONFIRMATION_BYTES) {
      viewModel.installer.install(download)
      return
    }

    DialogFragment.show(childFragmentManager) {
      title(R.string.packs_metered_title)
      message(R.string.packs_metered_message, Formatter.formatShortFileSize(requireContext(), download.size))
      negativeButton(R.string.cancel)
      positiveButton(R.string.packs_download) { viewModel.installer.install(download) }
    }
  }

  private fun showAddFromGitHubDialog() {
    DialogFragment.show(childFragmentManager) {
      title(R.string.packs_add_from_github)
      val urlGetter = input(
        hintRes = R.string.packs_repository_url,
        type = android.text.InputType.TYPE_TEXT_VARIATION_URI,
        validator = { if (it.trim().startsWith("https://github.com/")) 0 else R.string.packs_invalid_url },
      )

      negativeButton(R.string.cancel)
      positiveButton(R.string.packs_look_up) { lookUp(urlGetter.invoke()) }
    }
  }

  private fun lookUp(url: String) {
    lifecycleScope.launch {
      val pack = try {
        viewModel.lookUp(url)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        showErrorSnackBar(errorText(requireContext(), e))
        return@launch
      }

      showRepoPackDialog(pack)
    }
  }

  private fun showRepoPackDialog(pack: RepoPack) {
    DialogFragment.show(childFragmentManager) {
      title(getString(R.string.packs_repo_title, pack.name))
      val size = if (pack.size > 0) Formatter.formatShortFileSize(requireContext(), pack.size) else "?"
      message(R.string.packs_repo_message, pack.repoUrl, size)
      if (pack.sha256 == null) message(R.string.packs_repo_no_checksum)
      negativeButton(R.string.cancel)
      positiveButton(R.string.packs_install) { install(viewModel.download(pack)) }
    }
  }

  private suspend fun showRemoveDialog(installed: InstalledPack) {
    val presets = presetSoundRemover.presetsUsing(installed.soundIds)
    DialogFragment.show(childFragmentManager) {
      title(getString(R.string.packs_remove_title, installed.pack.name))
      if (presets.isEmpty()) {
        message(R.string.packs_remove_message)
      } else {
        message(R.string.packs_remove_message_presets, presets.joinToString { it.name })
      }

      negativeButton(R.string.cancel)
      positiveButton(R.string.packs_remove) { remove(installed) }
    }
  }

  private fun remove(installed: InstalledPack) {
    lifecycleScope.launch {
      installed.soundIds.forEach(playbackServiceController::stopSound)
      viewModel.packRepository.remove(installed.pack.id)
      showSuccessSnackBar(R.string.packs_removed)
    }
  }

  private companion object {
    const val METERED_CONFIRMATION_BYTES = 20L * 1024 * 1024
  }
}

@HiltViewModel
class PacksViewModel @Inject constructor(
  private val catalog: PackCatalog,
  val packRepository: PackRepository,
  val installer: PackInstaller,
) : ViewModel() {

  private val indexStateFlow = MutableStateFlow(IndexState.LOADING)
  val indexState: StateFlow<IndexState> = indexStateFlow

  private val indexPacks = MutableStateFlow<List<IndexPack>>(emptyList())
  private val repoPacks = MutableStateFlow<Map<String, RepoPack>>(emptyMap())

  val items: StateFlow<List<PackItem>> = combine(
    indexPacks,
    repoPacks,
    packRepository.installed,
    installer.states,
  ) { index, repos, installed, states -> buildItems(index, repos, installed, states) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  init {
    loadIndex()
  }

  fun loadIndex() {
    indexStateFlow.value = IndexState.LOADING
    viewModelScope.launch {
      try {
        indexPacks.value = catalog.index()
        indexStateFlow.value = IndexState.LOADED
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "loadIndex: failed", e)
        indexStateFlow.value = IndexState.FAILED
      }

      checkRepoUpdates()
    }
  }

  suspend fun lookUp(url: String): RepoPack {
    return catalog.latestRelease(url).also { pack -> repoPacks.value += pack.repoUrl to pack }
  }

  fun download(pack: RepoPack) = PackDownload(
    key = pack.repoUrl,
    packId = null,
    url = pack.url,
    sha256 = pack.sha256,
    size = pack.size,
    source = PackSource(pack.repoUrl, pack.assetId),
  )

  private suspend fun checkRepoUpdates() {
    packRepository.installed.first().mapNotNull { it.source.repoUrl }.forEach { url ->
      try {
        lookUp(url)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "checkRepoUpdates: $url", e)
      }
    }
  }

  private fun buildItems(
    index: List<IndexPack>,
    repos: Map<String, RepoPack>,
    installed: List<InstalledPack>,
    states: Map<String, PackInstaller.State>,
  ): List<PackItem> {
    val installedItems = installed.map { pack ->
      val repoUrl = pack.source.repoUrl
      val update = if (repoUrl == null) {
        index.firstOrNull { it.id == pack.pack.id && it.version > pack.pack.version }?.let(::indexDownload)
      } else {
        repos[repoUrl]?.takeIf { it.assetId != pack.source.assetId }?.let(::download)
      }

      val key = repoUrl ?: pack.pack.id
      PackItem(
        key = key,
        name = pack.pack.name,
        author = pack.pack.author,
        description = pack.pack.description,
        sounds = pack.pack.sounds.size,
        size = -1,
        licenses = pack.pack.sounds.flatMap { it.credits }.map { it.license }.distinct(),
        installed = pack,
        download = update,
        installState = states[key],
      )
    }

    val installedKeys = installedItems.mapTo(HashSet()) { it.key }
    val available = index.filter { it.id !in installedKeys }.map { pack ->
      PackItem(
        key = pack.id,
        name = pack.name,
        author = pack.author,
        description = pack.description,
        sounds = pack.sounds,
        size = pack.size,
        licenses = pack.licenses,
        installed = null,
        download = indexDownload(pack),
        installState = states[pack.id],
      )
    }

    val pendingRepos = repos.values.filter { it.repoUrl !in installedKeys && states[it.repoUrl] != null }.map { pack ->
      PackItem(
        key = pack.repoUrl,
        name = pack.name,
        author = pack.repoUrl.removePrefix("https://github.com/"),
        description = "",
        sounds = 0,
        size = pack.size,
        licenses = emptyList(),
        installed = null,
        download = download(pack),
        installState = states[pack.repoUrl],
      )
    }

    return installedItems + pendingRepos + available
  }

  private fun indexDownload(pack: IndexPack) = PackDownload(
    key = pack.id,
    packId = pack.id,
    url = pack.url,
    sha256 = pack.sha256,
    size = pack.size,
    source = PackSource.INDEX,
  )

  enum class IndexState { LOADING, LOADED, FAILED }

  private companion object {
    const val LOG_TAG = "PacksViewModel"
  }
}

/**
 * A pack on the packs screen: installed, available in the index, or being installed from a
 * repository. [download] installs or updates it.
 */
data class PackItem(
  val key: String,
  val name: String,
  val author: String,
  val description: String,
  val sounds: Int,
  val size: Long,
  val licenses: List<String>,
  val installed: InstalledPack?,
  val download: PackDownload?,
  val installState: PackInstaller.State?,
)

fun errorText(context: Context, error: Throwable): String = when (error) {
  is HttpStatusException -> context.getString(R.string.online_error_http, error.status)
  is NoPackInReleaseException -> context.getString(R.string.packs_error_no_pack)
  is NotEnoughSpaceException -> context.getString(R.string.packs_error_space)
  is InvalidPackException -> context.getString(R.string.packs_error_invalid)
  is IllegalArgumentException -> context.getString(R.string.packs_invalid_url)
  else -> context.getString(R.string.online_error_offline)
}

private class PacksAdapter(
  private val onAddFromGitHub: () -> Unit,
  private val onPrimary: (PackItem) -> Unit,
  private val onSecondary: (PackItem) -> Unit,
) : ListAdapter<PackItem?, RecyclerView.ViewHolder>(DIFF) {

  override fun getItemViewType(position: Int) = if (getItem(position) == null) TYPE_HEADER else TYPE_PACK

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
    val inflater = LayoutInflater.from(parent.context)
    return if (viewType == TYPE_HEADER) {
      val binding = PacksHeaderItemBinding.inflate(inflater, parent, false)
      binding.addFromGithub.setOnClickListener { onAddFromGitHub() }
      object : RecyclerView.ViewHolder(binding.root) {}
    } else {
      PackViewHolder(PackListItemBinding.inflate(inflater, parent, false))
    }
  }

  override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
    if (holder is PackViewHolder) holder.bind(requireNotNull(getItem(position)))
  }

  private inner class PackViewHolder(private val binding: PackListItemBinding) : RecyclerView.ViewHolder(binding.root) {

    fun bind(item: PackItem) {
      val context = binding.root.context
      binding.name.text = item.name
      binding.author.text = item.author
      binding.author.isVisible = item.author.isNotEmpty()
      binding.description.text = item.description
      binding.description.isVisible = item.description.isNotEmpty()
      binding.meta.text = listOfNotNull(
        item.sounds.takeIf { it > 0 }?.let { context.resources.getQuantityString(R.plurals.packs_sound_count, it, it) },
        item.size.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
        item.licenses.takeIf { it.isNotEmpty() }?.joinToString(),
      ).joinToString(" · ")

      val state = item.installState
      binding.progress.isVisible = state is PackInstaller.State.Downloading || state == PackInstaller.State.Verifying
      binding.progress.isIndeterminate = state !is PackInstaller.State.Downloading || state.total <= 0
      if (state is PackInstaller.State.Downloading && state.total > 0) {
        binding.progress.setProgressCompat((state.written * 100F / state.total).roundToInt(), true)
      }

      binding.status.text = when (state) {
        is PackInstaller.State.Downloading -> context.getString(
          R.string.packs_downloading,
          Formatter.formatShortFileSize(context, state.written),
        )

        PackInstaller.State.Verifying -> context.getString(R.string.packs_verifying)

        is PackInstaller.State.AwaitingConfirmation -> listOfNotNull(
          context.getString(R.string.packs_confirm_replace).takeIf { state.replacesOtherSource },
          state.affectedPresets.takeIf { it.isNotEmpty() }
            ?.let { context.getString(R.string.packs_confirm_presets, it.joinToString()) },
        ).joinToString(" ")

        is PackInstaller.State.Failed -> errorText(context, state.error)

        null -> item.installed?.let { context.getString(R.string.packs_installed_version, it.pack.version) }
      }

      binding.status.isVisible = !binding.status.text.isNullOrEmpty()
      binding.primary.text = when {
        state is PackInstaller.State.AwaitingConfirmation -> context.getString(R.string.packs_continue)
        state is PackInstaller.State.Failed -> context.getString(R.string.packs_retry)
        item.installed != null -> context.getString(R.string.packs_update)
        else -> context.getString(R.string.packs_install)
      }

      binding.primary.isVisible = when (state) {
        is PackInstaller.State.AwaitingConfirmation, is PackInstaller.State.Failed -> true
        null -> item.download != null
        else -> false
      }

      binding.secondary.text = context.getString(if (state == null) R.string.packs_remove else R.string.cancel)
      binding.secondary.isVisible = state != null || item.installed != null
      binding.primary.setOnClickListener { onPrimary(item) }
      binding.secondary.setOnClickListener { onSecondary(item) }
    }
  }

  private companion object {
    const val TYPE_HEADER = 0
    const val TYPE_PACK = 1

    val DIFF = object : DiffUtil.ItemCallback<PackItem?>() {
      override fun areItemsTheSame(oldItem: PackItem, newItem: PackItem) = oldItem.key == newItem.key
      override fun areContentsTheSame(oldItem: PackItem, newItem: PackItem) = oldItem == newItem
    }
  }
}
