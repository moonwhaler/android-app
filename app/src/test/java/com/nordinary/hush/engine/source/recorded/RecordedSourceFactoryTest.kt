package com.nordinary.hush.engine.source.recorded

import com.nordinary.hush.engine.source.renderFrames
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordedSourceFactoryTest {

  private val loaded = mutableListOf<String>()
  private val loader = ClipLoader { clip ->
    loaded += (clip.source as ClipSource.Asset).path
    PcmClip(ShortArray(clip.frames * 2) { 8192 })
  }

  @Test
  fun create_loadsBedAndLayerClips() = runTest {
    val spec = RecordedSpec(
      bed = BedSpec(ClipRef(ClipSource.Asset("bed.opus"), 4800), crossfadeFrames = 480),
      layers = listOf(
        LayerSpec(listOf(ClipRef(ClipSource.Asset("a.opus"), 100), ClipRef(ClipSource.Asset("b.opus"), 100)), PARAMS),
      ),
    )

    val source = RecordedSourceFactory(spec, loader).create(44_100, 1L)
    assertEquals(listOf("bed.opus", "a.opus", "b.opus"), loaded)
    val out = renderFrames(source, 44_100)
    assertTrue(out.all { it > 0.2F })
  }

  @Test
  fun create_withoutBed_isSilentBetweenEvents() = runTest {
    val spec =
      RecordedSpec(bed = null, layers = listOf(LayerSpec(listOf(ClipRef(ClipSource.Asset("a.opus"), 10)), PARAMS)))
    val out = renderFrames(RecordedSourceFactory(spec, loader).create(48_000, 1L), 48_000)
    assertTrue(out.any { it == 0F } && out.any { it > 0F })
  }

  private companion object {
    val PARAMS = LayerParams(0.1F, 0.2F, 0F, 0F, 0F, 2)
  }
}
