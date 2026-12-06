package com.nordinary.hush.activity

import android.content.Intent
import android.content.pm.ShortcutManager
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.nordinary.hush.R
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.service.SoundPlaybackService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class PresetShortcutHandlerActivity : AppCompatActivity() {

  companion object {
    const val EXTRA_PRESET_ID = "preset_id"
    const val EXTRA_SHORTCUT_ID = "shortcut_id"
  }

  @set:Inject
  internal lateinit var presetRepository: PresetRepository

  @set:Inject
  internal lateinit var playbackServiceController: SoundPlaybackService.Controller

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val presetId = intent.getStringExtra(EXTRA_PRESET_ID)
    if (presetId == null) {
      finish()
      return
    }

    Intent(this, MainActivity::class.java)
      .putExtra(MainActivity.EXTRA_HOME_DESTINATION, R.id.presets)
      .also { startActivity(it) }

    intent.getStringExtra(EXTRA_SHORTCUT_ID)?.also {
      getSystemService(ShortcutManager::class.java).reportShortcutUsed(it)
    }

    lifecycleScope.launch {
      val preset = presetRepository.get(presetId)
      if (preset == null) {
        Toast.makeText(
          this@PresetShortcutHandlerActivity,
          R.string.preset_does_not_exist,
          Toast.LENGTH_LONG,
        ).show()
      } else {
        playbackServiceController.playPreset(preset)
      }

      finish()
    }
  }
}
