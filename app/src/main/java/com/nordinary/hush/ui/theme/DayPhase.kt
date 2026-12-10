package com.nordinary.hush.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import kotlin.math.abs

/**
 * The times of day the sky shows, each from [startMinute] (minutes after midnight) to the next one's start.
 */
enum class DayPhase(val startMinute: Int) {
  MORNING(5 * 60),
  MIDDAY(11 * 60),
  DUSK(17 * 60),
  NIGHT(21 * 60),
}

/**
 * The sky at a minute of the day: [blend] (0 to 1) of the way from [from]'s look to [to]'s. Outside the hour around
 * a phase's start both are the same phase.
 */
data class SkyMoment(val from: DayPhase, val to: DayPhase, val blend: Float) {
  /**
   * Morning or midday is the nearer phase, so a sun stands in the sky.
   */
  val daylight: Boolean
    get() = (if (blend < 0.5F) from else to).let { it == DayPhase.MORNING || it == DayPhase.MIDDAY }
}

/**
 * The sky at [minuteOfDay]: one phase, or within [BLEND_MINUTES] of a phase's start the eased blend from the phase
 * before, half way at the start itself.
 */
fun skyMoment(minuteOfDay: Int): SkyMoment {
  val phases = DayPhase.entries
  phases.forEachIndexed { index, next ->
    val offset = (minuteOfDay - next.startMinute + MINUTES_PER_DAY / 2).mod(MINUTES_PER_DAY) - MINUTES_PER_DAY / 2
    if (abs(offset) < BLEND_MINUTES) {
      val linear = (offset + BLEND_MINUTES) / (2F * BLEND_MINUTES)
      return SkyMoment(phases[(index - 1).mod(phases.size)], next, linear * linear * (3 - 2 * linear))
    }
  }

  val phase = phases.lastOrNull { it.startMinute <= minuteOfDay } ?: DayPhase.NIGHT
  return SkyMoment(phase, phase, 0F)
}

/**
 * What the sky shows: a gradient from [top] to [bottom], stars at [starAlpha], the glow of a sun in [sun] (its alpha
 * the glow's strength) centred at [sunX] of the window's width and [sunY] of the sky's height and reaching [sunReach]
 * window widths, drifting haze in [haze] and a mist along the bottom in [mist].
 */
data class SkyLook(
  val top: Color,
  val bottom: Color,
  val starAlpha: Float,
  val sun: Color,
  val sunX: Float,
  val sunY: Float,
  val sunReach: Float,
  val haze: Color,
  val mist: Color,
)

fun lerp(start: SkyLook, stop: SkyLook, fraction: Float): SkyLook = SkyLook(
  top = lerp(start.top, stop.top, fraction),
  bottom = lerp(start.bottom, stop.bottom, fraction),
  starAlpha = lerp(start.starAlpha, stop.starAlpha, fraction),
  sun = lerp(start.sun, stop.sun, fraction),
  sunX = lerp(start.sunX, stop.sunX, fraction),
  sunY = lerp(start.sunY, stop.sunY, fraction),
  sunReach = lerp(start.sunReach, stop.sunReach, fraction),
  haze = lerp(start.haze, stop.haze, fraction),
  mist = lerp(start.mist, stop.mist, fraction),
)

/**
 * The look of [moment] for [scheme]: natural colours of each phase, each mixed with a little of the scheme's primary
 * hue, deep on a [dark] sky and pale on a light one. On a [pureBlack] sky the gradient is black and the lights
 * are fainter.
 */
internal fun skyLook(moment: SkyMoment, scheme: ColorScheme, dark: Boolean, pureBlack: Boolean): SkyLook {
  val from = phaseLook(moment.from, scheme, dark, pureBlack)
  return if (moment.from == moment.to) from else lerp(from, phaseLook(moment.to, scheme, dark, pureBlack), moment.blend)
}

/**
 * Today's night sky: the deep sky with stars, or the light wash of the primary without them. Nothing else shows.
 */
internal fun nightLook(scheme: ColorScheme, dark: Boolean, pureBlack: Boolean): SkyLook {
  val (top, bottom) = when {
    !dark -> lerp(scheme.surface, scheme.primaryContainer, 0.6F) to scheme.surface
    pureBlack -> Color.Black to Color.Black
    else -> lerp(scheme.surface, Color.Black, 0.6F) to lerp(scheme.surface, scheme.primaryContainer, 0.45F)
  }

  return SkyLook(
    top = top,
    bottom = bottom,
    starAlpha = if (dark) 1F else 0F,
    sun = Color.Transparent,
    sunX = 0.5F,
    sunY = 1.25F,
    sunReach = 0.8F,
    haze = Color.Transparent,
    mist = Color.Transparent,
  )
}

