package com.nordinary.hush.repository

import android.content.Context
import com.nordinary.hush.R
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.engine.source.recorded.BedSpec
import com.nordinary.hush.engine.source.recorded.ClipRef
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.engine.source.recorded.RecordedSpec
import com.nordinary.hush.models.Credit
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.SoundInfo
import com.nordinary.hush.models.Text
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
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
  @ApplicationContext context: Context,
  private val appDb: AppDatabase,
  private val presetSoundRemover: PresetSoundRemover,
) {

  private val dir = File(context.filesDir, DIRECTORY)
  private val mutex = Mutex()

  /**
   * Emits the library entries of all user sounds, ordered by name.
   */
  fun entries(): Flow<List<SoundCatalog.Entry>> = appDb.userSounds().listFlow().map { sounds -> sounds.map(::toEntry) }

  /**
   * Emits the ids of all user sounds by where they come from.
   */
  fun idsBySource(): Flow<Map<UserSoundSource, Set<String>>> = appDb.userSounds().listFlow().map { sounds ->
    sounds.groupBy(UserSoundDto::source).mapValues { (_, group) -> group.map { it.id }.toSet() }
  }

  /**
   * Adds a sound to the library. [write] writes its Opus file at 48 kHz to the given file and returns
   * its frame count: the loop followed by a tail of [crossfadeFrames]. [original], if given, stores the
   * audio the loop was cut from. The files are deleted if writing fails. Files left without a sound by
   * earlier failures are deleted first. [credit] names the Freesound recording a sound comes from.
   *
   * @return the id of the new sound.
   */
  suspend fun add(
    name: String,
    kind: UserSoundDto.Kind,
    sourceName: String?,
    crossfadeFrames: Int,
    credit: Credit? = null,
    original: Original? = null,
    write: suspend (File) -> Int,
  ): String = mutex.withLock {
    deleteOrphanFiles()
    val (fileName, frames) = writeFile(FILE_SUFFIX, write)
    val sourceFileName = writeOriginal(original, fileName)
    val dto = UserSoundDto(
      id = "${SoundLibrary.USER_ID_PREFIX}${fileName.removeSuffix(FILE_SUFFIX)}",
      name = name,
      kind = kind,
      sourceName = sourceName,
      fileName = fileName,
      frames = frames,
      crossfadeFrames = crossfadeFrames,
      createdAt = System.currentTimeMillis(),
      credit = credit,
      sourceFileName = sourceFileName,
      loopStartSeconds = original?.loopStartSeconds,
    )

    withContext(NonCancellable) { appDb.userSounds().insert(dto) }
    dto.id
  }

  suspend fun get(id: String): UserSoundDto? = appDb.userSounds().getById(id)

  fun file(sound: UserSoundDto): File = File(dir, sound.fileName)

  /**
   * The file with the whole audio the loop of [sound] was cut from, if kept.
   */
  fun originalFile(sound: UserSoundDto): File? = sound.sourceFileName?.let { File(dir, it) }

  /**
   * Replaces the name and loop of the sound with [id], which keeps its place in presets. [write] works as in [add].
   * A kept original stays, with the loop now starting at [original]'s start; a sound without one keeps [original].
   */
  suspend fun replace(
    id: String,
    name: String,
    crossfadeFrames: Int,
    original: Original,
    write: suspend (File) -> Int,
  ): Unit = mutex.withLock {
    val sound = appDb.userSounds().getById(id) ?: throw IOException("no user sound $id")
    deleteOrphanFiles()
    val (fileName, frames) = writeFile(FILE_SUFFIX, write)
    val sourceFileName = sound.sourceFileName ?: writeOriginal(original, fileName)
    withContext(NonCancellable) {
      appDb.userSounds().update(
        sound.copy(
          name = name,
          fileName = fileName,
          frames = frames,
          crossfadeFrames = crossfadeFrames,
          sourceFileName = sourceFileName,
          loopStartSeconds = original.loopStartSeconds,
        ),
      )

      file(sound).delete()
    }
  }

  suspend fun rename(id: String, name: String) {
    appDb.userSounds().rename(id, name)
  }

  /**
   * Deletes the sound with [id] and removes it from the saved presets. Presets that contain no
   * other sound are deleted with their shortcuts. Runs to the end once started, even if the caller
   * is cancelled.
   *
   * @return the ids of the deleted presets.
   */
  suspend fun delete(id: String): List<String> = withContext(NonCancellable) {
    mutex.withLock {
      val sound = appDb.userSounds().getById(id) ?: return@withContext emptyList()
      val deletedPresetIds = presetSoundRemover.removeSounds(setOf(id)) { appDb.userSounds().deleteById(id) }
      file(sound).delete()
      originalFile(sound)?.delete()
      deletedPresetIds
    }
  }

  /**
   * Runs [block] with the directory of the sound files while no sound is added, replaced or deleted.
   */
  suspend fun <T> withFilesLocked(block: suspend (dir: File) -> T): T = mutex.withLock { block(dir) }

  /**
   * Writes a new file ending in [suffix] with [write] and returns its name and what [write] returned.
   */
  private suspend fun <T> writeFile(suffix: String, write: suspend (File) -> T): Pair<String, T> {
    val file = File(dir, "${UUID.randomUUID()}$suffix")
    val result = try {
      write(file)
    } catch (e: Throwable) {
      file.delete()
      throw e
    }

    return file.name to result
  }

  /**
   * Writes [original] to a new file and returns its name, or deletes the loop file [loopFileName] if that fails.
   */
  private suspend fun writeOriginal(original: Original?, loopFileName: String): String? {
    original ?: return null
    return try {
      writeFile(ORIGINAL_SUFFIX, original.write).first
    } catch (e: Throwable) {
      File(dir, loopFileName).delete()
      throw e
    }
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
      sound.credit != null -> Text.Res(
        R.string.user_sound_from_freesound,
        listOf(sound.credit.title, sound.credit.author),
      )

      sound.kind == UserSoundDto.Kind.RECORDING -> {
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(sound.createdAt))
        Text.Res(R.string.user_sound_recorded_on, listOf(date))
      }

      sound.sourceName != null -> Text.Res(R.string.user_sound_imported_from, listOf(sound.sourceName))

      else -> Text.Res(R.string.user_sound_imported)
    }

    val icon = if (sound.kind == UserSoundDto.Kind.RECORDING) R.drawable.ic_sound_mic else R.drawable.ic_sound_file
    val clip = ClipRef(ClipSource.File(file(sound).path), sound.frames)
    return SoundCatalog.Entry(
      SoundInfo(sound.id, SoundGroup.USER, Text.Plain(sound.name), description, icon, listOfNotNull(sound.credit)),
      SoundCatalog.Source.Recorded(RecordedSpec(BedSpec(clip, sound.crossfadeFrames), emptyList())),
    )
  }

  /**
   * The audio a sound's loop was cut from: [write] stores it to the given file, and the loop starts
   * [loopStartSeconds] into it.
   */
  class Original(val loopStartSeconds: Double, val write: suspend (File) -> Unit)

  private companion object {
    const val DIRECTORY = "user_sounds"
    const val FILE_SUFFIX = ".ogg"
    const val ORIGINAL_SUFFIX = ".original"
  }
}

/**
 * Where a user sound comes from: the microphone, a file, or Freesound.
 */
enum class UserSoundSource { RECORDING, IMPORT, FREESOUND }

val UserSoundDto.source: UserSoundSource
  get() = when {
    credit != null -> UserSoundSource.FREESOUND
    kind == UserSoundDto.Kind.RECORDING -> UserSoundSource.RECORDING
    else -> UserSoundSource.IMPORT
  }
