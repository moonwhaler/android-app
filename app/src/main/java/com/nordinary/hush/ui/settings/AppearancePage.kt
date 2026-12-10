package com.nordinary.hush.ui.settings

import android.os.Build
import android.text.format.DateFormat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.materialkolor.PaletteStyle
import com.nordinary.hush.R
import com.nordinary.hush.repository.SettingsRepository.StartTab
import com.nordinary.hush.ui.components.ActionRow
import com.nordinary.hush.ui.components.ChoiceButtons
import com.nordinary.hush.ui.components.ChoiceRow
import com.nordinary.hush.ui.components.RowGroup
import com.nordinary.hush.ui.components.SwitchRow
import com.nordinary.hush.ui.components.TimeDialog
import com.nordinary.hush.ui.components.rememberSliderState
import com.nordinary.hush.ui.theme.ColorSource
import com.nordinary.hush.ui.theme.Contrast
import com.nordinary.hush.ui.theme.HushPalette
import com.nordinary.hush.ui.theme.ThemeMode
import com.nordinary.hush.ui.theme.isDarkTheme
import com.nordinary.hush.ui.theme.seedColorScheme
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import android.graphics.Color as AndroidColor

@Composable
internal fun AppearancePage(viewModel: SettingsViewModel) {
  val appearance by viewModel.appearance.collectAsStateWithLifecycle()
  val startTab by viewModel.startTab.collectAsStateWithLifecycle()
  val introEnabled by viewModel.introEnabled.collectAsStateWithLifecycle()
  val dark = isDarkTheme(appearance)
  val context = LocalContext.current
  var editingTime by rememberSaveable { mutableStateOf<Boolean?>(null) }

  RowGroup(title = stringResource(R.string.app_theme)) {
    row {
      ChoiceRow(
        title = stringResource(R.string.theme_mode),
        options = ThemeMode.entries,
        selected = appearance.mode,
        label = { stringResource(it.shortLabel) },
        onSelect = viewModel::setThemeMode,
        icon = {
          when (it) {
            ThemeMode.SYSTEM -> R.drawable.sym_brightness_auto
            ThemeMode.LIGHT -> R.drawable.sym_light_mode
            ThemeMode.DARK -> R.drawable.sym_dark_mode
          }
        },
      )
    }

    row {
      ChoiceRow(
        title = stringResource(R.string.contrast),
        options = Contrast.entries,
        selected = appearance.contrast,
        label = { stringResource(it.label) },
        onSelect = viewModel::setContrast,
      )
    }
  }

  RowGroup(title = stringResource(R.string.colors)) {
    row {
      ColorSourcePicker(
        selected = appearance.colorSource,
        dark = dark,
        contrast = appearance.contrast,
        onSelect = viewModel::setColorSource,
      )
    }

    val custom = appearance.colorSource as? ColorSource.Custom
    if (custom != null) {
      row {
        ColorPicker(stringResource(R.string.primary_color), custom.primary) {
          viewModel.setColorSource(custom.copy(primary = it))
        }
      }

      row {
        ColorPicker(stringResource(R.string.secondary_color), custom.secondary) {
          viewModel.setColorSource(custom.copy(secondary = it))
        }
      }
    }
  }

  RowGroup(title = stringResource(R.string.dark_theme)) {
    row {
      SwitchRow(
        title = stringResource(R.string.pure_black),
        summary = stringResource(R.string.pure_black_summary),
        checked = appearance.pureBlack,
        onCheckedChange = viewModel::setPureBlack,
      )
    }

    row {
      SwitchRow(
        title = stringResource(R.string.dark_at_night),
        summary = stringResource(R.string.dark_at_night_summary),
        checked = appearance.nightWindow.enabled,
        onCheckedChange = { viewModel.setNightWindow(appearance.nightWindow.copy(enabled = it)) },
      )
    }

    if (appearance.nightWindow.enabled) {
      row {
        ActionRow(
          title = stringResource(R.string.dark_at_night_start),
          onClick = { editingTime = true },
          trailing = { TimeText(appearance.nightWindow.startMinute) },
        )
      }

      row {
        ActionRow(
          title = stringResource(R.string.dark_at_night_end),
          onClick = { editingTime = false },
          trailing = { TimeText(appearance.nightWindow.endMinute) },
        )
      }
    }
  }

  RowGroup(title = stringResource(R.string.atmosphere)) {
    row {
      SwitchRow(
        title = stringResource(R.string.night_sky),
        summary = stringResource(R.string.night_sky_summary),
        checked = appearance.atmosphere,
        onCheckedChange = viewModel::setAtmosphere,
      )
    }

    if (appearance.atmosphere) {
      row {
        SwitchRow(
          title = stringResource(R.string.moving_stars),
          summary = stringResource(R.string.moving_stars_summary),
          checked = appearance.skyMotion,
          onCheckedChange = viewModel::setSkyMotion,
        )
      }

      if (appearance.contrast != Contrast.HIGH) {
        row {
          SwitchRow(
            title = stringResource(R.string.sky_follows_time),
            summary = stringResource(R.string.sky_follows_time_summary),
            checked = appearance.skyFollowsTime,
            onCheckedChange = viewModel::setSkyFollowsTime,
          )
        }
      }
    }
  }

  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    RowGroup(title = stringResource(R.string.language)) {
      row { LanguageRow() }
    }
  }

  RowGroup(title = stringResource(R.string.start_screen)) {
    row {
      ChoiceRow(
        title = stringResource(R.string.start_on),
        options = StartTab.entries,
        selected = startTab,
        label = {
          stringResource(
            when (it) {
              StartTab.SOUNDS -> R.string.sounds
              StartTab.PRESETS -> R.string.presets
              StartTab.LAST_USED -> R.string.last_used
            },
          )
        },
        onSelect = viewModel::setStartTab,
      )
    }

    row {
      SwitchRow(
        title = stringResource(R.string.intro),
        summary = stringResource(R.string.intro_summary),
        checked = introEnabled,
        onCheckedChange = viewModel::setIntroEnabled,
      )
    }
  }

  editingTime?.let { start ->
    val window = appearance.nightWindow
    TimeDialog(
      title = stringResource(if (start) R.string.dark_at_night_start else R.string.dark_at_night_end),
      minuteOfDay = if (start) window.startMinute else window.endMinute,
      is24Hour = DateFormat.is24HourFormat(context),
      onConfirm = {
        viewModel.setNightWindow(if (start) window.copy(startMinute = it) else window.copy(endMinute = it))
      },
      onDismiss = { editingTime = null },
    )
  }
}

