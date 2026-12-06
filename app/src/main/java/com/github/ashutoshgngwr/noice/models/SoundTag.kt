package com.github.ashutoshgngwr.noice.models

import com.github.ashutoshgngwr.noice.data.models.SoundTagDto
import java.io.Serializable

data class SoundTag(val id: String, val name: String) : Serializable

fun SoundTagDto.toDomainEntity(): SoundTag {
  return SoundTag(id = id, name = name)
}

fun List<SoundTagDto>.toDomainEntity(): List<SoundTag> {
  return map { it.toDomainEntity() }
}
