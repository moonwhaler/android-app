package com.nordinary.hush.ui.components

import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable

/**
 * The state of a modal bottom sheet that opens fully expanded and has no partially expanded stop.
 */
@Composable
fun rememberExpandedSheetState(): SheetState = rememberBottomSheetState(
  initialValue = SheetValue.Hidden,
  enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
)
