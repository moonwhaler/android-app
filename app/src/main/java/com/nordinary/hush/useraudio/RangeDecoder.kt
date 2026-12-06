package com.nordinary.hush.useraudio

import android.media.MediaExtractor
import android.media.MediaFormat
import com.nordinary.hush.engine.source.dsp.Resampler
import com.nordinary.hush.engine.source.recorded.CLIP_SAMPLE_RATE
import com.nordinary.hush.engine.source.recorded.PcmClip
import com.nordinary.hush.engine.source.recorded.PcmDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Decodes a section of an audio file to stereo PCM at [CLIP_SAMPLE_RATE]. Mono sources are copied
 * to both channels; sources with more channels keep their first two.
 */
object RangeDecoder {

  suspend fun decode(file: File, startSeconds: Double, seconds: Double): PcmClip {
    val decoded = withContext(Dispatchers.IO) { decodeSection(file, startSeconds, seconds) }
    return withContext(Dispatchers.Default) {
      PcmClip(Resampler.resample(decoded.samples, decoded.sampleRate, CLIP_SAMPLE_RATE, circular = false))
    }
  }

  private suspend fun decodeSection(file: File, startSeconds: Double, seconds: Double): Section {
    val extractor = MediaExtractor()
    return try {
      extractor.setDataSource(file.path)
      val format = PcmDecoder.selectAudioTrack(extractor, file.name)
      val seekUs = ((startSeconds - PRE_ROLL_SECONDS).coerceAtLeast(0.0) * 1e6).roundToLong()
      extractor.seekTo(seekUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
      readSection(extractor, format, file.name, startSeconds, seconds)
    } finally {
      extractor.release()
    }
  }

  private suspend fun readSection(
    extractor: MediaExtractor,
    format: MediaFormat,
    name: String,
    startSeconds: Double,
    seconds: Double,
  ): Section {
    var out: ShortArray? = null
    var sampleRate = 0
    var position = -1L
    var startFrame = 0L
    var written = 0
    PcmDecoder.decode(extractor, format, name) { pcm, channels, chunkRate, timeUs ->
      if (out == null) {
        sampleRate = chunkRate
        out = ShortArray((seconds * chunkRate).roundToInt() * 2)
        startFrame = (startSeconds * chunkRate).roundToLong()
      }

      val samples = requireNotNull(out)
      if (position < 0) position = timeUs * chunkRate / 1_000_000
      while (pcm.remaining() >= channels && written < samples.size) {
        val left = pcm.get()
        val right = if (channels > 1) pcm.get() else left
        repeat(channels - 2) { pcm.get() }
        if (position++ >= startFrame) {
          samples[written++] = left
          samples[written++] = right
        }
      }

      written < samples.size
    }

    val samples = out ?: throw IOException("$name: no audio")
    if (samples.size - written > sampleRate * 2 * MAX_SHORTFALL_SECONDS) {
      throw IOException("$name: decoded ${written / 2} of ${samples.size / 2} frames")
    }

    return Section(samples, sampleRate)
  }

  private class Section(val samples: ShortArray, val sampleRate: Int)

  private const val PRE_ROLL_SECONDS = 0.2
  private const val MAX_SHORTFALL_SECONDS = 0.05
}
