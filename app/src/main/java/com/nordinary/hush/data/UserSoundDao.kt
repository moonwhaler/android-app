package com.nordinary.hush.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.nordinary.hush.data.models.UserSoundDto
import kotlinx.coroutines.flow.Flow

@Dao
abstract class UserSoundDao {

  @Insert
  abstract suspend fun insert(sound: UserSoundDto)

  @Upsert
  abstract suspend fun upsert(sound: UserSoundDto)

  @Update
  abstract suspend fun update(sound: UserSoundDto)

  @Query("UPDATE user_sound SET name = :name WHERE id = :id")
  abstract suspend fun rename(id: String, name: String)

  @Query("DELETE FROM user_sound WHERE id = :id")
  abstract suspend fun deleteById(id: String)

  @Query("SELECT * FROM user_sound WHERE id = :id")
  abstract suspend fun getById(id: String): UserSoundDto?

  @Query(
    "SELECT fileName FROM user_sound UNION ALL SELECT sourceFileName FROM user_sound WHERE sourceFileName NOT NULL",
  )
  abstract suspend fun fileNames(): List<String>

  @Query("SELECT * FROM user_sound ORDER BY name COLLATE NOCASE ASC")
  abstract suspend fun list(): List<UserSoundDto>

  @Query("SELECT * FROM user_sound ORDER BY name COLLATE NOCASE ASC")
  abstract fun listFlow(): Flow<List<UserSoundDto>>
}
