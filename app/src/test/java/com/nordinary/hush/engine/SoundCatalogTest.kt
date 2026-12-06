package com.nordinary.hush.engine

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.engine.source.recorded.ClipLoader
import com.nordinary.hush.engine.source.recorded.PcmClip
import com.nordinary.hush.models.Preset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SoundCatalogTest {

  @Test
  fun soundIds_neverChange() {
    assertEquals(
      listOf(
        "noise.white",
        "noise.pink",
        "noise.brown",
        "noise.grey",
        "noise.blue",
        "noise.violet",
        "texture.wind",
        "texture.rumble",
        "texture.surf",
        "texture.rain",
      ),
      SoundCatalog.entries.map { it.info.id },
    )
  }

  @Test
  fun resources_resolve() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    SoundCatalog.entries.forEach { entry ->
      assertTrue(context.getString(entry.info.nameRes).isNotBlank())
      assertTrue(context.getString(entry.info.descriptionRes).isNotBlank())
      assertTrue(context.getString(entry.info.group.titleRes).isNotBlank())
      assertNotNull(ContextCompat.getDrawable(context, entry.info.iconRes))
    }
  }

  @Test
  fun sources_renderFiniteAudio() = runBlocking {
    val buffer = FloatArray(2048)
    val loader = ClipLoader { clip -> PcmClip(ShortArray(clip.frames * 2) { (it % 199 - 99).toShort() }) }
    SoundCatalog.entries.forEach { entry ->
      entry.sourceFactory(loader).create(48_000, 1L).render(buffer, 1024)
      assertTrue(entry.info.id, buffer.all { it.isFinite() } && buffer.any { it != 0F })
    }
  }

  @Test
  fun recordedSounds_haveCreditsAndBundledClips() {
    SoundCatalog.entries.filter { it.info.credits.isNotEmpty() }.forEach { entry ->
      entry.info.credits.forEach { assertTrue(entry.info.id, it.license in setOf("CC0-1.0", "CC-BY-3.0", "CC-BY-4.0")) }
    }

    SoundCatalog.entries
      .mapNotNull { (it.source as? SoundCatalog.Source.Recorded)?.spec }
      .flatMap { spec -> listOfNotNull(spec.bed?.clip) + spec.layers.flatMap { it.clips } }
      .forEach { assertTrue(it.path, File("src/main/assets", it.path).isFile) }
  }

  @Test
  fun find() {
    assertEquals("texture.surf", SoundCatalog.find("texture.surf")?.info?.id)
    assertNull(SoundCatalog.find("seashore"))
  }

  @Test
  fun playable() {
    val preset = Preset("id", "name", sortedMapOf("crickets" to 1F, "noise.pink" to 0.4F))
    assertEquals(preset.copy(soundStates = sortedMapOf("noise.pink" to 0.4F)), SoundCatalog.playable(preset))
    assertNull(SoundCatalog.playable(Preset("id", "name", sortedMapOf("crickets" to 1F))))
  }
}
