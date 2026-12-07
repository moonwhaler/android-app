package com.nordinary.hush.data.models

import androidx.annotation.Keep
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.nordinary.hush.models.Credit

/**
 * A sound that the user imported or recorded. Its Opus file holds [frames] at 48 kHz: the loop
 * followed by a tail of [crossfadeFrames] that is crossfaded into the loop's head. [credit] names
 * the source of a sound imported from an online provider. [sourceFileName] names the file with the
 * whole audio the loop was cut from, where the loop starts [loopStartSeconds] in; sounds saved
 * without it have neither.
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
  val createdAt: Long,
  @Embedded(prefix = "credit_") val credit: Credit? = null,
  val sourceFileName: String? = null,
  val loopStartSeconds: Double? = null,
) {
  @Keep
  enum class Kind { IMPORT, RECORDING }
}
