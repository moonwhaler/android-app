package com.nordinary.hush.models

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.io.Serializable

/**
 * User-presentable details of a sound in the library. Recorded sounds list the works they are made
 * from in [credits]; generated sounds have none.
 */
data class SoundInfo(
  val id: String,
  val group: SoundGroup,
  @StringRes val nameRes: Int,
  @StringRes val descriptionRes: Int,
  @DrawableRes val iconRes: Int,
  val credits: List<Credit> = emptyList(),
) : Serializable
