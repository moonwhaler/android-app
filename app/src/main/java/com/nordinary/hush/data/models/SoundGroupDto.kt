package com.nordinary.hush.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sound_group")
data class SoundGroupDto(
  @PrimaryKey val id: String,
  val name: String,
)
