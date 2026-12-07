package com.nordinary.hush.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import kotlinx.coroutines.delay
import java.time.LocalTime

@Composable
fun HushTheme(appearance: Appearance, content: @Composable () -> Unit) {
  MaterialExpressiveTheme(
    colorScheme = rememberColorScheme(appearance, isDarkTheme(appearance)),
    motionScheme = MotionScheme.expressive(),
    content = content,
  )
}

@Composable
fun isDarkTheme(appearance: Appearance): Boolean {
  val minuteOfDay by produceState(currentMinuteOfDay(), appearance.nightWindow.enabled) {
    while (appearance.nightWindow.enabled) {
      value = currentMinuteOfDay()
      delay((60 - LocalTime.now().second) * 1000L)
    }
  }

  return appearance.isDark(isSystemInDarkTheme(), minuteOfDay)
}

@Composable
private fun rememberColorScheme(appearance: Appearance, dark: Boolean): ColorScheme {
  val context = LocalContext.current
  return remember(appearance.colorSource, appearance.contrast, appearance.pureBlack, dark) {
    colorScheme(context, appearance, dark)
  }
}

private fun colorScheme(context: Context, appearance: Appearance, dark: Boolean): ColorScheme {
  val scheme = when (val source = appearance.colorSource) {
    ColorSource.Wallpaper -> if (appearance.contrast == Contrast.STANDARD) {
      if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
      seedColorScheme(
        primary = context.getColor(android.R.color.system_accent1_500),
        secondary = context.getColor(android.R.color.system_accent2_500),
        dark = dark,
        contrast = appearance.contrast,
        style = PaletteStyle.TonalSpot,
      )
    }

    is ColorSource.Palette -> seedColorScheme(
      source.palette.seed,
      null,
      dark,
      appearance.contrast,
      PaletteStyle.TonalSpot,
    )

    is ColorSource.Custom -> seedColorScheme(
      source.primary,
      source.secondary,
      dark,
      appearance.contrast,
      PaletteStyle.Fidelity,
    )
  }

  return if (dark && appearance.pureBlack) scheme.toPureBlack() else scheme
}

internal fun seedColorScheme(
  primary: Int,
  secondary: Int?,
  dark: Boolean,
  contrast: Contrast,
  style: PaletteStyle,
): ColorScheme {
  return dynamicColorScheme(
    seedColor = Color(primary),
    isDark = dark,
    secondary = secondary?.let(::Color),
    style = style,
    contrastLevel = contrast.level,
  )
}

/**
 * Turns the background and lowest surfaces black and darkens the containers, so cards stay distinguishable.
 */
internal fun ColorScheme.toPureBlack(): ColorScheme {
  fun darker(color: Color) = lerp(color, Color.Black, 0.35F)
  return copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = darker(surfaceContainerLow),
    surfaceContainer = darker(surfaceContainer),
    surfaceContainerHigh = darker(surfaceContainerHigh),
    surfaceContainerHighest = darker(surfaceContainerHighest),
  )
}

private fun currentMinuteOfDay(): Int = LocalTime.now().let { it.hour * 60 + it.minute }
