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
import androidx.navigation.fragment.navArgs
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nordinary.hush.R
import com.nordinary.hush.databinding.LibrarySoundInfoFragmentBinding
import com.nordinary.hush.models.getString

class LibrarySoundInfoFragment : BottomSheetDialogFragment() {

  private lateinit var binding: LibrarySoundInfoFragmentBinding
  private val args: LibrarySoundInfoFragmentArgs by navArgs()

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    binding = LibrarySoundInfoFragmentBinding.inflate(inflater, container, false)
    return binding.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    val info = args.info
    binding.name.text = requireContext().getString(info.name)
    binding.description.text = requireContext().getString(info.description)
    binding.generated.isVisible = info.credits.isEmpty()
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

    binding.dismiss.setOnClickListener { dismiss() }
  }
}
