package com.nordinary.hush.repository

import android.content.Context
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.room.withTransaction
import com.google.gson.Gson
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.models.Preset
import com.nordinary.hush.models.toDomainEntity
import com.nordinary.hush.models.toRoomDto
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Removes sounds from the saved presets when the sounds leave the library.
 */
@Singleton
class PresetSoundRemover @Inject constructor(
  @ApplicationContext private val context: Context,
  private val appDb: AppDatabase,
  private val gson: Gson,
) {

  /**
   * @return the saved presets that contain any of the sounds with [soundIds].
   */
  suspend fun presetsUsing(soundIds: Set<String>): List<Preset> {
    return appDb.presets().list().map { it.toDomainEntity(gson) }.filter { preset ->
      preset.soundStates.keys.any { it in soundIds }
    }
  }

  /**
   * Removes the sounds with [soundIds] from the saved presets and deletes the presets left without
   * sounds, with their shortcuts. [inTransaction] runs in the same database transaction.
   *
   * @return the ids of the deleted presets.
   */
  suspend fun removeSounds(soundIds: Set<String>, inTransaction: suspend () -> Unit = {}): List<String> {
    val deletedPresetIds = appDb.withTransaction {
      val deleted = mutableListOf<String>()
      presetsUsing(soundIds).forEach { preset ->
        val soundStates = preset.soundStates.filterKeys { it !in soundIds }
        if (soundStates.isEmpty()) {
          appDb.presets().deleteById(preset.id)
          deleted += preset.id
        } else {
          appDb.presets().save(preset.copy(soundStates = soundStates.toSortedMap()).toRoomDto(gson))
        }
      }

      inTransaction()
      deleted
    }

    ShortcutManagerCompat.removeDynamicShortcuts(context, deletedPresetIds)
    return deletedPresetIds
  }
}
