package com.nordinary.hush.models

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.io.Serializable

/**
 * User-presentable details of a sound in the library.
 */
data class SoundInfo(
  val id: String,
  val group: SoundGroup,
  @StringRes val nameRes: Int,
  @StringRes val descriptionRes: Int,
  @DrawableRes val iconRes: Int,
) : Serializable
