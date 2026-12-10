package com.nordinary.hush.ui.editor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.ui.components.DetailScaffold
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.components.rememberSliderState
import com.nordinary.hush.ui.nav.EditorRoute
import com.nordinary.hush.ui.theme.glassOr
import com.nordinary.hush.useraudio.AudioScan
import com.nordinary.hush.useraudio.LoopRange
import com.nordinary.hush.useraudio.downsamplePeaks
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun EditorScreen(onBack: () -> Unit, onSaved: () -> Unit, viewModel: EditorViewModel = hiltViewModel()) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val range by viewModel.range.collectAsStateWithLifecycle()
  val previewing by viewModel.isPreviewing.collectAsStateWithLifecycle()
  val snackbar = LocalSnackbarHostState.current
  val resources = LocalResources.current
  var name by rememberSaveable { mutableStateOf(viewModel.defaultName) }
  var nameMissing by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) }
  }

  LaunchedEffect(state) {
    if (state == EditorViewModel.State.Saved) onSaved()
  }

  val title = stringResource(if (viewModel.isEditing) R.string.user_sound_edit else R.string.user_sound_editor)
  DetailScaffold(title = title, onBack = onBack) { padding ->
    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
      Box(Modifier.weight(1F).fillMaxWidth()) {
        EditorContent(state, range, previewing, name, nameMissing, viewModel) {
          name = it
          nameMissing = false
        }
      }

      if (state is EditorViewModel.State.Ready) {
        Row(
          Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(onClick = onBack, modifier = Modifier.weight(1F)) { Text(stringResource(R.string.cancel)) }
          Button(
            onClick = { if (name.isBlank()) nameMissing = true else viewModel.save(name.trim()) },
            modifier = Modifier.weight(1F),
          ) { Text(stringResource(R.string.save)) }
        }
      }
    }
  }
}

@Composable
private fun BoxScope.EditorContent(
  state: EditorViewModel.State,
  range: LoopRange?,
  previewing: Boolean,
  name: String,
  nameMissing: Boolean,
  viewModel: EditorViewModel,
  onNameChange: (String) -> Unit,
) {
  when (val current = state) {
    is EditorViewModel.State.Loading -> Column(
      Modifier.align(Alignment.Center),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      LoadingIndicator()
      Spacer(Modifier.height(12.dp))
      Text(stringResource(current.textRes), style = MaterialTheme.typography.bodyLarge)
    }

    is EditorViewModel.State.Failed -> Text(
      text = stringResource(current.messageRes),
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.align(Alignment.Center).padding(32.dp),
    )

    is EditorViewModel.State.Ready -> range?.let { loop ->
      Column(
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = onNameChange,
          label = { Text(stringResource(R.string.name)) },
          singleLine = true,
          isError = nameMissing,
          supportingText = if (nameMissing) {
            { Text(stringResource(R.string.user_sound_name_missing)) }
          } else {
            null
          },
          modifier = Modifier.fillMaxWidth(),
        )

        Waveform(current.scan, loop, previewing, viewModel::previewProgress)
        FilledTonalButton(onClick = viewModel::togglePreview, modifier = Modifier.fillMaxWidth()) {
          Icon(
            painterResource(if (previewing) R.drawable.sym_stop_fill else R.drawable.sym_play_arrow_fill),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )

          Spacer(Modifier.width(8.dp))
          Text(stringResource(if (previewing) R.string.user_sound_stop_preview else R.string.user_sound_preview))
        }

        LoopControls(current.scan, loop, viewModel)
      }
    }

    EditorViewModel.State.Saved -> Unit
  }
}

