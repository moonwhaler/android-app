package com.github.ashutoshgngwr.noice.models

import com.github.ashutoshgngwr.noice.data.models.SoundGroupDto
import java.io.Serializable

data class SoundGroup(val id: String, val name: String) : Serializable

fun SoundGroupDto.toDomainEntity(): SoundGroup {
  return SoundGroup(id = id, name = name)
}

fun List<SoundGroupDto>.toDomainEntity(): List<SoundGroup> {
  return map { it.toDomainEntity() }
}
