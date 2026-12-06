package com.nordinary.hush.engine

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.models.Preset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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
    SoundCatalog.entries.forEach { entry ->
      entry.sourceFactory.create(48_000, 1L).render(buffer, 1024)
      assertTrue(entry.info.id, buffer.all { it.isFinite() } && buffer.any { it != 0F })
    }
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
