package com.nordinary.hush.fragment

import android.os.Bundle
import android.text.TextUtils
import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.text.HtmlCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.navArgs
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nordinary.hush.R
import com.nordinary.hush.databinding.LibrarySoundInfoFragmentBinding
import com.nordinary.hush.ext.showSuccessSnackBar
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.getString
import com.nordinary.hush.repository.PresetSoundRemover
import com.nordinary.hush.repository.UserSoundRepository
import com.nordinary.hush.service.SoundPlaybackService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class LibrarySoundInfoFragment : BottomSheetDialogFragment() {

  @set:Inject
  internal lateinit var userSoundRepository: UserSoundRepository

  @set:Inject
  internal lateinit var presetSoundRemover: PresetSoundRemover

  @set:Inject
  internal lateinit var playbackServiceController: SoundPlaybackService.Controller

  private lateinit var binding: LibrarySoundInfoFragmentBinding
  private val args: LibrarySoundInfoFragmentArgs by navArgs()

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    binding = LibrarySoundInfoFragmentBinding.inflate(inflater, container, false)
    return binding.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    val info = args.info
    val isUserSound = info.group == SoundGroup.USER
    binding.name.text = requireContext().getString(info.name)
    binding.description.text = requireContext().getString(info.description)
    binding.pack.isVisible = info.pack != null
    binding.pack.text = info.pack?.let { getString(R.string.sound_from_pack, it) }
    binding.generated.isVisible = !isUserSound && info.credits.isEmpty()
    binding.credits.isVisible = info.credits.isNotEmpty()
    info.credits.forEach { credit ->
      binding.credits.addView(
        TextView(requireContext(), null, 0, R.style.Widget_App_LibrarySoundInfo_Credit).apply {
          val html = getString(
            R.string.sound_credit_html,
            credit.url,
            TextUtils.htmlEncode(credit.title),
            TextUtils.htmlEncode(credit.author),
            credit.licenseUrl,
            TextUtils.htmlEncode(credit.license),
          )
          text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
          movementMethod = LinkMovementMethod.getInstance()
        },
      )
    }

    binding.rename.isVisible = isUserSound
    binding.delete.isVisible = isUserSound
    binding.rename.setOnClickListener { showRenameDialog(info) }
    binding.delete.setOnClickListener { lifecycleScope.launch { showDeleteDialog(info) } }
    binding.dismiss.setOnClickListener { dismiss() }
  }

  private fun showRenameDialog(info: SoundInfo) {
    DialogFragment.show(childFragmentManager) {
      title(R.string.rename)
      val nameGetter = input(
        hintRes = R.string.name,
        preFillValue = requireContext().getString(info.name),
        validator = { if (it.isBlank()) R.string.user_sound_name_missing else 0 },
      )

      negativeButton(R.string.cancel)
      positiveButton(R.string.save) { rename(info, nameGetter.invoke()) }
    }
  }

  private suspend fun showDeleteDialog(info: SoundInfo) {
    val presets = presetSoundRemover.presetsUsing(setOf(info.id))
    DialogFragment.show(childFragmentManager) {
      title(getString(R.string.user_sound_delete_title, requireContext().getString(info.name)))
      if (presets.isEmpty()) {
        message(R.string.user_sound_delete_message)
      } else {
        message(R.string.user_sound_delete_message_presets, presets.joinToString { it.name })
      }

      negativeButton(R.string.cancel)
      positiveButton(R.string.delete) { delete(info) }
    }
  }

  private fun rename(info: SoundInfo, name: String) {
    val maxLength = resources.getInteger(R.integer.user_sound_name_max_length)
    lifecycleScope.launch {
      userSoundRepository.rename(info.id, name.trim().take(maxLength))
      dismiss()
    }
  }

  private fun delete(info: SoundInfo) {
    lifecycleScope.launch {
      playbackServiceController.stopSound(info.id)
      userSoundRepository.delete(info.id)
      showSuccessSnackBar(R.string.user_sound_deleted)
      dismiss()
    }
  }
}
