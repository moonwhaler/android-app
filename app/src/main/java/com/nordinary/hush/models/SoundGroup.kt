package com.nordinary.hush.models

import androidx.annotation.StringRes
import com.nordinary.hush.R

enum class SoundGroup(@StringRes val titleRes: Int) {
  USER(R.string.sound_group_user),
  NOISE(R.string.sound_group_noise),
  WATER(R.string.sound_group_water),
  NATURE(R.string.sound_group_nature),
  PLACES(R.string.sound_group_places),
  HOME(R.string.sound_group_home),
}
