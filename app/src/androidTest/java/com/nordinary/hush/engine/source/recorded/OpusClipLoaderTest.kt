package com.nordinary.hush.engine.source.recorded

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nordinary.hush.useraudio.OpusFileWriter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class OpusClipLoaderTest {

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val loader = OpusClipLoader(InstrumentationRegistry.getInstrumentation().context.assets)

  @Test
  fun stereoClip_decodesAlignedToTheSource() = runBlocking {
    val clip = loader.load(ClipRef(ClipSource.Asset("sounds/stereo-100hz.opus"), 48_000))
    assertEquals(48_000, clip.frames)
    assertEquals(0, bestLag(clip, channel = 0, sign = 1))
    assertEquals(0, bestLag(clip, channel = 1, sign = -1))
  }

  @Test
  fun monoClip_isDuplicatedToBothChannels() = runBlocking {
    val clip = loader.load(ClipRef(ClipSource.Asset("sounds/mono-100hz.opus"), 24_000))
    assertEquals(24_000, clip.frames)
    for (frame in 0 until clip.frames) assertEquals(clip.samples[frame * 2], clip.samples[frame * 2 + 1])
    assertEquals(0, bestLag(clip, channel = 0, sign = 1))
  }

  @Test
  fun decodeFromAStartFrame_matchesTheWholeDecode() = runBlocking {
    val frames = CLIP_SAMPLE_RATE * 3
    val source = PcmClip(
      ShortArray(frames * 2) {
        val t = it / 2 / CLIP_SAMPLE_RATE.toDouble()
        (sin(2 * PI * (200 + 400 * t) * t) * if (it % 2 == 0) 8000 else -6000).toInt().toShort()
      },
    )
    val file = File(context.cacheDir, "seek.ogg")
    OpusFileWriter.write(source, 2, file)
    val starts = listOf(1, 4_321, 48_000, 100_003, frames - 960)
    assertSeekMatchesWholeDecode(ClipRef(ClipSource.File(file.path), frames), starts)
    assertTrue(file.delete())
  }

  @Test
  fun decodeFromAStartFrame_matchesTheWholeDecodeOfABundledClip() = runBlocking {
    assertSeekMatchesWholeDecode(ClipRef(ClipSource.Asset("sounds/stereo-100hz.opus"), 48_000), listOf(20_000, 47_000))
  }

  @Test
  fun clipLongerThanFile_fails() {
    assertThrows(IOException::class.java) {
      runBlocking { loader.load(ClipRef(ClipSource.Asset("sounds/mono-100hz.opus"), 48_000)) }
    }
  }

  /**
   * Checks that decoding [ref] from each of [starts] reports its progress in order and yields the samples of a decode
   * from the first frame.
   */
  private suspend fun assertSeekMatchesWholeDecode(ref: ClipRef, starts: List<Int>) {
    val whole = loader.load(ref).samples
    starts.forEach { start ->
      val out = ShortArray(ref.frames * 2)
      val progress = mutableListOf<Int>()
      loader.decode(ref, out, start) { progress += it }
      assertEquals("start $start", ref.frames, progress.last())
      assertTrue("start $start", progress.zipWithNext().all { (a, b) -> a <= b })
      val worst = out.indices.maxOf { abs(out[it] - whole[it]) }
      assertTrue("start $start differs by $worst", worst <= MAX_SEEK_ERROR)
    }
  }

  /**
   * Returns the shift in frames, within ±400, at which the decoded channel best matches the 100 Hz
   * source sine, which starts at phase zero.
   */
  private fun bestLag(clip: PcmClip, channel: Int, sign: Int): Int = (-400..400).maxBy { lag ->
    var sum = 0.0
    for (frame in 2000 until clip.frames - 2000) {
      sum += clip.samples[frame * 2 + channel] * sign * sin(2 * PI * 100 * (frame - lag) / 48_000)
    }

    sum
  }.let { if (abs(it) <= 8) 0 else it }

  private companion object {
    const val MAX_SEEK_ERROR = 64
  }
}
