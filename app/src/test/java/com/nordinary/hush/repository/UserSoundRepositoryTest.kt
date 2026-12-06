package com.nordinary.hush.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.models.Preset
import com.nordinary.hush.models.SoundGroup
import com.nordinary.hush.models.Text
import com.nordinary.hush.models.toRoomDto
import com.nordinary.hush.useraudio.EncodedSound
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

@RunWith(RobolectricTestRunner::class)
class UserSoundRepositoryTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val gson = Gson()
  private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
  private val repository = UserSoundRepository(context, db, gson)

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun save_movesTheFileAndListsTheSound() = runTest {
    val id = save("Rain", UserSoundDto.Kind.IMPORT, "rain.mp3")
    val entry = repository.entries().first().single()
    assertEquals(id, entry.info.id)
    assertTrue(id.startsWith(UserSoundRepository.ID_PREFIX))
    assertEquals(SoundGroup.USER, entry.info.group)
    assertEquals(Text.Plain("Rain"), entry.info.name)
    assertEquals(listOf("rain.mp3"), (entry.info.description as Text.Res).args)

    val bed = requireNotNull((entry.source as SoundCatalog.Source.Recorded).spec.bed)
    assertEquals(96_000, bed.clip.frames)
    assertEquals(4_800, bed.crossfadeFrames)
    assertTrue(soundFile().isFile)
  }

  @Test
  fun rename() = runTest {
    val id = save("Rain", UserSoundDto.Kind.RECORDING, null)
    repository.rename(id, "Storm")
    assertEquals(Text.Plain("Storm"), repository.entries().first().single().info.name)
  }

  @Test
  fun delete_removesTheSoundFromPresets() = runTest {
    val id = save("Rain", UserSoundDto.Kind.RECORDING, null)
    val file = soundFile()
    val mixed = Preset("mixed", "Mixed", sortedMapOf(id to 1F, "noise.pink" to 0.5F))
    val alone = Preset("alone", "Alone", sortedMapOf(id to 1F))
    val other = Preset("other", "Other", sortedMapOf("noise.white" to 1F))
    listOf(mixed, alone, other).forEach { db.presets().save(it.toRoomDto(gson)) }
    assertEquals(setOf("mixed", "alone"), repository.presetsUsing(id).map { it.id }.toSet())

    assertEquals(listOf("alone"), repository.delete(id))
    assertTrue(repository.entries().first().isEmpty())
    assertFalse(file.exists())
    assertNull(db.presets().getById("alone"))
    assertEquals(gson.toJson(sortedMapOf("noise.pink" to 0.5F)), db.presets().getById("mixed")?.soundStatesJson)
    assertEquals(other.toRoomDto(gson), db.presets().getById("other"))
  }

  private suspend fun soundFile(): File {
    val bed = requireNotNull((repository.entries().first().single().source as SoundCatalog.Source.Recorded).spec.bed)
    return File((bed.clip.source as ClipSource.File).path)
  }

  private suspend fun save(name: String, kind: UserSoundDto.Kind, sourceName: String?): String {
    val file = repository.createFile().apply { writeBytes(ByteArray(16)) }
    return repository.save(name, kind, sourceName, EncodedSound(file, 96_000, 4_800, 2))
  }
}
