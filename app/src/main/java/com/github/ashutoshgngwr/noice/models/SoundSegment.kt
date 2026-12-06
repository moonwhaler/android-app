package com.github.ashutoshgngwr.noice.models

import com.github.ashutoshgngwr.noice.data.models.SoundSegmentDto

data class SoundSegment(
  val name: String,
  val basePath: String,
  val isBridgeSegment: Boolean,
  val from: String? = null,
  val to: String? = null,
) {

  init {
    if (isBridgeSegment) {
      require(from != null) { "from must not be null for bridge segments" }
      require(to != null) { "to must not be null for bridge segments" }
    }
  }

  /**
   * Returns the path of the segment's audio file, relative to the sound library root.
   */
  fun path(): String {
    return "${basePath}.mp3"
  }
}

fun List<SoundSegmentDto>.toDomainEntity(): List<SoundSegment> = map { dto ->
  SoundSegment(
    name = dto.name,
    isBridgeSegment = dto.isBridgeSegment,
    basePath = dto.basePath,
    to = dto.to,
    from = dto.from,
  )
}