@Composable
private fun TimeText(minuteOfDay: Int) {
  val formatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
  Text(
    text = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(formatter),
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
  )
}

private val ThemeMode.shortLabel: Int
  get() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_mode_system
    ThemeMode.LIGHT -> R.string.app_theme_light
    ThemeMode.DARK -> R.string.app_theme_dark
  }

@Composable
private fun ColorSourcePicker(
  selected: ColorSource,
  dark: Boolean,
  contrast: Contrast,
  onSelect: (ColorSource) -> Unit,
) {
  val custom = selected as? ColorSource.Custom ?: ColorSource.Custom(HushPalette.TIDE.seed, HushPalette.SAND.seed)
  val options = listOf(ColorSource.Wallpaper) + HushPalette.entries.map(ColorSource::Palette) + custom
  BoxWithConstraints(Modifier.padding(16.dp)) {
    val columns = ((maxWidth + SWATCH_GAP) / (SWATCH_MIN_WIDTH + SWATCH_GAP)).toInt().coerceAtLeast(1)
    val width = (maxWidth - SWATCH_GAP * (columns - 1)) / columns
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(SWATCH_GAP),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      maxItemsInEachRow = columns,
    ) {
      options.forEach { source ->
        SourceSwatch(source, selected, dark, contrast, Modifier.width(width), onClick = { onSelect(source) })
      }
    }
  }
}

