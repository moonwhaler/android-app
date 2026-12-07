package com.nordinary.hush.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.nordinary.hush.AppDispatchers
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.models.Credit
import com.nordinary.hush.models.Preset
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.Text
import com.nordinary.hush.models.toRoomDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class UserSoundRepositoryTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val gson = Gson()
  private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
  private val repository =
    UserSoundRepository(
      context,
      db,
      PresetSoundRemover(db, gson, PresetShortcuts(context, AppDispatchers(io = Dispatchers.IO))),
    )

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun add_listsTheSound() = runTest {
    val id = save("Rain", UserSoundDto.Kind.IMPORT, "rain.mp3")
    val entry = repository.entries().first().single()
    assertEquals(id, entry.info.id)
    assertTrue(id.startsWith(SoundLibrary.USER_ID_PREFIX))
    assertEquals(SoundGroup.USER, entry.info.group)
    assertEquals(Text.Plain("Rain"), entry.info.name)
    assertEquals(listOf("rain.mp3"), (entry.info.description as Text.Res).args)

    val bed = requireNotNull((entry.source as SoundCatalog.Source.Recorded).spec.bed)
    assertEquals(96_000, bed.clip.frames)
    assertEquals(4_800, bed.crossfadeFrames)
    assertTrue(soundFile().isFile)
  }

  @Test
  fun add_keepsTheCredit() = runTest {
    val credit =
      Credit(
        "Rain.wav",
        "someone",
        "CC BY 4.0",
        "https://creativecommons.org/licenses/by/4.0/",
        "https://freesound.org/s/1/",
      )
    repository.add("Rain", UserSoundDto.Kind.IMPORT, "Rain.wav", 4_800, credit) { file ->
      file.writeBytes(ByteArray(8))
      96_000
    }

    val info = repository.entries().first().single().info
    assertEquals(listOf(credit), info.credits)
    assertEquals(listOf("Rain.wav", "someone"), (info.description as Text.Res).args)
  }

  @Test
  fun add_deletesTheFileWhenWritingFails() = runTest {
    var written: File? = null
    val result = runCatching {
      repository.add("Rain", UserSoundDto.Kind.IMPORT, null, 4_800) { file ->
        written = file.apply { writeBytes(ByteArray(16)) }
        throw IOException("encoder failed")
      }
    }

    assertTrue(result.exceptionOrNull() is IOException)
    assertFalse(requireNotNull(written).exists())
    assertTrue(repository.entries().first().isEmpty())
  }

  @Test
  fun add_deletesFilesWithoutSound() = runTest {
    val id = save("Rain", UserSoundDto.Kind.IMPORT, null)
    val kept = soundFile()
    val orphan = File(kept.parentFile, "orphan.ogg").apply { writeBytes(ByteArray(16)) }
    save("Storm", UserSoundDto.Kind.IMPORT, null)
    assertFalse(orphan.exists())
    assertTrue(kept.exists())
    assertTrue(repository.entries().first().any { it.info.id == id })
  }

  @Test
  fun rename() = runTest {
    val id = save("Rain", UserSoundDto.Kind.RECORDING, null)
    repository.rename(id, "Storm")
    assertEquals(Text.Plain("Storm"), repository.entries().first().single().info.name)
  }

  @Test
  fun replace_swapsTheAudioAndKeepsTheId() = runTest {
    val id = save("Rain", UserSoundDto.Kind.IMPORT, "rain.mp3")
    val old = soundFile()
    repository.replace(id, "Storm", 2_400, original(1.0)) { file ->
      file.writeBytes(ByteArray(8))
      48_000
    }

    val entry = repository.entries().first().single()
    assertEquals(id, entry.info.id)
    assertEquals(Text.Plain("Storm"), entry.info.name)
    assertEquals(listOf("rain.mp3"), (entry.info.description as Text.Res).args)
    val bed = requireNotNull((entry.source as SoundCatalog.Source.Recorded).spec.bed)
    assertEquals(48_000, bed.clip.frames)
    assertEquals(2_400, bed.crossfadeFrames)
    assertFalse(old.exists())
    assertTrue(soundFile().isFile)
  }

  @Test
  fun replace_keepsTheSoundWhenWritingFails() = runTest {
    val id = save("Rain", UserSoundDto.Kind.IMPORT, null)
    val old = soundFile()
    val result =
      runCatching { repository.replace(id, "Storm", 2_400, original(1.0)) { throw IOException("encoder failed") } }

    assertTrue(result.exceptionOrNull() is IOException)
    assertEquals(Text.Plain("Rain"), repository.entries().first().single().info.name)
    assertEquals(old, soundFile())
    assertTrue(old.isFile)
  }

  @Test
  fun delete_removesTheSoundFromPresets() = runTest {
    val id = save("Rain", UserSoundDto.Kind.RECORDING, null)
    val file = soundFile()
    val mixed = Preset("mixed", "Mixed", sortedMapOf(id to 1F, "noise.pink" to 0.5F))
    val alone = Preset("alone", "Alone", sortedMapOf(id to 1F))
    val other = Preset("other", "Other", sortedMapOf("noise.white" to 1F))
    listOf(mixed, alone, other).forEachIndexed { i, preset -> db.presets().save(preset.toRoomDto(gson, i)) }
    assertEquals(
      setOf("mixed", "alone"),
      PresetSoundRemover(
        db,
        gson,
        PresetShortcuts(context, AppDispatchers(io = Dispatchers.IO)),
      ).presetsUsing(setOf(id)).map {
        it.id
      }.toSet(),
    )

    assertEquals(listOf("alone"), repository.delete(id))
    assertTrue(repository.entries().first().isEmpty())
    assertFalse(file.exists())
    assertNull(db.presets().getById("alone"))
    assertEquals(gson.toJson(sortedMapOf("noise.pink" to 0.5F)), db.presets().getById("mixed")?.soundStatesJson)
    assertEquals(other.toRoomDto(gson, sortOrder = 2), db.presets().getById("other"))
  }

  @Test
  fun add_keepsTheOriginal() = runTest {
    val id = repository.add("Rain", UserSoundDto.Kind.RECORDING, null, 4_800, original = original(2.5)) { file ->
      file.writeBytes(ByteArray(16))
      96_000
    }

    val sound = requireNotNull(repository.get(id))
    assertEquals(2.5, requireNotNull(sound.loopStartSeconds), 0.0)
    assertTrue(ORIGINAL_BYTES.contentEquals(requireNotNull(repository.originalFile(sound)).readBytes()))
  }

  @Test
  fun add_deletesTheLoopWhenTheOriginalFails() = runTest {
    var loop: File? = null
    val failing = UserSoundRepository.Original(0.0) { throw IOException("disk full") }
    val result = runCatching {
      repository.add("Rain", UserSoundDto.Kind.IMPORT, null, 4_800, original = failing) { file ->
        loop = file.apply { writeBytes(ByteArray(16)) }
        96_000
      }
    }

    assertTrue(result.exceptionOrNull() is IOException)
    assertFalse(requireNotNull(loop).exists())
    assertTrue(requireNotNull(loop).parentFile?.listFiles().isNullOrEmpty())
    assertTrue(repository.entries().first().isEmpty())
  }

  @Test
  fun replace_keepsTheOriginalAndMovesTheLoop() = runTest {
    val id = repository.add("Rain", UserSoundDto.Kind.RECORDING, null, 4_800, original = original(2.5)) { file ->
      file.writeBytes(ByteArray(16))
      96_000
    }
    val kept = requireNotNull(repository.originalFile(requireNotNull(repository.get(id))))
    var rewritten = false
    repository.replace(id, "Rain", 4_800, UserSoundRepository.Original(7.0) { rewritten = true }) { file ->
      file.writeBytes(ByteArray(16))
      96_000
    }

    val sound = requireNotNull(repository.get(id))
    assertFalse(rewritten)
    assertEquals(kept, repository.originalFile(sound))
    assertTrue(kept.isFile)
    assertEquals(7.0, requireNotNull(sound.loopStartSeconds), 0.0)
  }

  @Test
  fun replace_storesTheOriginalOfASoundWithout() = runTest {
    val id = save("Rain", UserSoundDto.Kind.IMPORT, null)
    repository.replace(id, "Rain", 4_800, original(0.0)) { file ->
      file.writeBytes(ByteArray(16))
      96_000
    }

    val sound = requireNotNull(repository.get(id))
    assertTrue(ORIGINAL_BYTES.contentEquals(requireNotNull(repository.originalFile(sound)).readBytes()))
    assertEquals(0.0, requireNotNull(sound.loopStartSeconds), 0.0)
  }

  @Test
  fun originalsSurviveTheOrphanCleanupAndGoWithTheSound() = runTest {
    val id = repository.add("Rain", UserSoundDto.Kind.RECORDING, null, 4_800, original = original(0.0)) { file ->
      file.writeBytes(ByteArray(16))
      96_000
    }
    val kept = requireNotNull(repository.originalFile(requireNotNull(repository.get(id))))
    save("Storm", UserSoundDto.Kind.IMPORT, null)
    assertTrue(kept.isFile)

    repository.delete(id)
    assertFalse(kept.exists())
  }

  private fun original(loopStartSeconds: Double) =
    UserSoundRepository.Original(loopStartSeconds) { it.writeBytes(ORIGINAL_BYTES) }

  private suspend fun soundFile(): File {
    val bed = requireNotNull((repository.entries().first().single().source as SoundCatalog.Source.Recorded).spec.bed)
    return File((bed.clip.source as ClipSource.File).path)
  }

  private suspend fun save(name: String, kind: UserSoundDto.Kind, sourceName: String?): String {
    return repository.add(name, kind, sourceName, 4_800) { file ->
      file.writeBytes(ByteArray(16))
      96_000
    }
  }

  private companion object {
    val ORIGINAL_BYTES = byteArrayOf(1, 2, 3, 4)
  }
}
