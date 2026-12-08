package com.nordinary.hush.ui.home

import androidx.annotation.StringRes
import com.nordinary.hush.R

/**
 * The greeting for [hour] of the day (0 to 23): morning from 5, afternoon from 12, evening from 18 through the night.
 */
@StringRes
internal fun greetingRes(hour: Int): Int = when (hour) {
  in 5..11 -> R.string.greeting_morning
  in 12..17 -> R.string.greeting_afternoon
  else -> R.string.greeting_evening
}
