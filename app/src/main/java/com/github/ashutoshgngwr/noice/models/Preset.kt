package com.github.ashutoshgngwr.noice.models

import com.github.ashutoshgngwr.noice.data.models.PresetDto
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.Serializable
import java.lang.reflect.Type
import java.util.*

data class Preset(
  val id: String,
  val name: String,
  val soundStates: SortedMap<String, Float>,
) : Serializable {

  constructor(name: String, sounds: SortedMap<String, Float>)
    : this(UUID.randomUUID().toString(), name, sounds)

  companion object {
    val GSON_TYPE_SOUND_STATES: Type = TypeToken
      .getParameterized(SortedMap::class.java, String::class.java, Float::class.javaObjectType)
      .type
  }
}

fun PresetDto.toDomainEntity(gson: Gson): Preset {
  return Preset(
    id = id,
    name = name,
    soundStates = gson.fromJson(soundStatesJson, Preset.GSON_TYPE_SOUND_STATES),
  )
}

fun Preset.toRoomDto(gson: Gson): PresetDto {
  return PresetDto(
    id = id,
    name = name,
    soundStatesJson = gson.toJson(soundStates),
  )
}

