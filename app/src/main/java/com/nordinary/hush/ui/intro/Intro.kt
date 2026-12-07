package com.nordinary.hush.ui.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.nordinary.hush.R

/**
 * Draws the logo over the whole screen, then fades away and calls [onFinished]: the moon's disc
 * pops in, a shadow slides across it and leaves the crescent, and the three waves below draw
 * themselves from their middle outwards. A tap skips to the fade.
 */
@Composable
fun Intro(onFinished: () -> Unit) {
  val progress = remember { Animatable(0F) }
  var skipped by remember { mutableStateOf(false) }
  LaunchedEffect(skipped) {
    if (skipped) progress.snapTo(maxOf(progress.value, FADE_START))
    progress.animateTo(1F, tween(((1 - progress.value) * DURATION_MILLIS).toInt(), easing = LinearEasing))
    onFinished()
  }

  val background = colorResource(R.color.ic_launcher_background)
  val foreground = colorResource(R.color.ic_launcher_foreground)
  val waves = remember { WAVES.map { Wave(PathParser().parsePathString(it).toPath()) } }
  Canvas(
    Modifier
      .fillMaxSize()
      .pointerInput(Unit) { detectTapGestures { skipped = true } }
      .graphicsLayer { alpha = 1 - progress.value.phase(FADE_START, 1F) },
  ) {
    val t = progress.value
    drawRect(background)

    val logoSize = minOf(size.minDimension * 0.6F, 280.dp.toPx())
    val zoom = 1 + 0.15F * EaseInOutCubic.transform(t.phase(FADE_START, 1F))
    withTransform({
      translate(center.x - LOGO_CENTER.x, center.y - LOGO_CENTER.y)
      val scale = zoom * logoSize / VIEWPORT
      scale(scale, scale, LOGO_CENTER)
    }) {
      drawMoon(t, foreground, background)
      waves.forEachIndexed { index, wave ->
        val start = WAVES_START + index * WAVE_STAGGER
        wave.draw(this, t.phase(start, start + WAVE_SPAN, EaseOutCubic), foreground)
      }
    }
  }
}

private fun DrawScope.drawMoon(t: Float, foreground: Color, background: Color) {
  drawCircle(foreground, MOON_RADIUS * t.phase(0F, 0.22F, EaseOutBack), MOON_CENTER)
  val shadow = lerp(SHADOW_START, SHADOW_CENTER, t.phase(0.12F, 0.42F, EaseInOutCubic))
  drawCircle(background, SHADOW_RADIUS, shadow)
}

/**
 * A stroke of the logo that grows from its middle towards both ends.
 */
private class Wave(path: Path) {
  private val measure = PathMeasure().apply { setPath(path, false) }
  private val segment = Path()

  fun draw(scope: DrawScope, fraction: Float, color: Color) {
    if (fraction == 0F) return
    val middle = measure.length / 2
    segment.rewind()
    measure.getSegment(lerp(middle, 0F, fraction), lerp(middle, measure.length, fraction), segment)
    scope.drawPath(segment, color, style = Stroke(STROKE_WIDTH, cap = StrokeCap.Round))
  }
}

/**
 * How far this point in time is through the span from [start] to [end], eased.
 */
private fun Float.phase(start: Float, end: Float, easing: Easing = LinearEasing): Float =
  easing.transform(((this - start) / (end - start)).coerceIn(0F, 1F))

private const val DURATION_MILLIS = 2200
private const val FADE_START = 0.84F
private const val WAVES_START = 0.38F
private const val WAVE_STAGGER = 0.08F
private const val WAVE_SPAN = 0.28F

// The logo's geometry in the 108 units wide viewport of launcher_108.xml.
private const val VIEWPORT = 108F
private const val STROKE_WIDTH = 4F
private const val MOON_RADIUS = 17F
private const val SHADOW_RADIUS = 14.3F
private val LOGO_CENTER = Offset(54F, 53F)
private val MOON_CENTER = Offset(53.99F, 41F)
private val SHADOW_CENTER = Offset(62.04F, 34.46F)
private val SHADOW_START = Offset(88F, 13F)
private val WAVES = listOf(
  "M33 66C36.67 64.2 39.83 64.2 43.5 66C47.17 67.8 50.33 67.8 54 66C57.67 64.2 60.83 64.2 64.5 66C68.17 67.8 71.33 67.8 75 66",
  "M39.5 73C42.88 71.5 45.78 71.5 49.17 73C52.55 74.5 55.45 74.5 58.83 73C62.22 71.5 65.12 71.5 68.5 73",
  "M46 80C48.8 78.7 51.2 78.7 54 80C56.8 81.3 59.2 81.3 62 80",
)
