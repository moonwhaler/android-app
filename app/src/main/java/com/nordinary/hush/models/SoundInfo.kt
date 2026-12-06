package com.nordinary.hush.models

import androidx.annotation.DrawableRes
import java.io.Serializable

/**
 * User-presentable details of a sound in the library. Recorded sounds list the works they are made
 * from in [credits]; generated sounds have none.
 */
data class SoundInfo(
  val id: String,
  val group: SoundGroup,
  val name: Text,
  val description: Text,
  @DrawableRes val iconRes: Int,
  val credits: List<Credit> = emptyList(),
) : Serializable
