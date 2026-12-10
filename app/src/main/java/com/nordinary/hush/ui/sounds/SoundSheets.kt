package com.nordinary.hush.ui.sounds

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.engine.SoundPlayer
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.getString
import com.nordinary.hush.ui.components.ActionRow
import com.nordinary.hush.ui.components.ConfirmDialog
import com.nordinary.hush.ui.components.RowGroup
import com.nordinary.hush.ui.components.RowGroupDefaults
import com.nordinary.hush.ui.components.TextInputDialog
import com.nordinary.hush.ui.components.rememberExpandedSheetState
import com.nordinary.hush.ui.components.rememberOpenUrl
import com.nordinary.hush.ui.components.rememberSliderState
import com.nordinary.hush.ui.nav.EditorRoute
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun SoundSheet(
  sound: SoundInfo,
  viewModel: SoundsViewModel,
  onEdit: (EditorRoute) -> Unit,
  onDismiss: () -> Unit,
) {
  val states by viewModel.soundStates.collectAsStateWithLifecycle()
  val volumes by viewModel.soundVolumes.collectAsStateWithLifecycle()
  val favourites by viewModel.favourites.collectAsStateWithLifecycle()
  val state = states[sound.id]
  val volume = volumes[sound.id] ?: 1F
  val favourite = sound.id in favourites
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isUserSound = sound.id.startsWith(SoundLibrary.USER_ID_PREFIX)
  val name = context.getString(sound.name)
  var renaming by rememberSaveable { mutableStateOf(false) }
  var deletePresets by remember { mutableStateOf<List<String>?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberExpandedSheetState(),
  ) {
    Column(
      Modifier
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(bottom = 16.dp),
    ) {
      SoundSheetHeader(sound, favourite, onFavourite = { viewModel.setFavourite(sound.id, !favourite) })

      SoundDescription(sound)

      if (state.isActive()) {
        VolumeSlider(volume, onChange = { viewModel.setVolume(sound.id, it) })
      }

      FlowRow(
        Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(onClick = { viewModel.toggle(sound) }) {
          Icon(
            painterResource(if (state.isActive()) R.drawable.sym_stop_fill else R.drawable.sym_play_arrow_fill),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )

          Spacer(Modifier.width(8.dp))
          Text(stringResource(if (state.isActive()) R.string.stop else R.string.play))
        }

        if (isUserSound) {
          FilledTonalButton(
            onClick = {
              scope.launch {
                val route = viewModel.editRoute(sound.id)
                onDismiss()
                route?.also(onEdit)
              }
            },
          ) { Text(stringResource(R.string.edit)) }
          FilledTonalButton(onClick = { renaming = true }) { Text(stringResource(R.string.rename)) }
          OutlinedButton(
            onClick = { scope.launch { deletePresets = viewModel.presetsUsing(sound.id) } },
          ) { Text(stringResource(R.string.delete)) }
        }
      }

      SoundCredits(sound)
    }
  }

  if (renaming) {
    val missing = stringResource(R.string.user_sound_name_missing)
    val maxLength = integerResource(R.integer.user_sound_name_max_length)
    TextInputDialog(
      title = stringResource(R.string.rename),
      label = stringResource(R.string.name),
      initial = name,
      confirmLabel = stringResource(R.string.save),
      onConfirm = { viewModel.rename(sound.id, it.take(maxLength)) },
      onDismiss = { renaming = false },
      validate = { if (it.isBlank()) missing else null },
    )
  }

  deletePresets?.let { presets ->
    ConfirmDialog(
      title = stringResource(R.string.user_sound_delete_title, name),
      text = if (presets.isEmpty()) {
        stringResource(R.string.user_sound_delete_message)
      } else {
        stringResource(R.string.user_sound_delete_message_presets, presets.joinToString())
      },
      confirmLabel = stringResource(R.string.delete),
      onConfirm = {
        viewModel.delete(sound.id)
        onDismiss()
      },
      onDismiss = { deletePresets = null },
    )
  }
}

/**
 * The icon, name and pack of [sound], with the favourite button.
 */
