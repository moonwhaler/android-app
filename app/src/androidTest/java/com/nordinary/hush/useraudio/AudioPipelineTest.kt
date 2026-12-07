package com.nordinary.hush.useraudio

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nordinary.hush.engine.source.recorded.ClipRef
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.engine.source.recorded.OpusClipLoader
import com.nordinary.hush.engine.source.recorded.PcmClip
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(AndroidJUnit4::class)
class AudioPipelineTest {

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val cacheDir = instrumentation.targetContext.cacheDir

  @Test
  fun scan_readsLengthChannelsAndPeaks() = runBlocking {
    listOf(
      Triple("stereo-48k.wav", 48_000, 2),
      Triple("mono-48k.flac", 48_000, 1),
      Triple("stereo-44k.mp3", 44_100, 2),
      Triple("stereo-44k.m4a", 44_100, 2),
    ).forEach { (name, rate, channels) ->
      val scan = AudioScanner.scan(asset(name))
      assertEquals(name, rate, scan.sampleRate)
      assertEquals(name, channels, scan.channels)
      assertEquals(name, 2.0, scan.durationSeconds, 0.1)
      assertEquals(name, 40.0, scan.peaks.size.toDouble(), 2.0)
      assertEquals(name, 0.5, scan.peaks[20].toDouble(), 0.05)
    }
  }

  @Test
  fun rangeDecoder_cutsAlignedSections() = runBlocking {
    listOf("stereo-48k.wav", "mono-48k.flac").forEach { name ->
      val clip = RangeDecoder.decode(asset(name), 0.5, 1.0)
      assertEquals(name, 48_000, clip.frames)
      assertEquals(name, 0, bestLag(clip, channel = 0, sign = 1, offsetFrames = 24_000))
      val rightSign = if (name.startsWith("mono")) 1 else -1
      assertEquals(name, 0, bestLag(clip, channel = 1, sign = rightSign, offsetFrames = 24_000))
    }
  }

  @Test
  fun rangeDecoder_resamplesAndDownmixes() = runBlocking {
    listOf("stereo-44k.mp3", "stereo-44k.m4a").forEach { name ->
      val clip = RangeDecoder.decode(asset(name), 0.5, 1.0)
      assertEquals(name, 48_000, clip.frames)
      assertEquals(name, 0.5 / sqrt(2.0), rms(clip, channel = 0), 0.03)
    }

    val six = RangeDecoder.decode(asset("six-44k.wav"), 0.1, 0.3)
    assertEquals(14_400, six.frames)
    assertEquals(0.5 / sqrt(2.0), rms(six, channel = 1), 0.03)
  }

  @Test
  fun opusFileWriter_roundTripsThroughTheClipLoader() = runBlocking {
    val source = RangeDecoder.decode(asset("stereo-48k.wav"), 0.0, 1.5)
    val loader = OpusClipLoader(instrumentation.targetContext.assets)
    listOf(2, 1).forEach { channels ->
      val file = File(cacheDir, "round-trip-$channels.ogg")
      OpusFileWriter.write(source, channels, file)
      val clip = loader.load(ClipRef(ClipSource.File(file.path), source.frames))
      assertEquals(source.frames, clip.frames)
      assertEquals("channels $channels", 0, bestLag(clip, channel = 0, sign = 1, offsetFrames = 0))
      val rightSign = if (channels == 2) -1 else 1
      assertEquals("channels $channels", 0, bestLag(clip, channel = 1, sign = rightSign, offsetFrames = 0))
      assertTrue(file.delete())
    }
  }

  @Test
  fun originalAudio_encodesClipRateWavAndCopiesOtherFiles() = runBlocking {
    val wav = asset("stereo-48k.wav")
    val encoded = File(cacheDir, "original.ogg")
    OriginalAudio.write(wav, encoded)
    assertEquals("OggS", String(encoded.readBytes().copyOf(4)))
    val clip = OpusClipLoader(instrumentation.targetContext.assets)
      .load(ClipRef(ClipSource.File(encoded.path), requireNotNull(WavFormat.read(wav)).frames))
    assertEquals(0, bestLag(clip, channel = 0, sign = 1, offsetFrames = 0))
    assertEquals(0, bestLag(clip, channel = 1, sign = -1, offsetFrames = 0))
    assertTrue(encoded.delete())

    val mp3 = asset("stereo-44k.mp3")
    val copied = File(cacheDir, "original.mp3")
    OriginalAudio.write(mp3, copied)
    assertTrue(mp3.readBytes().contentEquals(copied.readBytes()))
    assertTrue(copied.delete())
  }

  private fun asset(name: String): File {
    val file = File(cacheDir, name)
    instrumentation.context.assets.open("audio/$name").use { input -> file.outputStream().use { input.copyTo(it) } }
    return file
  }

  /**
   * Returns the shift in frames, within ±200, at which a channel best matches the 100 Hz source sine
   * that starts at phase zero, [offsetFrames] before the clip.
   */
  private fun bestLag(clip: PcmClip, channel: Int, sign: Int, offsetFrames: Int): Int = (-200..200).maxBy { lag ->
    var sum = 0.0
    for (frame in 2_000 until clip.frames - 2_000) {
      sum += clip.samples[frame * 2 + channel] * sign * sin(2 * PI * 100 * (frame + offsetFrames - lag) / 48_000)
    }

    sum
  }.let { if (abs(it) <= 8) 0 else it }

  private fun rms(clip: PcmClip, channel: Int): Double {
    var sum = 0.0
    for (frame in 0 until clip.frames) {
      val value = clip.samples[frame * 2 + channel] / 32768.0
      sum += value * value
    }

    return sqrt(sum / clip.frames)
  }
}