private fun phaseLook(phase: DayPhase, scheme: ColorScheme, dark: Boolean, pureBlack: Boolean): SkyLook {
  val accent = scheme.primary.hueAndSaturation().first
  fun natural(hue: Float, saturation: Float, lightness: Float, alpha: Float = 1F): Color {
    val tint = Color.hsl(accent, saturation, lightness)
    return lerp(Color.hsl(hue, saturation, lightness), tint, PALETTE_PULL).copy(alpha = alpha)
  }

  val look = when (phase) {
    DayPhase.NIGHT -> {
      val haze = Color.White.copy(alpha = if (dark) NIGHT_HAZE else 0F)
      return nightLook(scheme, dark, pureBlack).copy(haze = haze)
    }

    DayPhase.MORNING -> if (dark) {
      SkyLook(
        top = natural(228F, 0.38F, 0.12F),
        bottom = natural(32F, 0.34F, 0.21F),
        starAlpha = 0.3F,
        sun = natural(38F, 0.8F, 0.45F, 0.22F),
        sunX = 0.18F,
        sunY = 1F,
        sunReach = 0.9F,
        haze = natural(340F, 0.3F, 0.6F, 0.1F),
        mist = natural(36F, 0.45F, 0.28F, 0.28F),
      )
    } else {
      SkyLook(
        top = natural(30F, 0.75F, 0.9F),
        bottom = natural(345F, 0.55F, 0.95F),
        starAlpha = 0F,
        sun = natural(40F, 0.95F, 0.72F, 0.45F),
        sunX = 0.18F,
        sunY = 1F,
        sunReach = 0.9F,
        haze = Color.White.copy(alpha = 0.45F),
        mist = natural(350F, 0.7F, 0.93F, 0.6F),
      )
    }

    DayPhase.MIDDAY -> if (dark) {
      SkyLook(
        top = natural(215F, 0.4F, 0.12F),
        bottom = natural(205F, 0.3F, 0.25F),
        starAlpha = 0F,
        sun = natural(48F, 0.6F, 0.7F, 0.14F),
        sunX = 0.85F,
        sunY = 0.04F,
        sunReach = 1.1F,
        haze = natural(210F, 0.25F, 0.7F, 0.06F),
        mist = natural(205F, 0.3F, 0.4F, 0F),
      )
    } else {
      SkyLook(
        top = natural(205F, 0.65F, 0.86F),
        bottom = natural(200F, 0.45F, 0.95F),
        starAlpha = 0F,
        sun = natural(50F, 1F, 0.92F, 0.7F),
        sunX = 0.85F,
        sunY = 0.04F,
        sunReach = 1.1F,
        haze = Color.White.copy(alpha = 0.5F),
        mist = natural(200F, 0.45F, 0.95F, 0F),
      )
    }

    DayPhase.DUSK -> if (dark) {
      SkyLook(
        top = natural(280F, 0.42F, 0.09F),
        bottom = natural(10F, 0.48F, 0.19F),
        starAlpha = 0.5F,
        sun = natural(25F, 0.85F, 0.42F, 0.2F),
        sunX = 0.82F,
        sunY = 1F,
        sunReach = 0.9F,
        haze = natural(300F, 0.25F, 0.55F, 0.08F),
        mist = natural(18F, 0.55F, 0.26F, 0.26F),
      )
    } else {
      SkyLook(
        top = natural(265F, 0.4F, 0.88F),
        bottom = natural(28F, 0.75F, 0.91F),
        starAlpha = 0F,
        sun = natural(25F, 0.9F, 0.7F, 0.45F),
        sunX = 0.82F,
        sunY = 1F,
        sunReach = 0.9F,
        haze = Color.White.copy(alpha = 0.4F),
        mist = natural(30F, 0.8F, 0.9F, 0.6F),
      )
    }
  }

  if (!pureBlack || !dark) return look
  return look.copy(
    top = Color.Black,
    bottom = Color.Black,
    sun = look.sun.copy(alpha = look.sun.alpha * PURE_BLACK_LIGHT),
    haze = look.haze.copy(alpha = look.haze.alpha * PURE_BLACK_LIGHT),
    mist = look.mist.copy(alpha = look.mist.alpha * PURE_BLACK_LIGHT),
  )
}

private const val MINUTES_PER_DAY = 24 * 60
private const val BLEND_MINUTES = 30
private const val PALETTE_PULL = 0.25F
private const val NIGHT_HAZE = 0.025F
private const val PURE_BLACK_LIGHT = 0.5F
