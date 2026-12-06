package com.nordinary.hush.models

import androidx.annotation.StringRes
import com.nordinary.hush.R

enum class SoundGroup(@StringRes val titleRes: Int) {
  NOISE(R.string.sound_group_noise),
  TEXTURE(R.string.sound_group_texture),
}
