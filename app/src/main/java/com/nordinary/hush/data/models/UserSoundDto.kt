package com.nordinary.hush.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A sound that the user imported or recorded. Its Opus file holds [frames] at 48 kHz: the loop
 * followed by a tail of [crossfadeFrames] that is crossfaded into the loop's head.
 */
@Entity(tableName = "user_sound")
data class UserSoundDto(
  @PrimaryKey val id: String,
  val name: String,
  val kind: Kind,
  val sourceName: String?,
  val fileName: String,
  val frames: Int,
  val crossfadeFrames: Int,
  val channels: Int,
  val createdAt: Long,
) {
  enum class Kind { IMPORT, RECORDING }
}
