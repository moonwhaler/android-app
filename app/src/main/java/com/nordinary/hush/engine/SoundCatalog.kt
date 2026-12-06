package com.nordinary.hush.engine

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.nordinary.hush.R
import com.nordinary.hush.engine.source.BlueNoise
import com.nordinary.hush.engine.source.BrownNoise
import com.nordinary.hush.engine.source.GreyNoise
import com.nordinary.hush.engine.source.PinkNoise
import com.nordinary.hush.engine.source.RainSource
import com.nordinary.hush.engine.source.RumbleSource
import com.nordinary.hush.engine.source.SoundSource
import com.nordinary.hush.engine.source.SoundSourceFactory
import com.nordinary.hush.engine.source.SurfSource
import com.nordinary.hush.engine.source.VioletNoise
import com.nordinary.hush.engine.source.WhiteNoise
import com.nordinary.hush.engine.source.WindSource
import com.nordinary.hush.models.Preset
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.SoundInfo

/**
 * The sounds that Hush can play. Sound ids are stored in presets and must never change.
 */
object SoundCatalog {

  val entries: List<Entry> = listOf(
    noise("noise.white", R.string.sound_noise_white, R.string.sound_noise_white_description, ::WhiteNoise),
    noise("noise.pink", R.string.sound_noise_pink, R.string.sound_noise_pink_description, ::PinkNoise),
    noise("noise.brown", R.string.sound_noise_brown, R.string.sound_noise_brown_description, ::BrownNoise),
    noise("noise.grey", R.string.sound_noise_grey, R.string.sound_noise_grey_description, ::GreyNoise),
    noise("noise.blue", R.string.sound_noise_blue, R.string.sound_noise_blue_description, ::BlueNoise),
    noise("noise.violet", R.string.sound_noise_violet, R.string.sound_noise_violet_description, ::VioletNoise),
    texture(
      "texture.wind",
      R.string.sound_texture_wind,
      R.string.sound_texture_wind_description,
      R.drawable.ic_sound_wind,
      ::WindSource,
    ),
    texture(
      "texture.rumble",
      R.string.sound_texture_rumble,
      R.string.sound_texture_rumble_description,
      R.drawable.ic_sound_rumble,
      ::RumbleSource,
    ),
    texture(
      "texture.surf",
      R.string.sound_texture_surf,
      R.string.sound_texture_surf_description,
      R.drawable.ic_sound_surf,
      ::SurfSource,
    ),
    texture(
      "texture.rain",
      R.string.sound_texture_rain,
      R.string.sound_texture_rain_description,
      R.drawable.ic_sound_rain,
      ::RainSource,
    ),
  )

  private val entriesById = entries.associateBy { it.info.id }

  fun find(soundId: String): Entry? = entriesById[soundId]

  /**
   * @return [preset] without the sounds that are not in the catalog, or `null` if none remain.
   */
  fun playable(preset: Preset): Preset? {
    val soundStates = preset.soundStates.filterKeys { it in entriesById }
    if (soundStates.isEmpty()) return null
    return preset.copy(soundStates = soundStates.toSortedMap())
  }

  private fun noise(
    id: String,
    @StringRes nameRes: Int,
    @StringRes descriptionRes: Int,
    generator: (Int, Long) -> SoundSource,
  ) = entry(id, SoundGroup.NOISE, nameRes, descriptionRes, R.drawable.ic_sound_noise, generator)

  private fun texture(
    id: String,
    @StringRes nameRes: Int,
    @StringRes descriptionRes: Int,
    @DrawableRes iconRes: Int,
    generator: (Int, Long) -> SoundSource,
  ) = entry(id, SoundGroup.TEXTURE, nameRes, descriptionRes, iconRes, generator)

  private fun entry(
    id: String,
    group: SoundGroup,
    @StringRes nameRes: Int,
    @StringRes descriptionRes: Int,
    @DrawableRes iconRes: Int,
    generator: (Int, Long) -> SoundSource,
  ) = Entry(
    SoundInfo(id, group, nameRes, descriptionRes, iconRes),
    SoundSourceFactory { sampleRate, seed -> generator(sampleRate, seed) },
  )

  class Entry(val info: SoundInfo, val sourceFactory: SoundSourceFactory)
}
