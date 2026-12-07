package com.nordinary.hush.engine.source.recorded

import com.nordinary.hush.engine.source.renderFrames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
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
  fun create_atClipRate_startsTheBedWhileDecodingAndStopsDecodingOnRelease() = runBlocking {
    val rest = CompletableDeferred<Unit>()
    val cancelled = CompletableDeferred<Unit>()
    val streamingLoader = object : ClipLoader {
      override suspend fun load(clip: ClipRef): PcmClip = error("streams the bed")

      override suspend fun decode(clip: ClipRef, out: ShortArray, startFrame: Int, onProgress: (frames: Int) -> Unit) {
        repeat(CLIP_SAMPLE_RATE * 2) { out[(startFrame * 2 + it) % out.size] = 8192 }
        onProgress(CLIP_SAMPLE_RATE)
        try {
          rest.await()
        } catch (e: CancellationException) {
          cancelled.complete(Unit)
          throw e
        }
      }
    }

    val spec = RecordedSpec(BedSpec(ClipRef(ClipSource.Asset("bed.opus"), CLIP_SAMPLE_RATE * 3), 4800), emptyList())
    val source = RecordedSourceFactory(spec, streamingLoader).create(CLIP_SAMPLE_RATE, 1L)
    assertTrue(renderFrames(source, CLIP_SAMPLE_RATE).all { it > 0.2F })
    assertTrue(renderFrames(source, CLIP_SAMPLE_RATE).all { it == 0F })

    source.release()
    withTimeout(5000) { cancelled.await() }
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
