package com.nordinary.hush.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.nordinary.hush.data.models.AlarmDto
import com.nordinary.hush.data.models.PresetDto
import com.nordinary.hush.data.models.SoundGroupDto
import com.nordinary.hush.data.models.SoundMetadataDto
import com.nordinary.hush.data.models.SoundSegmentDto
import com.nordinary.hush.data.models.SoundSourceDto
import com.nordinary.hush.data.models.SoundTagCrossRef
import com.nordinary.hush.data.models.SoundTagDto

@Database(
  entities = [
    SoundGroupDto::class,
    SoundTagDto::class,
    SoundMetadataDto::class,
    SoundSegmentDto::class,
    SoundTagCrossRef::class,
    SoundSourceDto::class,
    AlarmDto::class,
    PresetDto::class,
  ],
  version = 1,
)
abstract class AppDatabase : RoomDatabase() {

  abstract fun sounds(): SoundDao

  abstract fun alarms(): AlarmDao

  abstract fun presets(): PresetDao
}