@Composable
private fun SoundSheetHeader(sound: SoundInfo, favourite: Boolean, onFavourite: () -> Unit) {
  val context = LocalContext.current
  Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(
      Modifier.size(56.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painterResource(sound.iconRes),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(30.dp),
      )
    }

    Spacer(Modifier.width(16.dp))
    Column(Modifier.weight(1F)) {
      Text(context.getString(sound.name), style = MaterialTheme.typography.headlineSmall)
      if (sound.pack != null) {
        Text(
          text = stringResource(R.string.sound_from_pack, context.getString(sound.pack)),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    IconButton(onClick = onFavourite) {
      Icon(
        painterResource(if (favourite) R.drawable.sym_star_fill else R.drawable.sym_star),
        contentDescription = stringResource(if (favourite) R.string.remove_favourite else R.string.add_favourite),
        tint = if (favourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/**
 * The description of [sound], padded to line up with the sheet content.
 */
@Composable
internal fun SoundDescription(sound: SoundInfo) {
  Text(
    text = LocalContext.current.getString(sound.description),
    style = MaterialTheme.typography.bodyLarge,
    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
  )
}

/**
 * The recordings [sound] is made of, each linking to its source and licence, or a note that it is generated.
 */
@Composable
internal fun SoundCredits(sound: SoundInfo) {
  val openUrl = rememberOpenUrl()
  if (sound.credits.isNotEmpty()) {
    RowGroup(title = stringResource(R.string.credits), rowColor = RowGroupDefaults.sheetRowColor) {
      sound.credits.forEach { credit ->
        row {
          ActionRow(
            title = credit.title,
            summary = stringResource(R.string.credit_author_license, credit.author, credit.license),
            onClick = { openUrl(credit.url) },
            trailing = {
              IconButton(onClick = { openUrl(credit.licenseUrl) }) {
                Icon(painterResource(R.drawable.sym_description), stringResource(R.string.open_license))
              }
            },
          )
        }
      }
    }
  } else if (!sound.id.startsWith(SoundLibrary.USER_ID_PREFIX)) {
    Text(
      text = stringResource(R.string.sound_generated),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun VolumeSlider(volume: Float, onChange: (Float) -> Unit) {
  val state = rememberSliderState(volume)
  Column(Modifier.padding(horizontal = 24.dp)) {
    Row {
      Text(stringResource(R.string.volume), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1F))
      Text(
        text = stringResource(R.string.percent, (state.value * 100).roundToInt()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    val label = stringResource(R.string.volume)
    Slider(
      state = state,
      onValueChange = {
        state.value = it
        onChange(it)
      },
      modifier = Modifier.semantics { contentDescription = label },
    )
  }
}

/**
 * The header, description and credits of [sound], as in its sheet on the sounds tab, for the player where its own
 * controls play and mix the sound.
 */
@Composable
internal fun SoundInfoSheet(sound: SoundInfo, onDismiss: () -> Unit, viewModel: SoundsViewModel = hiltViewModel()) {
  val favourites by viewModel.favourites.collectAsStateWithLifecycle()
  val favourite = sound.id in favourites
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
    Column(
      Modifier
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(bottom = 16.dp),
    ) {
      SoundSheetHeader(sound, favourite, onFavourite = { viewModel.setFavourite(sound.id, !favourite) })
      SoundDescription(sound)
      SoundCredits(sound)
    }
  }
}

@Composable
internal fun AddSoundsSheet(actions: SoundActions, onImport: () -> Unit, onDismiss: () -> Unit) {
  val sheetState = rememberExpandedSheetState()
  val scope = rememberCoroutineScope()
  fun close(then: () -> Unit) {
    scope.launch { sheetState.hide() }.invokeOnCompletion {
      onDismiss()
      then()
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
      Text(
        text = stringResource(R.string.add_sounds),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(horizontal = 24.dp),
      )

      Spacer(Modifier.height(8.dp))
      RowGroup(rowColor = RowGroupDefaults.sheetRowColor) {
        row {
          ActionRow(
            title = stringResource(R.string.user_sound_browse_packs),
            summary = stringResource(R.string.add_sounds_packs_summary),
            icon = R.drawable.sym_inventory_2,
            onClick = { close(actions.browsePacks) },
          )
        }

        row {
          ActionRow(
            title = stringResource(R.string.freesound_search),
            summary = stringResource(R.string.add_sounds_freesound_summary),
            icon = R.drawable.sym_travel_explore,
            onClick = { close(actions.searchFreesound) },
          )
        }

        row {
          ActionRow(
            title = stringResource(R.string.user_sound_record),
            summary = stringResource(R.string.add_sounds_record_summary),
            icon = R.drawable.sym_mic,
            onClick = { close(actions.record) },
          )
        }

        row {
          ActionRow(
            title = stringResource(R.string.user_sound_import),
            summary = stringResource(R.string.add_sounds_import_summary),
            icon = R.drawable.sym_upload_file,
            onClick = { close(onImport) },
          )
        }
      }

      RowGroup(rowColor = RowGroupDefaults.sheetRowColor) {
        row {
          ActionRow(
            title = stringResource(R.string.manage_sounds),
            summary = stringResource(R.string.sounds_settings_summary),
            icon = R.drawable.sym_settings,
            onClick = { close(actions.manage) },
          )
        }
      }
    }
  }
}
