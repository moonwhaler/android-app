package com.nordinary.hush.engine.source.recorded

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class OpusClipLoaderTest {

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
  fun clipLongerThanFile_fails() {
    assertThrows(IOException::class.java) {
      runBlocking { loader.load(ClipRef(ClipSource.Asset("sounds/mono-100hz.opus"), 48_000)) }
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
}
