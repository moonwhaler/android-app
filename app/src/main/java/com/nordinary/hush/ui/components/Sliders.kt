package com.nordinary.hush.ui.components

import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember

/**
 * A slider state that keeps itself across recompositions and moves to [value] whenever [value] changes, so a drag is
 * not interrupted while the owner of the value follows it.
 */
@Composable
fun rememberSliderState(
  value: Float,
  steps: Int = 0,
  valueRange: ClosedFloatingPointRange<Float> = 0F..1F,
): SliderState {
  val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
  LaunchedEffect(state, value) { state.value = value }
  return state
}
