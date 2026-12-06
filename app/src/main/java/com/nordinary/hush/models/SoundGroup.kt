package com.nordinary.hush.models

import com.nordinary.hush.data.models.SoundGroupDto
import java.io.Serializable

data class SoundGroup(val id: String, val name: String) : Serializable

fun SoundGroupDto.toDomainEntity(): SoundGroup {
  return SoundGroup(id = id, name = name)
}

fun List<SoundGroupDto>.toDomainEntity(): List<SoundGroup> {
  return map { it.toDomainEntity() }
}
