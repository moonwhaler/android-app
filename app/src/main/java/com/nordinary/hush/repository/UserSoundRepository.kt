package com.nordinary.hush.repository

import android.content.Context
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.room.withTransaction
import com.google.gson.Gson
import com.nordinary.hush.R
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.engine.source.recorded.BedSpec
import com.nordinary.hush.engine.source.recorded.ClipRef
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.engine.source.recorded.RecordedSpec
import com.nordinary.hush.models.Preset
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.Text
import com.nordinary.hush.models.toDomainEntity
import com.nordinary.hush.models.toRoomDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores the sounds that the user imported or recorded, as rows of the `user_sound` table and Opus
 * files in the app's private storage.
 */
@Singleton
class UserSoundRepository @Inject constructor(
  @ApplicationContext private val context: Context,
  private val appDb: AppDatabase,
  private val gson: Gson,
) {

  private val dir = File(context.filesDir, DIRECTORY)

  /**
   * Emits the library entries of all user sounds, ordered by name.
   */
  fun entries(): Flow<List<SoundCatalog.Entry>> = appDb.userSounds().listFlow().map { sounds -> sounds.map(::toEntry) }

  /**
   * Adds a sound to the library. [write] writes its Opus file at 48 kHz to the given file and returns
   * its frame count: the loop followed by a tail of [crossfadeFrames]. The file is deleted if [write]
   * fails. Files left without a sound by earlier failures are deleted first.
   *
   * @return the id of the new sound.
   */
  suspend fun add(
    name: String,
    kind: UserSoundDto.Kind,
    sourceName: String?,
    crossfadeFrames: Int,
    write: suspend (File) -> Int,
  ): String {
    deleteOrphanFiles()
    val uuid = UUID.randomUUID().toString()
    val file = File(dir, "$uuid.ogg")
    val frames = try {
      write(file)
    } catch (e: Throwable) {
      file.delete()
      throw e
    }

    val dto = UserSoundDto(
      id = "${SoundLibrary.USER_ID_PREFIX}$uuid",
      name = name,
      kind = kind,
      sourceName = sourceName,
      fileName = file.name,
      frames = frames,
      crossfadeFrames = crossfadeFrames,
      createdAt = System.currentTimeMillis(),
    )

    withContext(NonCancellable) { appDb.userSounds().insert(dto) }
    return dto.id
  }

  suspend fun rename(id: String, name: String) {
    appDb.userSounds().rename(id, name)
  }

  /**
   * @return the saved presets that contain the sound with [id].
   */
  suspend fun presetsUsing(id: String): List<Preset> {
    return appDb.presets().list().map { it.toDomainEntity(gson) }.filter { id in it.soundStates }
  }

  /**
   * Deletes the sound with [id] and removes it from the saved presets. Presets that contain no
   * other sound are deleted with their shortcuts. Runs to the end once started, even if the caller
   * is cancelled.
   *
   * @return the ids of the deleted presets.
   */
  suspend fun delete(id: String): List<String> = withContext(NonCancellable) {
    val sound = appDb.userSounds().getById(id) ?: return@withContext emptyList()
    val deletedPresetIds = appDb.withTransaction {
      val deleted = mutableListOf<String>()
      presetsUsing(id).forEach { preset ->
        val soundStates = preset.soundStates.filterKeys { it != id }
        if (soundStates.isEmpty()) {
          appDb.presets().deleteById(preset.id)
          deleted += preset.id
        } else {
          appDb.presets().save(preset.copy(soundStates = soundStates.toSortedMap()).toRoomDto(gson))
        }
      }

      appDb.userSounds().deleteById(id)
      deleted
    }

    File(dir, sound.fileName).delete()
    ShortcutManagerCompat.removeDynamicShortcuts(context, deletedPresetIds)
    deletedPresetIds
  }

  private suspend fun deleteOrphanFiles() {
    val fileNames = appDb.userSounds().fileNames().toHashSet()
    withContext(Dispatchers.IO) {
      dir.mkdirs()
      dir.listFiles { file -> file.name !in fileNames }?.forEach { it.delete() }
    }
  }

  private fun toEntry(sound: UserSoundDto): SoundCatalog.Entry {
    val description = when {
      sound.kind == UserSoundDto.Kind.RECORDING -> {
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(sound.createdAt))
        Text.Res(R.string.user_sound_recorded_on, listOf(date))
      }

      sound.sourceName != null -> Text.Res(R.string.user_sound_imported_from, listOf(sound.sourceName))

      else -> Text.Res(R.string.user_sound_imported)
    }

    val icon = if (sound.kind == UserSoundDto.Kind.RECORDING) R.drawable.ic_sound_mic else R.drawable.ic_sound_file
    val clip = ClipRef(ClipSource.File(File(dir, sound.fileName).path), sound.frames)
    return SoundCatalog.Entry(
      SoundInfo(sound.id, SoundGroup.USER, Text.Plain(sound.name), description, icon),
      SoundCatalog.Source.Recorded(RecordedSpec(BedSpec(clip, sound.crossfadeFrames), emptyList())),
    )
  }

  private companion object {
    const val DIRECTORY = "user_sounds"
  }
}
