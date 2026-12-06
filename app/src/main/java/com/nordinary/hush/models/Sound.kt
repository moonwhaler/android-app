package com.nordinary.hush.models

import com.nordinary.hush.data.models.SoundDto

data class Sound(val info: SoundInfo, val segments: List<SoundSegment>)

fun SoundDto.toDomainEntity(): Sound {
  return Sound(info = info.toDomainEntity(), segments = segments.toDomainEntity())
}
