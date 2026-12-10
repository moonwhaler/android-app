package com.nordinary.hush.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity

/**
 * The faint two-pixel outline of sound tiles and mix cards, in [contentColor], the colour of their text and icons,
 * so that it contrasts with their fill.
 */
@Composable
fun softEdge(contentColor: Color): BorderStroke =
  BorderStroke(with(LocalDensity.current) { EDGE_PIXELS.toDp() }, contentColor.copy(alpha = EDGE_ALPHA))

private const val EDGE_PIXELS = 2F
private const val EDGE_ALPHA = 0.3F
