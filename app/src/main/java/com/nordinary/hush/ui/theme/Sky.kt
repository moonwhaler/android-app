package com.nordinary.hush.ui.theme

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

/**
 * The colours of the sky behind the screens and of the surfaces on it. [star] is [Color.Unspecified] for a sky
 * without stars. [glass] lets the sky shine through cards; [pill] is opaque and covers what scrolls below the
 * floating bars, which are milk glass tinted in it when [frosted]. [dark] tells a night sky from a dawn sky; cards
 * may take colours of their own on a [tinted] sky.
 */
data class SkyColors(
  val top: Color,
  val bottom: Color,
  val star: Color,
  val glass: Color,
  val pill: Color,
  val frosted: Boolean,
  val dark: Boolean,
  val tinted: Boolean,
)

/**
 * The sky of the current theme, or null when the atmosphere is off and screens are flat.
 */
val LocalSky = compositionLocalOf<SkyColors?> { null }

/**
 * The seconds the stars have moved for. Read it while drawing only.
 */
val LocalSkyTime = compositionLocalOf<FloatState> { mutableFloatStateOf(0F) }

/**
 * [LocalSky]'s glass, or [flat] when the atmosphere is off.
 */
@Composable
@ReadOnlyComposable
fun glassOr(flat: Color): Color = LocalSky.current?.glass ?: flat

/**
 * [LocalSky]'s pill colour, or [flat] when the atmosphere is off.
 */
@Composable
@ReadOnlyComposable
fun pillOr(flat: Color): Color = LocalSky.current?.pill ?: flat

/**
 * The top app bar colours of a screen on the sky: clear at rest and the sky's top colour once content scrolls below.
 */
@Composable
fun skyTopAppBarColors(): TopAppBarColors {
  val sky = LocalSky.current ?: return TopAppBarDefaults.topAppBarColors()
  return TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = sky.top)
}

/**
 * The seconds the sky has moved for, advancing about [SKY_FRAMES_PER_SECOND] times a second while the screen is
 * resumed and the system plays animations.
 */
@Composable
internal fun rememberSkyTime(running: Boolean): FloatState {
  val time = remember { mutableFloatStateOf(0F) }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(running, lifecycle) {
    if (!running || coroutineContext[MotionDurationScale]?.scaleFactor == 0F) return@LaunchedEffect
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      val offset = time.floatValue
      val start = withInfiniteAnimationFrameMillis { it }
      var shown = start
      while (true) {
        val now = withInfiniteAnimationFrameMillis { it }
        if (now - shown >= 1000 / SKY_FRAMES_PER_SECOND) {
          shown = now
          time.floatValue = offset + (now - start) / 1000F
        }
      }
    }
  }

  return time
}

private const val SKY_FRAMES_PER_SECOND = 15

internal fun skyColors(scheme: ColorScheme, dark: Boolean, pureBlack: Boolean, contrast: Contrast): SkyColors {
  val glassAlpha = when (contrast) {
    Contrast.STANDARD -> 0.56F
    Contrast.MEDIUM -> 0.8F
    Contrast.HIGH -> 1F
  }

  val glass = scheme.surfaceContainerHigh.copy(alpha = glassAlpha)
  val pill = scheme.surfaceContainerHigh
  val frosted = contrast != Contrast.HIGH
  val tinted = contrast != Contrast.HIGH
  return when {
    !dark -> SkyColors(
      top = lerp(scheme.surface, scheme.primaryContainer, 0.6F),
      bottom = scheme.surface,
      star = Color.Unspecified,
      glass = glass,
      pill = pill,
      frosted = frosted,
      dark = false,
      tinted = tinted,
    )

    pureBlack -> SkyColors(Color.Black, Color.Black, Color.White, glass, pill, frosted, dark = true, tinted)

    else -> SkyColors(
      top = lerp(scheme.surface, Color.Black, 0.6F),
      bottom = lerp(scheme.surface, scheme.primaryContainer, 0.45F),
      star = Color.White,
      glass = glass,
      pill = pill,
      frosted = frosted,
      dark = true,
      tinted = tinted,
    )
  }
}