@Composable
private fun LoopControls(scan: AudioScan, loop: LoopRange, viewModel: EditorViewModel) {
  val maxSeconds = (scan.durationSeconds / LoopRange.STEP).toInt() * LoopRange.STEP
  val crossfadeLabel = stringResource(R.string.user_sound_crossfade)
  val loopStartLabel = stringResource(R.string.user_sound_loop_start)
  val loopEndLabel = stringResource(R.string.user_sound_loop_end)
  val loopSlider = remember(maxSeconds) {
    RangeSliderState(loop.start.toFloat(), loop.end.toFloat(), 0, 0F..maxSeconds.toFloat())
  }
  LaunchedEffect(loopSlider, loop.start, loop.end) {
    loopSlider.startValue = loop.start.toFloat()
    loopSlider.endValue = loop.end.toFloat()
  }
  val crossfadeSlider = rememberSliderState(
    loop.crossfade.toFloat(),
    valueRange = LoopRange.MIN_CROSSFADE.toFloat()..LoopRange.MAX_CROSSFADE.toFloat(),
  )
  val startSource = remember { MutableInteractionSource() }
  val endSource = remember { MutableInteractionSource() }
  Column(
    Modifier
      .clip(RoundedCornerShape(24.dp))
      .background(glassOr(MaterialTheme.colorScheme.surfaceContainer))
      .padding(horizontal = 20.dp, vertical = 16.dp),
  ) {
    ValueTitle(stringResource(R.string.user_sound_loop), stringResource(R.string.seconds, loop.loopSeconds.toFloat()))
    Text(
      text = stringResource(R.string.user_sound_loop_range, formatTime(loop.start), formatTime(loop.end)),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    RangeSlider(
      state = loopSlider,
      onValueChange = {
        loopSlider.startValue = it.start
        loopSlider.endValue = it.endInclusive
        viewModel.setLoop(it.start.toDouble(), it.endInclusive.toDouble())
      },
      startThumbInteractionSource = startSource,
      endThumbInteractionSource = endSource,
      startThumb = {
        SliderDefaults.Thumb(startSource, Modifier.semantics { contentDescription = loopStartLabel })
      },
      endThumb = {
        SliderDefaults.Thumb(endSource, Modifier.semantics { contentDescription = loopEndLabel })
      },
    )

    Spacer(Modifier.height(16.dp))
    ValueTitle(crossfadeLabel, stringResource(R.string.seconds, loop.crossfade.toFloat()))

    Slider(
      state = crossfadeSlider,
      onValueChange = {
        crossfadeSlider.value = it
        viewModel.setCrossfade(it.toDouble())
      },
      modifier = Modifier.semantics { contentDescription = crossfadeLabel },
    )
  }
}

/**
 * A control's [title] with its current [value] at the end of the line.
 */
@Composable
private fun ValueTitle(title: String, value: String) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1F))
    Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
  }
}

/**
 * Draws the recording's peaks with the loop in the primary colour and its crossfade tail in the tertiary colour.
 * While the preview plays, a line marks the play position and the played part of the loop is tinted; the line fades
 * out over the crossfade at the loop end and back in at the loop start, where the two ends blend.
 */
@Composable
private fun Waveform(scan: AudioScan, loop: LoopRange, previewing: Boolean, progress: () -> Float?) {
  var playhead by remember { mutableStateOf<Float?>(null) }
  LaunchedEffect(previewing) {
    playhead = null
    while (previewing) {
      withFrameNanos { playhead = progress() }
    }
  }

  val loopColor = MaterialTheme.colorScheme.primary
  val tailColor = MaterialTheme.colorScheme.tertiary
  val outsideColor = MaterialTheme.colorScheme.outlineVariant
  val playheadColor = MaterialTheme.colorScheme.onSurface
  val description = stringResource(R.string.user_sound_waveform)
  Canvas(
    Modifier
      .fillMaxWidth()
      .height(160.dp)
      .clip(RoundedCornerShape(24.dp))
      .background(glassOr(MaterialTheme.colorScheme.surfaceContainer))
      .padding(horizontal = 12.dp, vertical = 16.dp)
      .semantics { contentDescription = description },
  ) {
    val duration = scan.durationSeconds
    val barWidth = 3.dp.toPx()
    val bars = downsamplePeaks(scan.peaks, (size.width / barWidth).toInt().coerceAtLeast(1))
    val middle = size.height / 2
    val tailEnd = loop.end + loop.crossfade
    fun x(seconds: Double) = (seconds / duration * size.width).toFloat()

    val position = playhead
    if (position != null) {
      val start = x(loop.start)
      val now = x(loop.start + position * loop.loopSeconds)
      drawRect(loopColor.copy(alpha = 0.16F), Offset(start, 0F), Size(now - start, size.height))
    }

    bars.forEachIndexed { i, peak ->
      val time = (i + 0.5) / bars.size * duration
      val color = when {
        time in loop.start..loop.end -> loopColor
        time in loop.end..tailEnd -> tailColor
        else -> outsideColor
      }

      val half = maxOf(1F, peak * middle)
      drawRect(color, Offset(i * barWidth, middle - half), Size(barWidth - 1F, half * 2))
    }

    if (position != null) {
      val fade = (loop.crossfade / loop.loopSeconds).toFloat()
      val alpha = when {
        fade <= 0F -> 1F
        position > 1F - fade -> (1F - position) / fade
        position < fade -> position / fade
        else -> 1F
      }.coerceIn(0F, 1F)

      val now = x(loop.start + position * loop.loopSeconds)
      drawRect(playheadColor.copy(alpha = alpha), Offset(now - 1.dp.toPx(), 0F), Size(2.dp.toPx(), size.height))
    }
  }
}

/**
 * The editor route for an audio file the user picked at [uri].
 */
fun importRoute(context: Context, uri: Uri): EditorRoute {
  val name = context.contentResolver
    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

  return EditorRoute(UUID.randomUUID().toString(), UserSoundDto.Kind.IMPORT, uri.toString(), name)
}

private fun formatTime(seconds: Double): String {
  val tenths = (seconds * 10).roundToInt()
  return String.format(Locale.getDefault(), "%d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10)
}
