package com.nordinary.hush.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "preset")
data class PresetDto(
  @PrimaryKey val id: String,
  val name: String,
  val soundStatesJson: String,
)
