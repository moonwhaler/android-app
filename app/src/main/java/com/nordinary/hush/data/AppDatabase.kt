package com.nordinary.hush.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import com.nordinary.hush.data.models.AlarmDto
import com.nordinary.hush.data.models.PresetDto

@Database(
  entities = [
    AlarmDto::class,
    PresetDto::class,
  ],
  version = 2,
  autoMigrations = [
    AutoMigration(from = 1, to = 2, spec = AppDatabase.DropSoundLibrary::class),
  ],
)
abstract class AppDatabase : RoomDatabase() {

  abstract fun alarms(): AlarmDao

  abstract fun presets(): PresetDao

  @DeleteTable(tableName = "sound_group")
  @DeleteTable(tableName = "sound_metadata")
  @DeleteTable(tableName = "sound_segment")
  @DeleteTable(tableName = "sound_source")
  @DeleteTable(tableName = "sounds_tags")
  @DeleteTable(tableName = "sound_tag")
  class DropSoundLibrary : AutoMigrationSpec
}