@Composable
private fun SourceSwatch(
  source: ColorSource,
  selected: ColorSource,
  dark: Boolean,
  contrast: Contrast,
  modifier: Modifier,
  onClick: () -> Unit,
) {
  val context = LocalContext.current
  val scheme = remember(source, dark, contrast) {
    when (source) {
      ColorSource.Wallpaper -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

      is ColorSource.Palette -> seedColorScheme(source.palette.seed, null, dark, contrast, PaletteStyle.TonalSpot)

      is ColorSource.Custom -> seedColorScheme(
        source.primary,
        source.secondary,
        dark,
        contrast,
        PaletteStyle.Fidelity,
      )
    }
  }

  val label = when (source) {
    ColorSource.Wallpaper -> stringResource(R.string.color_source_wallpaper)
    is ColorSource.Palette -> stringResource(source.palette.label)
    is ColorSource.Custom -> stringResource(R.string.color_source_custom)
  }

  Swatch(
    scheme = scheme,
    label = label,
    selected =
    source::class == selected::class && (source as? ColorSource.Palette) == (selected as? ColorSource.Palette),
    onClick = onClick,
    modifier = modifier,
  )
}

@Composable
private fun Swatch(scheme: ColorScheme, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
  val haptics = LocalHapticFeedback.current
  val corner by animateDpAsState(if (selected) 14.dp else 20.dp, spring(dampingRatio = 0.5F, stiffness = 400F))
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier
      .semantics {
        this.selected = selected
        contentDescription = label
      }
      .clickable(role = Role.RadioButton) {
        haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
        onClick()
      },
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(60.dp)
        .clip(RoundedCornerShape(corner))
        .border(
          width = if (selected) 3.dp else 1.dp,
          color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
          shape = RoundedCornerShape(corner),
        )
        .padding(6.dp)
        .clip(RoundedCornerShape(corner - 4.dp)),
    ) {
      Canvas(Modifier.matchParentSize()) {
        val half = size.height / 2
        drawRect(scheme.primary, size = Size(size.width, half))
        drawRect(scheme.secondaryContainer, topLeft = Offset(0F, half), size = Size(size.width / 2, half))
        drawRect(scheme.tertiary, topLeft = Offset(size.width / 2, half), size = Size(size.width / 2, half))
      }

      if (selected) {
        Box(
          Modifier.size(26.dp).background(scheme.primaryContainer, RoundedCornerShape(13.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            painterResource(R.drawable.sym_check),
            contentDescription = null,
            tint = scheme.onPrimaryContainer,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    Spacer(Modifier.height(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      textAlign = TextAlign.Center,
    )
  }
}

private enum class Intensity(val saturation: Float, val label: Int) {
  SOFT(0.35F, R.string.color_intensity_soft),
  BALANCED(0.6F, R.string.color_intensity_balanced),
  VIVID(0.9F, R.string.color_intensity_vivid),
}

private const val COLOR_VALUE = 0.75F
private val SWATCH_MIN_WIDTH = 72.dp
private val SWATCH_GAP = 8.dp

/**
 * Picks a colour from a hue slider and an intensity.
 */
@Composable
private fun ColorPicker(title: String, color: Int, onChange: (Int) -> Unit) {
  val hsv = remember(color) { FloatArray(3).also { AndroidColor.colorToHSV(color, it) } }
  val hue = rememberSliderState(hsv[0], valueRange = 0F..360F)
  val intensity = Intensity.entries.minBy { kotlin.math.abs(it.saturation - hsv[1]) }
  fun colorOf(
    hue: Float,
    intensity: Intensity,
  ) = AndroidColor.HSVToColor(floatArrayOf(hue, intensity.saturation, COLOR_VALUE))

  Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(12.dp))
    Box(contentAlignment = Alignment.Center) {
      val rainbow = remember(intensity) {
        Brush.horizontalGradient((0..6).map { Color(colorOf(it * 60F, intensity)) })
      }

      Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).background(rainbow))
      Slider(
        state = hue,
        onValueChange = { hue.value = it },
        onValueChangeFinished = { onChange(colorOf(hue.value, intensity)) },
        modifier = Modifier.semantics { contentDescription = title },
        colors = SliderDefaults.colors(
          thumbColor = Color(colorOf(hue.value, intensity)),
          activeTrackColor = Color.Transparent,
          inactiveTrackColor = Color.Transparent,
        ),
      )
    }

    Spacer(Modifier.height(8.dp))
    ChoiceButtons(
      options = Intensity.entries,
      selected = intensity,
      label = { stringResource(it.label) },
      onSelect = { onChange(colorOf(hue.value, it)) },
    )
  }
}
