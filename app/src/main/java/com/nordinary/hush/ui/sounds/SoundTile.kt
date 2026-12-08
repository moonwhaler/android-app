package com.nordinary.hush.ui.sounds

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundPlayer
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.getString
import com.nordinary.hush.ui.theme.LocalSky
import com.nordinary.hush.ui.theme.LocalSkyTime
import com.nordinary.hush.ui.theme.glassOr
import kotlin.math.roundToInt
import kotlin.math.sin

fun SoundPlayer.State?.isActive(): Boolean {
  return this != null && this != SoundPlayer.State.STOPPED && this != SoundPlayer.State.STOPPING
}

/**
 * The volume after dragging [dragPx] sideways from [start] on a tile [tileWidthPx] wide: [DRAG_WIDTHS] tile widths
 * cover the whole range.
 */
internal fun draggedVolume(start: Float, dragPx: Float, tileWidthPx: Int): Float {
  if (tileWidthPx <= 0) return start
  return (start + dragPx / (tileWidthPx * DRAG_WIDTHS)).coerceIn(0F, 1F)
}

/**
 * A sound of the library as a rounded tile with its name below. Tapping toggles the sound, holding it opens
 * [onLongClick], and dragging sideways on a playing tile changes its volume, which shows in place of the name
 * meanwhile. A playing tile is lit: on the sky a glow grows with the volume and breathes, on a flat screen a ring
 * shows the volume.
 */
@Composable
fun SoundTile(
  sound: SoundInfo,
  state: SoundPlayer.State?,
  volume: Float,
  favourite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onVolumeChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val active = state.isActive()
  val currentVolume by rememberUpdatedState(volume)
  val changeVolume by rememberUpdatedState(onVolumeChange)
  var draggedTo by remember { mutableStateOf<Float?>(null) }
  var dragStart by remember { mutableFloatStateOf(0F) }
  var dragPx by remember { mutableFloatStateOf(0F) }
  var widthPx by remember { mutableIntStateOf(0) }
  val shownVolume = draggedTo ?: volume
  val dragState = rememberDraggableState { delta ->
    dragPx += delta
    val next = draggedVolume(dragStart, dragPx, widthPx)
    if (next.toStep() != draggedTo?.toStep()) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    draggedTo = next
    changeVolume(next)
  }

  val colors = MaterialTheme.colorScheme
  val container by animateColorAsState(
    if (active) colors.primaryContainer else glassOr(colors.surfaceContainerHigh),
    tween(LIGHT_MILLIS),
  )

  val lit by animateFloatAsState(if (active) 1F else 0F, tween(LIGHT_MILLIS))
  val percent = (shownVolume * 100).roundToInt()
  val stateText = if (active) {
    stringResource(
      R.string.sound_playing_at,
      percent,
    )
  } else {
    stringResource(R.string.sound_stopped)
  }
  val louder = stringResource(R.string.louder)
  val quieter = stringResource(R.string.quieter)
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier
      .onSizeChanged { widthPx = it.width }
      .semantics {
        role = Role.Switch
        stateDescription = stateText
        if (active) {
          customActions = listOf(louder to VOLUME_STEP, quieter to -VOLUME_STEP).map { (label, step) ->
            CustomAccessibilityAction(label) {
              changeVolume((currentVolume + step).coerceIn(0F, 1F))
              true
            }
          }
        }
      }
      .combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClickLabel = stringResource(if (active) R.string.stop else R.string.play),
        onLongClickLabel = stringResource(R.string.sound_options),
        onLongClick = {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onLongClick()
        },
        onClick = {
          haptics.performHapticFeedback(if (active) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
          onClick()
        },
      )
      .draggable(
        state = dragState,
        orientation = Orientation.Horizontal,
        enabled = active,
        onDragStarted = {
          dragStart = currentVolume
          dragPx = 0F
          draggedTo = currentVolume
        },
        onDragStopped = { draggedTo = null },
      ),
  ) {
    val sky = LocalSky.current
    val skyTime = LocalSkyTime.current
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1F)
        .drawBehind {
          when {
            lit == 0F -> Unit
            sky == null -> drawVolumeRing(colors.primary, lit, shownVolume)
            else -> drawGlow(colors.primaryContainer, lit, shownVolume, skyTime.floatValue)
          }
        }
        .padding(if (sky == null) RING_SPACE else 0.dp)
        .background(container, RoundedCornerShape(TILE_CORNER)),
    ) {
      if (state == SoundPlayer.State.BUFFERING) {
        LoadingIndicator(Modifier.size(36.dp))
      } else {
        Icon(
          painterResource(sound.iconRes),
          contentDescription = null,
          tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
          modifier = Modifier.size(28.dp),
        )
      }

      if (favourite) {
        Icon(
          painterResource(R.drawable.sym_star_fill),
          contentDescription = stringResource(R.string.favourite),
          tint = colors.primary,
          modifier = Modifier.align(Alignment.TopEnd).size(BADGE_SIZE),
        )
      }

      if (sound.pack != null) {
        Icon(
          painterResource(R.drawable.sym_inventory_2),
          contentDescription = stringResource(R.string.sound_from_pack, sound.pack),
          tint = colors.onSurfaceVariant,
          modifier = Modifier.align(Alignment.BottomEnd).size(BADGE_SIZE),
        )
      }
    }

    Text(
      text = if (draggedTo == null) context.getString(sound.name) else stringResource(R.string.volume_percent, percent),
      style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto),
      color = if (active) colors.onSurface else colors.onSurfaceVariant,
      textAlign = TextAlign.Center,
      minLines = 2,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(top = 6.dp),
    )
  }
}

