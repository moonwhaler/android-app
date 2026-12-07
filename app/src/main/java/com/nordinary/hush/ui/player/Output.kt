package com.nordinary.hush.ui.player

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import com.nordinary.hush.R

/**
 * The device that plays media: [name] is null for the phone's own speaker.
 */
internal data class OutputDevice(val name: String?, @DrawableRes val icon: Int)

/**
 * The current media output, updated as devices connect and disconnect. Before Android 13 it is always the phone.
 */
@Composable
internal fun rememberOutputDevice(): OutputDevice {
  val context = LocalContext.current
  val audio = remember(context) { requireNotNull(context.getSystemService<AudioManager>()) }
  var device by remember { mutableStateOf(currentOutput(audio)) }
  DisposableEffect(audio) {
    val callback = object : AudioDeviceCallback() {
      override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
        device = currentOutput(audio)
      }

      override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
        device = currentOutput(audio)
      }
    }

    audio.registerAudioDeviceCallback(callback, null)
    onDispose { audio.unregisterAudioDeviceCallback(callback) }
  }

  return device
}

/**
 * Opens the system output switcher, or the Bluetooth settings where the system has none.
 */
internal fun openOutputSwitcher(context: Context) {
  if (!SystemOutputSwitcherDialogController.showDialog(context)) {
    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}

private val MEDIA_ATTRIBUTES = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()

private fun currentOutput(audio: AudioManager): OutputDevice {
  val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    audio.getAudioDevicesForAttributes(MEDIA_ATTRIBUTES).firstOrNull()
  } else {
    null
  }

  val name = info?.productName?.toString()?.takeIf { it.isNotBlank() }
  return when (info?.type ?: AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
    -> OutputDevice(null, R.drawable.sym_speaker_phone)

    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_HEARING_AID,
    -> OutputDevice(name, R.drawable.sym_bluetooth)

    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    -> OutputDevice(name, R.drawable.sym_headphones)

    else -> OutputDevice(name, R.drawable.sym_speaker)
  }
}
