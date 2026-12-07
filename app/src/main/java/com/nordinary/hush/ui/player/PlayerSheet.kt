package com.nordinary.hush.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundPlayerManager
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.getString
import com.nordinary.hush.ui.components.ActionRow
import com.nordinary.hush.ui.components.RowGroup
import com.nordinary.hush.ui.components.RowGroupDefaults
import com.nordinary.hush.ui.components.TextInputDialog
import com.nordinary.hush.ui.components.rememberExpandedSheetState
import com.nordinary.hush.ui.components.rememberSliderState
import com.nordinary.hush.ui.sounds.SoundInfoSheet
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * The player as a bottom sheet.
 */
@Composable
internal fun PlayerSheet(viewModel: PlayerViewModel, remainingMillis: Long?, onDismiss: () -> Unit) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberExpandedSheetState(),
  ) {
    PlayerContent(viewModel, remainingMillis, Modifier.navigationBarsPadding())
  }
}

/**
 * The playing mix: playback controls, main volume, each sound's volume with mute and remove, the sleep timer, the
 * output device, a random mix and saving the mix as a preset.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerContent(viewModel: PlayerViewModel, remainingMillis: Long?, modifier: Modifier = Modifier) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val volume by viewModel.volume.collectAsStateWithLifecycle()
  val sounds by viewModel.sounds.collectAsStateWithLifecycle()
  val presetName by viewModel.presetName.collectAsStateWithLifecycle()
  val editedPreset by viewModel.editedPreset.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val output = rememberOutputDevice()
  val playing = state == SoundPlayerManager.State.PLAYING
  var customTimer by rememberSaveable { mutableStateOf(false) }
  var presetNames by remember { mutableStateOf<Set<String>?>(null) }
  var infoSound by remember { mutableStateOf<SoundInfo?>(null) }

  Column(
    modifier
      .verticalScroll(rememberScrollState())
      .padding(bottom = 16.dp),
  ) {
    Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1F)) {
        Text(
          text = editedPreset?.name ?: presetName ?: stringResource(R.string.unsaved_preset),
          style = MaterialTheme.typography.headlineSmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = playerStatus(state, sounds.size, remainingMillis),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      FilledTonalIconButton(onClick = viewModel::stop) {
        Icon(painterResource(R.drawable.sym_stop_fill), contentDescription = stringResource(R.string.stop))
      }

      Spacer(Modifier.width(8.dp))
      FilledIconButton(
        onClick = {
          haptics.performHapticFeedback(if (playing) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
          viewModel.togglePlayback()
        },
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
      ) {
        Icon(
          painterResource(if (playing) R.drawable.sym_pause_fill else R.drawable.sym_play_arrow_fill),
          contentDescription = stringResource(if (playing) R.string.pause else R.string.play),
          modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
        )
      }
    }

    VolumeRow(
      label = stringResource(R.string.main_volume),
      icon = R.drawable.sym_volume_up,
      volume = volume,
      onChange = viewModel::setVolume,
      modifier = Modifier.padding(start = 12.dp, end = 24.dp, top = 16.dp),
    )

    RowGroup(title = stringResource(R.string.sounds), rowColor = RowGroupDefaults.sheetRowColor) {
      sounds.forEach { sound ->
        row {
          val name = context.getString(sound.info.name)
          VolumeRow(
            label = name,
            icon = if (sound.muted) R.drawable.sym_volume_off else sound.info.iconRes,
            volume = sound.volume,
            onChange = { viewModel.setSoundVolume(sound.info.id, it) },
            iconDescription = stringResource(if (sound.muted) R.string.unmute_sound else R.string.mute_sound, name),
            onIconClick = { viewModel.setSoundMuted(sound.info.id, !sound.muted) },
            enabled = !sound.muted,
            showLabel = true,
            trailing = {
              IconButton(onClick = { infoSound = sound.info }) {
                Icon(painterResource(R.drawable.sym_info), stringResource(R.string.sound_info, name))
              }

              IconButton(onClick = { viewModel.remove(sound.info.id) }) {
                Icon(painterResource(R.drawable.sym_close), stringResource(R.string.remove_sound, name))
              }
            },
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
          )
        }
      }
    }

    RowGroup(title = stringResource(R.string.sleep_timer), rowColor = RowGroupDefaults.sheetRowColor) {
      row {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
          if (remainingMillis != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = stringResource(R.string.stops_in, formatRemaining(remainingMillis)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1F),
              )

              TextButton(onClick = { viewModel.extendStop(PlayerViewModel.TIMER_EXTENSION) }) {
                Text(stringResource(R.string.sleep_timer_add_five))
              }

              TextButton(onClick = viewModel::clearStop) { Text(stringResource(R.string.sleep_timer_off)) }
            }
          }

          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerViewModel.TIMER_PRESETS.forEach { duration ->
              AssistChip(onClick = { viewModel.scheduleStop(duration) }, label = { Text(formatDuration(duration)) })
            }

            AssistChip(
              onClick = { customTimer = true },
              label = { Text(stringResource(R.string.sleep_timer_custom)) },
              leadingIcon = { Icon(painterResource(R.drawable.sym_timer), null, Modifier.size(18.dp)) },
            )
          }
        }
      }
    }

    RowGroup(title = stringResource(R.string.output), rowColor = RowGroupDefaults.sheetRowColor) {
      row {
        ActionRow(
          title = output.name ?: stringResource(R.string.output_this_phone),
          icon = output.icon,
          onClick = { openOutputSwitcher(context) },
          trailing = { Icon(painterResource(R.drawable.sym_chevron_right), contentDescription = null) },
        )
      }
    }

    Row(
      Modifier.padding(horizontal = 24.dp).padding(top = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val saveAsPreset = @Composable {
        Icon(painterResource(R.drawable.sym_playlist_add), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.save_as_preset))
      }

      val saveEnabled = presetName == null && sounds.isNotEmpty()
      val askName: () -> Unit = { scope.launch { presetNames = viewModel.presetNames() } }
      if (editedPreset == null) {
        FilledTonalButton(onClick = viewModel::playRandomMix) {
          Icon(painterResource(R.drawable.sym_shuffle), contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.random_mix))
        }

        Button(onClick = askName, enabled = saveEnabled) { saveAsPreset() }
      } else {
        FilledTonalButton(onClick = askName, enabled = saveEnabled) { saveAsPreset() }
        Button(onClick = { viewModel.saveEditedPreset() }, enabled = saveEnabled) {
          Icon(painterResource(R.drawable.sym_check), contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.save_changes))
        }
      }
    }
  }

  infoSound?.let { SoundInfoSheet(it, onDismiss = { infoSound = null }) }

  if (customTimer) {
    DurationDialog(
      onConfirm = viewModel::scheduleStop,
      onDismiss = { customTimer = false },
    )
  }

  presetNames?.let { names ->
    val taken = stringResource(R.string.preset_name_taken)
    TextInputDialog(
      title = stringResource(R.string.save_as_preset),
      label = stringResource(R.string.name),
      initial = "",
      confirmLabel = stringResource(R.string.save),
      onConfirm = viewModel::saveAsPreset,
      onDismiss = { presetNames = null },
      validate = { if (it in names) taken else null },
    )
  }
}

@Composable
private fun VolumeRow(
  label: String,
  icon: Int,
  volume: Float,
  onChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  iconDescription: String? = null,
  onIconClick: (() -> Unit)? = null,
  enabled: Boolean = true,
  showLabel: Boolean = false,
  trailing: @Composable (() -> Unit)? = null,
) {
  val state = rememberSliderState(volume)
  val percent = stringResource(R.string.percent, (state.value * 100).roundToInt())
  Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    if (onIconClick != null) {
      FilledTonalIconButton(onClick = onIconClick) { Icon(painterResource(icon), iconDescription) }
    } else {
      Icon(
        painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(12.dp),
      )
    }

    Column(Modifier.weight(1F).padding(start = 8.dp)) {
      if (showLabel) {
        Row {
          Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1F))
          Text(percent, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
      }

      Slider(
        state = state,
        onValueChange = {
          state.value = it
          onChange(it)
        },
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = label },
      )
    }

    trailing?.invoke()
  }
}

@Composable
private fun DurationDialog(onConfirm: (Duration) -> Unit, onDismiss: () -> Unit) {
  var steps by rememberSaveable { mutableFloatStateOf(DEFAULT_CUSTOM_STEPS) }
  val slider = rememberSliderState(steps, steps = MAX_CUSTOM_STEPS.toInt() - 2, valueRange = 1F..MAX_CUSTOM_STEPS)
  val duration = (steps.roundToInt() * CUSTOM_STEP_MINUTES).minutes
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.sleep_timer_stop_after)) },
    text = {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formatDuration(duration), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.size(16.dp))
        val label = stringResource(R.string.sleep_timer_stop_after)
        Slider(
          state = slider,
          onValueChange = {
            slider.value = it
            steps = it
          },
          modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onConfirm(duration)
          onDismiss()
        },
      ) { Text(stringResource(R.string.okay)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

@Composable
private fun formatDuration(duration: Duration): String {
  val minutes = duration.inWholeMinutes.toInt()
  return when {
    minutes < 60 -> stringResource(R.string.minutes_short, minutes)
    minutes % 60 == 0 -> stringResource(R.string.hours_short, minutes / 60)
    else -> stringResource(R.string.hours_minutes_short, minutes / 60, minutes % 60)
  }
}

private const val CUSTOM_STEP_MINUTES = 5
private const val DEFAULT_CUSTOM_STEPS = 24F
private const val MAX_CUSTOM_STEPS = 96F
