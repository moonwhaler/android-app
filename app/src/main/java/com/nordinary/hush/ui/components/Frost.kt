package com.nordinary.hush.ui.components

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nordinary.hush.ui.theme.LocalSky
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * The content that frosted surfaces blur, or null where nothing lies behind them.
 */
val LocalFrostSource = compositionLocalOf<HazeState?> { null }

/**
 * The colour of a bar that floats above a screen's content: clear over [frosted] glass, the sky's opaque pill
 * colour on a sky without frost, else [flat].
 */
@Composable
fun barColor(flat: Color): Color {
  val sky = LocalSky.current ?: return flat
  return if (sky.frosted && LocalFrostSource.current != null) Color.Transparent else sky.pill
}

/**
 * Milk glass in [shape] with a faint edge: blurs the content of [LocalFrostSource] behind it and tints it in the
 * sky's pill colour.
 * Draws nothing without a sky, on a sky without frost and without a source.
 */
@Composable
fun Modifier.frosted(shape: Shape): Modifier {
  val sky = LocalSky.current?.takeIf { it.frosted } ?: return this
  val source = LocalFrostSource.current ?: return this
  val style = remember(sky) {
    HazeBlurStyle {
      blurRadius(FROST_BLUR)
      noiseFactor(FROST_NOISE)
      backgroundColor(sky.bottom)
      colorEffects(listOf(HazeColorEffect.tint(sky.pill.copy(alpha = FROST_TINT))))
    }
  }

  return clip(shape)
    .hazeBlur(input = HazeInput.Sources(source), style = style)
    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = FROST_EDGE), shape)
}

/**
 * Fades the content out over the lowest [height], down to a faint rest at the bottom edge.
 */
fun Modifier.fadeBottom(height: Dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
  .drawWithContent {
    drawContent()
    val fade = height.toPx()
    if (fade <= 0F || size.height <= 0F) return@drawWithContent
    drawRect(
      brush = Brush.verticalGradient(
        0F to Color.Black,
        (1F - fade / size.height).coerceAtLeast(0F) to Color.Black,
        1F to Color.Black.copy(alpha = FADE_REST),
      ),
      blendMode = BlendMode.DstIn,
    )
  }

/**
 * Fades the top [height] of the content out while [visible] holds, so content scrolled under the top edge eases out.
 */
fun Modifier.fadeTop(height: Dp, visible: () -> Boolean): Modifier =
  graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
      drawContent()
      val fade = height.toPx()
      if (!visible() || fade <= 0F || size.height <= 0F) return@drawWithContent
      drawRect(
        brush = Brush.verticalGradient(0F to Color.Transparent, (fade / size.height).coerceAtMost(1F) to Color.Black),
        blendMode = BlendMode.DstIn,
      )
    }

private val FROST_BLUR = 24.dp
private const val FROST_NOISE = 0.04F
private const val FROST_TINT = 0.45F
private const val FROST_EDGE = 0.08F
private const val FADE_REST = 0.2F
