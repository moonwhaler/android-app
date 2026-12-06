package com.nordinary.hush.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.nordinary.hush.data.models.AlarmDto
import com.nordinary.hush.data.models.PresetDto
import com.nordinary.hush.data.models.SoundGroupDto
import com.nordinary.hush.data.models.SoundMetadataDto
import com.nordinary.hush.data.models.SoundSegmentDto
import com.nordinary.hush.data.models.SoundSourceDto
import com.nordinary.hush.data.models.SoundTagCrossRef
import com.nordinary.hush.data.models.SoundTagDto
import java.util.*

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
@TypeConverters(AppDatabaseTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {

  abstract fun sounds(): SoundDao

  abstract fun alarms(): AlarmDao

  abstract fun presets(): PresetDao
}

class AppDatabaseTypeConverters {

  @TypeConverter
  fun fromTimestamp(value: Long?): Date? {
    return value?.let { Date(it) }
  }

  @TypeConverter
  fun dateToTimestamp(date: Date?): Long? {
    return date?.time
  }
}
