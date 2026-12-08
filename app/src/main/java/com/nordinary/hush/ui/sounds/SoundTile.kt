package com.nordinary.hush.ui.sounds

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nordinary.hush.R
import com.nordinary.hush.engine.SoundPlayer
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.getString
import com.nordinary.hush.ui.theme.glassOr
import kotlin.math.roundToInt

fun SoundPlayer.State?.isActive(): Boolean {
  return this != null && this != SoundPlayer.State.STOPPED && this != SoundPlayer.State.STOPPING
}

/**
 * A library tile: tapping toggles the sound, holding it opens [onLongClick]. A playing tile fills with the primary
 * container colour, rounds its corners and shows the sound's volume as a ring around the icon.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SoundTile(
  sound: SoundInfo,
  state: SoundPlayer.State?,
  volume: Float,
  favourite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val active = state.isActive()
  val springSpec = spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.55F, stiffness = Spring.StiffnessMediumLow)
  val corner by animateDpAsState(if (active) 36.dp else 20.dp, springSpec)
  val container by animateColorAsState(
    if (active) MaterialTheme.colorScheme.primaryContainer else glassOr(MaterialTheme.colorScheme.surfaceContainerHigh),
  )

  val content = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
  val ring by animateFloatAsState(if (active) volume else 0F, spring(stiffness = Spring.StiffnessLow))
  val name = context.getString(sound.name)
  val stateText = if (active) {
    stringResource(R.string.sound_playing_at, (volume * 100).roundToInt())
  } else {
    stringResource(R.string.sound_stopped)
  }

  Surface(
    shape = RoundedCornerShape(corner),
    color = container,
    contentColor = content,
    modifier = modifier
      .aspectRatio(1F)
      .semantics {
        role = Role.Switch
        stateDescription = stateText
      }
      .combinedClickable(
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
      ),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        if (state == SoundPlayer.State.BUFFERING) {
          LoadingIndicator(Modifier.size(48.dp))
        } else {
          val ringColor = MaterialTheme.colorScheme.primary
          val trackColor = ringColor.copy(alpha = 0.2F)
          Canvas(Modifier.size(48.dp)) {
            if (ring > 0F) {
              val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
              drawArc(trackColor, 0F, 360F, useCenter = false, style = stroke)
              drawArc(ringColor, -90F, 360F * ring, useCenter = false, style = stroke)
            }
          }

          Icon(painterResource(sound.iconRes), contentDescription = null, modifier = Modifier.size(28.dp))
        }
      }

      Spacer(Modifier.weight(1F))
      Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
        Text(
          text = name,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1F),
        )

        if (favourite) {
          Icon(
            painterResource(R.drawable.sym_star_fill),
            contentDescription = stringResource(R.string.favourite),
            modifier = Modifier.size(16.dp),
          )
        }

        if (sound.pack != null) {
          Icon(
            painterResource(R.drawable.sym_inventory_2),
            contentDescription = stringResource(R.string.sound_from_pack, sound.pack),
            modifier = Modifier.padding(start = 2.dp).size(16.dp),
          )
        }
      }
    }
  }
}
