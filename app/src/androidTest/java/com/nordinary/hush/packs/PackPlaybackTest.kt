package com.nordinary.hush.packs

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.Gson
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.engine.SoundCatalog
import com.nordinary.hush.engine.source.recorded.OpusClipLoader
import com.nordinary.hush.engine.source.recorded.PcmClip
import com.nordinary.hush.repository.PresetSoundRemover
import com.nordinary.hush.useraudio.OpusFileWriter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class PackPlaybackTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val gson = Gson()
  private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
  private val repository = PackRepository(context, gson, PresetSoundRemover(context, db, gson))

  @After
  fun tearDown() {
    db.close()
    File(context.filesDir, "packs").deleteRecursively()
  }

  @Test
  fun installedPackClipsDecode() = runBlocking {
    val staging = repository.createStagingDir()
    val manifest = """
      {"format": 1, "id": "test", "version": 1, "name": "Test", "description": "Tones.", "author": "Hush", "sounds": [{
        "key": "tone", "name": "Tone", "description": "A tone.", "group": "NATURE",
        "credits": [{"title": "T", "author": "A", "license": "CC0 1.0",
          "licenseUrl": "https://creativecommons.org/publicdomain/zero/1.0/", "url": "https://example.com/tone"}],
        "bed": {"file": "tone-bed.opus", "frames": 96000, "crossfadeFrames": 4800},
        "layers": [{"minGap": 2, "maxGap": 5, "clips": [{"file": "tone-layer.opus", "frames": 4800}]}]
      }]}
    """
    File(staging, PackManifest.FILE_NAME).writeText(manifest)
    OpusFileWriter.write(sine(96_000), 2, File(staging, "tone-bed.opus"))
    OpusFileWriter.write(sine(4_800), 2, File(staging, "tone-layer.opus"))
    repository.commit(staging, PackManifest.parse(manifest, gson), PackSource.INDEX)

    val loader = OpusClipLoader(context.assets)
    val spec = (repository.entries().first().single().source as SoundCatalog.Source.Recorded).spec
    val clips = listOfNotNull(spec.bed?.clip) + spec.layers.flatMap { it.clips }
    assertEquals(listOf(96_000, 4_800), clips.map { loader.load(it).frames })
  }

  private fun sine(frames: Int): PcmClip {
    val samples = ShortArray(frames * 2) { i -> (sin(2 * PI * 440 * (i / 2) / 48_000) * 8_000).toInt().toShort() }
    return PcmClip(samples)
  }
}