/**
 * A glow that starts in the tile's [color] at its edge and fades out, reaching further the louder the sound is and
 * swelling slowly with [skySeconds].
 */
private fun DrawScope.drawGlow(color: Color, lit: Float, volume: Float, skySeconds: Float) {
  val breath = 1F + GLOW_BREATH * sin(skySeconds * GLOW_PACE)
  val reach = size.minDimension * (GLOW_MIN + GLOW_RANGE * volume) * breath
  val corner = TILE_CORNER.toPx()
  for (step in GLOW_LAYERS downTo 1) {
    val grow = reach * step / GLOW_LAYERS
    drawRoundRect(
      color = color.copy(alpha = GLOW_LAYER_ALPHA * lit * (GLOW_LAYERS - step + 1) / GLOW_LAYERS),
      topLeft = Offset(-grow, -grow),
      size = Size(size.width + 2 * grow, size.height + 2 * grow),
      cornerRadius = CornerRadius(corner + grow),
    )
  }
}

/**
 * The volume as a line around the tile, for screens without a sky.
 */
private fun DrawScope.drawVolumeRing(color: Color, lit: Float, volume: Float) {
  val stroke = Stroke(width = RING_WIDTH.toPx(), cap = StrokeCap.Round)
  val inset = stroke.width / 2
  val outline = Path().apply {
    addRoundRect(
      RoundRect(
        inset,
        inset,
        size.width - inset,
        size.height - inset,
        CornerRadius(TILE_CORNER.toPx() + RING_SPACE.toPx()),
      ),
    )
  }

  drawPath(outline, color.copy(alpha = 0.2F * lit), style = stroke)
  val measure = PathMeasure().apply { setPath(outline, forceClosed = false) }
  val played = Path()
  measure.getSegment(0F, measure.length * volume, played)
  drawPath(played, color.copy(alpha = lit), style = stroke)
}

private fun Float.toStep(): Int = (this / VOLUME_STEP).roundToInt()

private const val DRAG_WIDTHS = 2F
private const val VOLUME_STEP = 0.1F
private const val LIGHT_MILLIS = 500
private const val GLOW_MIN = 0.08F
private const val GLOW_RANGE = 0.22F
private const val GLOW_BREATH = 0.08F
private const val GLOW_PACE = 1.4F
private const val GLOW_LAYERS = 12
private const val GLOW_LAYER_ALPHA = 0.22F
private val TILE_CORNER = 22.dp
private val RING_WIDTH = 3.dp
private val RING_SPACE = 6.dp
private val BADGE_SIZE = 16.dp
