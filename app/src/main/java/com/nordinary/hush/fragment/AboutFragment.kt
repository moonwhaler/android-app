package com.nordinary.hush.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.Navigation
import com.mikepenz.aboutlibraries.LibsBuilder
import com.mikepenz.aboutlibraries.LibsConfiguration
import com.mikepenz.aboutlibraries.entity.Library
import com.mikepenz.aboutlibraries.util.SpecialButton
import com.nordinary.hush.BuildConfig
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.ext.startCustomTab
import dagger.hilt.android.AndroidEntryPoint
import mehdi.sakout.aboutpage.AboutPage
import mehdi.sakout.aboutpage.Element
import javax.inject.Inject

@AndroidEntryPoint
class AboutFragment : Fragment(), LibsConfiguration.LibsListener {

  @set:Inject
  internal lateinit var soundLibrary: SoundLibrary

  private val mainNavController by lazy {
    Navigation.findNavController(requireActivity(), R.id.main_nav_host_fragment)
  }

  override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
    return AboutPage(context).run {
      setImage(R.mipmap.ic_launcher_round)
      setDescription(getString(R.string.app_description))
      addItem(
        buildElement(
          R.drawable.round_code_24,
          "v${BuildConfig.VERSION_NAME}",
          getString(R.string.app_github_url),
        ),
      )

      addItem(
        buildElement(
          R.drawable.round_shield_outline_24,
          R.string.app_license,
          R.string.app_license_url,
        ),
      )

      addItem(
        buildElement(
          R.drawable.github_24,
          mehdi.sakout.aboutpage.R.string.about_github,
          R.string.app_github_url,
        ).apply { skipTint = true },
      )

      addGroup(getString(R.string.based_on))
      addItem(
        buildElement(
          R.drawable.round_copyright_24,
          getString(R.string.upstream_copyright),
          getString(R.string.upstream_github_url),
        ),
      )

      val entries = soundLibrary.entries.value ?: SoundCatalog.entries
      val credits = entries.flatMap { it.info.credits }.distinctBy { it.url }
      if (credits.isNotEmpty()) addGroup(getString(R.string.sound_recordings))
      credits.forEach { credit ->
        addItem(
          buildElement(
            R.drawable.round_copyright_24,
            getString(R.string.sound_credit, credit.title, credit.author, credit.license),
            credit.url,
          ),
        )
      }

      addGroup(getString(R.string.third_party_attributions))
      addItem(
        buildElement(R.drawable.round_shield_outline_24, getString(R.string.oss_licenses)) {
          val data = LibsBuilder().withListener(this@AboutFragment)
          mainNavController.navigate(R.id.oss_licenses, bundleOf("data" to data))
        },
      )

      addItem(
        buildElement(
          R.drawable.launcher_24,
          "white noise icon by Juraj Sedlák",
          "https://thenounproject.com/term/white-noise/1287855/",
        ),
      )

      addItem(
        buildElement(
          R.drawable.ecosystem_200,
          "Ecosystem icon by Made x Made",
          "https://thenounproject.com/term/ecosystem/2318259",
        ),
      )

      addItem(
        buildElement(
          R.drawable.equalizer_200,
          "Equalizer icon by Souvik Bhattacharjee",
          "https://thenounproject.com/term/equalizer/1596234",
        ),
      )

      addItem(
        buildElement(
          R.drawable.sleeping_200,
          "Sleeping icon by Koson Rattanaphan, TH",
          "https://thenounproject.com/term/sleeping/3434765",
        ),
      )

      create()
    }
  }

  private fun buildElement(
    @DrawableRes iconId: Int,
    @StringRes titleResId: Int,
    @StringRes urlResId: Int,
  ): Element {
    return buildElement(iconId, getString(titleResId), getString(urlResId))
  }

  private fun buildElement(@DrawableRes iconId: Int, title: String, url: String): Element {
    return buildElement(iconId, title) { it.context.startCustomTab(url) }
  }

  private fun buildElement(
    @DrawableRes iconId: Int,
    title: String,
    clickListener: View.OnClickListener,
  ): Element {
    return Element(title, iconId)
      .setAutoApplyIconTint(true)
      .setOnClickListener(clickListener)
  }

  override fun onExtraClicked(v: View, specialButton: SpecialButton): Boolean {
    return false
  }

  override fun onIconClicked(v: View) {
  }

  override fun onIconLongClicked(v: View): Boolean {
    return false
  }

  override fun onLibraryAuthorClicked(v: View, library: Library): Boolean {
    return onLibraryContentClicked(v, library)
  }

  override fun onLibraryAuthorLongClicked(v: View, library: Library): Boolean {
    return onLibraryAuthorClicked(v, library)
  }

  override fun onLibraryBottomClicked(v: View, library: Library): Boolean {
    if (library.licenses.size == 1) {
      val url = library.licenses.first().url ?: return false
      context?.startCustomTab(url)
      return true
    }

    return false
  }

  override fun onLibraryBottomLongClicked(v: View, library: Library): Boolean {
    return onLibraryBottomClicked(v, library)
  }

  override fun onLibraryContentClicked(v: View, library: Library): Boolean {
    val website = library.website ?: return false
    context?.startCustomTab(website)
    return true
  }

  override fun onLibraryContentLongClicked(v: View, library: Library): Boolean {
    return onLibraryContentClicked(v, library)
  }
}
