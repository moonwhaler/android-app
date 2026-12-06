package com.nordinary.hush.activity

import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import com.nordinary.hush.R
import com.nordinary.hush.databinding.MainActivityBinding
import com.nordinary.hush.fragment.HomeFragmentArgs
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.service.SoundPlaybackService
import com.nordinary.hush.widget.SnackBar
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

  companion object {
    /**
     * If set, the activity navigates to the given destination in the home fragment. The value is a
     * reference id to a destination inside the home navigation graph.
     */
    internal const val EXTRA_HOME_DESTINATION = "homeDestination"

    /**
     * If set, the activity uses the given value as navigation args to the destination specified by
     * [EXTRA_HOME_DESTINATION]. The value is a [Bundle].
     */
    internal const val EXTRA_HOME_DESTINATION_ARGS = "homeDestinationArgs"
  }

  private lateinit var binding: MainActivityBinding
  private lateinit var navController: NavController

  @set:Inject
  internal lateinit var playbackServiceController: SoundPlaybackService.Controller

  @set:Inject
  internal lateinit var presetRepository: PresetRepository

  /**
   * indicates whether the activity was delivered a new intent since it was last resumed.
   */
  private var hasNewIntent = false
  private val settingsRepository by lazy {
    EntryPointAccessors.fromApplication(application, HiltEntryPoint::class.java)
      .settingsRepository()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    AppCompatDelegate.setDefaultNightMode(settingsRepository.getAppThemeAsNightMode())
    super.onCreate(savedInstanceState)
    binding = MainActivityBinding.inflate(layoutInflater)
    setContentView(binding.root)
    ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
      view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
      WindowInsetsCompat.CONSUMED
    }

    val navHostFragment = requireNotNull(binding.mainNavHostFragment.getFragment<NavHostFragment>())
    navController = navHostFragment.navController
    setupActionBarWithNavController(navController, AppBarConfiguration(navController.graph))
    hasNewIntent = true
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (!navController.handleDeepLink(intent)) {
      hasNewIntent = true
    }
  }

  override fun onResume() {
    super.onResume()

    // handle the new intent here since onResume() is guaranteed to be called after onNewIntent().
    // https://developer.android.com/reference/android/app/Activity#onNewIntent(android.content.Intent)
    if (!hasNewIntent) {
      return
    }

    hasNewIntent = false
    val dataString = intent.dataString ?: ""
    when {
      intent.hasExtra(EXTRA_HOME_DESTINATION) -> {
        val args = HomeFragmentArgs(
          navDestination = intent.getIntExtra(EXTRA_HOME_DESTINATION, 0),
          navDestinationArgs = intent.getBundleExtra(EXTRA_HOME_DESTINATION_ARGS),
        ).toBundle()

        navController.navigate(R.id.home, args)
      }

      Intent.ACTION_APPLICATION_PREFERENCES == intent.action -> {
        navController.navigate(R.id.settings)
      }

      AlarmClock.ACTION_SHOW_ALARMS == intent.action -> {
        navController.navigate(R.id.home, HomeFragmentArgs(R.id.alarms).toBundle())
      }

      Intent.ACTION_VIEW == intent.action &&
        dataString.startsWith("${PresetRepository.URI_SCHEME}://${PresetRepository.URI_AUTHORITY_PRESET}") -> {
        val preset = presetRepository.readFromUrl(dataString)
        if (preset != null) {
          playbackServiceController.playPreset(preset)
        } else {
          SnackBar.error(binding.mainNavHostFragment, R.string.preset_url_invalid)
            .setAnchorView(findSnackBarAnchorView())
            .show()
        }
      }
    }
  }

  override fun onSupportNavigateUp(): Boolean {
    return navController.navigateUp() || super.onSupportNavigateUp()
  }

  fun findSnackBarAnchorView(): View? {
    return findViewById(R.id.bottom_nav)
  }

  @EntryPoint
  @InstallIn(SingletonComponent::class)
  interface HiltEntryPoint {
    fun settingsRepository(): SettingsRepository
  }
}
