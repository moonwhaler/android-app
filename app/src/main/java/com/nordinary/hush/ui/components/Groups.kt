package com.nordinary.hush.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nordinary.hush.ui.components.rememberSliderState
import com.nordinary.hush.ui.theme.LocalSky
import com.nordinary.hush.ui.theme.glassOr
import kotlin.math.roundToInt

class GroupScope internal constructor() {
  internal val rows = mutableListOf<@Composable () -> Unit>()

  fun row(content: @Composable () -> Unit) {
    rows += content
  }
}

private val OUTER_CORNER = 24.dp
private val INNER_CORNER = 6.dp

object RowGroupDefaults {
  /**
   * The row colour of groups on a bottom sheet or the player panel, which stands out from them in every theme.
   */
  val sheetRowColor: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerHighest
}

/**
 * Draws [build]'s rows as one rounded container with thin gaps between the rows, under an optional [title]. Groups on
 * a bottom sheet take [RowGroupDefaults.sheetRowColor] as their [rowColor].
 */
@Composable
fun RowGroup(
  modifier: Modifier = Modifier,
  title: String? = null,
  rowColor: Color = glassOr(MaterialTheme.colorScheme.surfaceContainer),
  build: GroupScope.() -> Unit,
) {
  val rows = GroupScope().apply(build).rows
  Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    if (title != null && LocalSky.current != null) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp),
        modifier = Modifier.padding(start = 16.dp, top = 28.dp, bottom = 10.dp),
      )
    } else if (title != null) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
      )
    }

    rows.forEachIndexed { index, row ->
      val top = if (index == 0) OUTER_CORNER else INNER_CORNER
      val bottom = if (index == rows.lastIndex) OUTER_CORNER else INNER_CORNER
      Surface(
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = rowColor,
        content = row,
      )
    }
  }
}

@Composable
fun ActionRow(
  title: String,
  modifier: Modifier = Modifier,
  summary: String? = null,
  @DrawableRes icon: Int? = null,
  enabled: Boolean = true,
  destructive: Boolean = false,
  onClick: (() -> Unit)? = null,
  leading: @Composable (() -> Unit)? = null,
  trailing: @Composable (() -> Unit)? = null,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = modifier
      .fillMaxWidth()
      .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
      .padding(horizontal = 20.dp, vertical = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      Icon(
        painterResource(icon),
        contentDescription = null,
        tint = if (destructive) colors.error else colors.onSurfaceVariant,
      )
      Spacer(Modifier.width(20.dp))
    }

    if (leading != null) {
      leading()
      Spacer(Modifier.width(16.dp))
    }

    Column(Modifier.weight(1F)) {
      RowTexts(title, summary, enabled, titleColor = if (destructive) colors.error else colors.onSurface)
    }

    if (trailing != null) {
      Spacer(Modifier.width(16.dp))
      trailing()
    }
  }
}

@Composable
fun SwitchRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  summary: String? = null,
  @DrawableRes icon: Int? = null,
) {
  val haptics = LocalHapticFeedback.current
  val toggle = { value: Boolean ->
    haptics.performHapticFeedback(if (value) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
    onCheckedChange(value)
  }

  ActionRow(
    title = title,
    summary = summary,
    icon = icon,
    modifier = modifier.toggleable(value = checked, role = Role.Switch, onValueChange = toggle),
    trailing = { Switch(checked = checked, onCheckedChange = null) },
  )
}

/**
 * A slider over whole steps of [range] that shows [valueLabel] of the current value and reports the final value
 * through [onValueChangeFinished].
 */
@Composable
fun SliderRow(
  title: String,
  value: Int,
  range: IntRange,
  valueLabel: @Composable (Int) -> String,
  onValueChangeFinished: (Int) -> Unit,
  modifier: Modifier = Modifier,
  summary: String? = null,
  trailing: @Composable (() -> Unit)? = null,
) {
  val haptics = LocalHapticFeedback.current
  val state = rememberSliderState(
    value.toFloat(),
    steps = range.last - range.first - 1,
    valueRange = range.first.toFloat()..range.last.toFloat(),
  )
  Column(modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1F)) {
        RowTexts(title, summary, enabled = true)
      }

      Text(
        text = valueLabel(state.value.roundToInt()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )

      trailing?.invoke()
    }

    Slider(
      state = state,
      onValueChange = {
        if (it.roundToInt() != state.value.roundToInt()) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        state.value = it
      },
      onValueChangeFinished = { onValueChangeFinished(state.value.roundToInt()) },
      track = { SliderDefaults.Track(sliderState = it, drawTick = { _, _ -> }) },
      modifier = Modifier.semantics { contentDescription = title },
    )
  }
}

/**
 * A connected button group for picking one of [options].
 */
@Composable
fun <T> ChoiceButtons(
  options: List<T>,
  selected: T,
  label: @Composable (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  icon: ((T) -> Int)? = null,
) {
  val haptics = LocalHapticFeedback.current
  Row(
    modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    options.forEachIndexed { index, option ->
      ToggleButton(
        checked = option == selected,
        onCheckedChange = {
          haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
          onSelect(option)
        },
        modifier = Modifier.weight(1F),
        colors = ToggleButtonDefaults.colors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
        shapes = when (index) {
          0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
          options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
          else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
      ) {
        if (icon != null) {
          Icon(painterResource(icon(option)), contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
        }

        Text(label(option), maxLines = 1)
      }
    }
  }
}

@Composable
fun <T> ChoiceRow(
  title: String,
  options: List<T>,
  selected: T,
  label: @Composable (T) -> String,
  onSelect: (T) -> Unit,
  icon: ((T) -> Int)? = null,
) {
  Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.size(12.dp))
    ChoiceButtons(options, selected, label, onSelect, icon = icon)
  }
}

@Composable
private fun ColumnScope.RowTexts(
  title: String,
  summary: String?,
  enabled: Boolean,
  titleColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  val alpha = if (enabled) 1F else 0.38F
  Text(
    text = title,
    style = MaterialTheme.typography.titleMedium,
    color = titleColor.copy(alpha = alpha),
  )

  if (summary != null) {
    Text(
      text = summary,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
    )
  }
}
