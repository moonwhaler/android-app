package com.nordinary.hush.engine

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.engine.source.recorded.ClipLoader
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.engine.source.recorded.PcmClip
import com.nordinary.hush.models.getString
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
        "texture.clock",
      ),
      SoundCatalog.entries.map { it.info.id },
    )
  }

  @Test
  fun resources_resolve() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    SoundCatalog.entries.forEach { entry ->
      assertTrue(context.getString(entry.info.name).isNotBlank())
      assertTrue(context.getString(entry.info.description).isNotBlank())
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
      .map { (it.source as ClipSource.Asset).path }
      .forEach { assertTrue(it, File("src/main/assets", it).isFile) }
  }

  @Test
  fun find() {
    assertEquals("texture.surf", SoundCatalog.find("texture.surf")?.info?.id)
    assertNull(SoundCatalog.find("seashore"))
  }
}
