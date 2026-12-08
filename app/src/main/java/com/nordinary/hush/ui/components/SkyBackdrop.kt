package com.nordinary.hush.ui.components

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import com.nordinary.hush.ui.theme.LocalSky
import com.nordinary.hush.ui.theme.LocalSkyTime
import java.util.Random
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * A star of the backdrop. [x] and [y] are fractions of the window's width and the backdrop's height; [radius] is in
 * dp.
 */
internal data class Star(val x: Float, val y: Float, val radius: Float, val phase: Float, val pace: Float)

/**
 * The same [count] stars for every [seed], denser towards the top of the sky.
 */
internal fun starField(count: Int = STAR_COUNT, seed: Long = STAR_SEED): List<Star> {
  val random = Random(seed)
  return List(count) {
    Star(
      x = random.nextFloat(),
      y = random.nextFloat().pow(1.6F),
      radius = 0.6F + random.nextFloat().pow(3) * 1.2F,
      phase = random.nextFloat() * 2 * PI.toFloat(),
      pace = 0.25F + random.nextFloat() * 0.5F,
    )
  }
}

/**
 * Draws the sky behind a screen: a gradient and stars that twinkle and drift with [LocalSkyTime]. The stars keep
 * their place in the window, so two screens that slide over each other show one sky. Without a sky it draws the
 * theme's background.
 */
@Composable
fun Modifier.skyBackdrop(): Modifier {
  val sky = LocalSky.current ?: return background(MaterialTheme.colorScheme.background)
  val time = LocalSkyTime.current
  val windowWidth = LocalWindowInfo.current.containerSize.width
  val stars = remember { starField() }
  var windowX by remember { mutableFloatStateOf(0F) }
  return onGloballyPositioned { windowX = it.positionInWindow().x }
    .drawBehind {
      drawRect(Brush.verticalGradient(listOf(sky.top, sky.bottom)))
      if (!sky.star.isSpecified) return@drawBehind
      drawStars(stars, time.floatValue, windowX, windowWidth, sky.star)
    }
}

/**
 * Draws [stars] at their place in a window [windowWidth] wide after [seconds] of twinkling and drifting, in a layer
 * that starts at [windowX]. [alpha] scales their brightness.
 */
internal fun DrawScope.drawStars(
  stars: List<Star>,
  seconds: Float,
  windowX: Float,
  windowWidth: Int,
  color: Color,
  alpha: Float = 1F,
) {
  stars.forEach { star ->
    val x = (star.x + seconds * DRIFT_PER_SECOND).mod(1F) * windowWidth - windowX
    if (x < 0F || x > size.width) return@forEach
    val twinkle = 0.55F + 0.45F * sin(seconds * star.pace + star.phase)
    drawCircle(
      color = color,
      radius = star.radius * density,
      center = Offset(x, star.y * size.height),
      alpha = twinkle * (1F - star.y) * STAR_ALPHA * alpha,
    )
  }
}

private const val STAR_COUNT = 70
private const val STAR_SEED = 20261208L
private const val STAR_ALPHA = 0.85F

/**
 * The share of the window's width the stars drift each second: once across in about half an hour.
 */
private const val DRIFT_PER_SECOND = 1F / 1800F
