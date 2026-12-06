package com.nordinary.hush.useraudio

import android.media.MediaExtractor
import com.nordinary.hush.engine.source.recorded.PcmDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * The length, format and peak levels of an audio file. [peaks] holds the peak level of every
 * window of 1 / [PEAKS_PER_SECOND] seconds, from 0 to 1.
 */
class AudioScan(val sampleRate: Int, val channels: Int, val frames: Long, val peaks: FloatArray) {

  val durationSeconds: Double get() = frames.toDouble() / sampleRate

  companion object {
    const val PEAKS_PER_SECOND = 20
  }
}

/**
 * Reads [AudioScan]s of audio files in one decoding pass, in any format the platform decodes.
 */
object AudioScanner {

  suspend fun scan(file: File): AudioScan = withContext(Dispatchers.IO) {
    val extractor = MediaExtractor()
    try {
      extractor.setDataSource(file.path)
      val format = PcmDecoder.selectAudioTrack(extractor, file.name)
      val peaks = ArrayList<Float>()
      var sampleRate = 0
      var channels = 0
      var frames = 0L
      var windowFrames = 0
      var windowPeak = 0
      PcmDecoder.decode(extractor, format, file.name) { pcm, chunkChannels, chunkRate, _ ->
        sampleRate = chunkRate
        channels = chunkChannels
        val window = maxOf(1, chunkRate / AudioScan.PEAKS_PER_SECOND)
        while (pcm.remaining() >= chunkChannels) {
          repeat(chunkChannels) { windowPeak = maxOf(windowPeak, abs(pcm.get().toInt())) }
          frames++
          if (++windowFrames == window) {
            peaks += windowPeak / PEAK_SCALE
            windowFrames = 0
            windowPeak = 0
          }
        }

        true
      }

      if (windowFrames > 0) peaks += windowPeak / PEAK_SCALE
      AudioScan(sampleRate, channels, frames, peaks.toFloatArray())
    } finally {
      extractor.release()
    }
  }

  private const val PEAK_SCALE = 32768F
}
