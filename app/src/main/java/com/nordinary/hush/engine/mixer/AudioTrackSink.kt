package com.nordinary.hush.engine.mixer

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.util.UnstableApi

/**
 * An [AudioSink] that streams float PCM to a power-saving [AudioTrack].
 */
class AudioTrackSink private constructor(private val track: AudioTrack) : AudioSink {

  private val timestamp = AudioTimestamp()

  @Volatile
  private var writtenFrames = 0L

  override val bufferFrames: Int get() = track.bufferSizeInFrames

  override val underrunCount: Int get() = track.underrunCount

  override fun write(buffer: FloatArray, frames: Int): Boolean {
    val total = frames * 2
    var offset = 0
    while (offset < total) {
      val written = track.write(buffer, offset, total - offset, AudioTrack.WRITE_BLOCKING)
      if (written <= 0) return false
      offset += written
      writtenFrames += written / 2
    }

    return true
  }

  override fun pendingFrames(): Int {
    val heard = if (track.getTimestamp(timestamp)) {
      timestamp.framePosition + (System.nanoTime() - timestamp.nanoTime) * track.sampleRate / NANOS_PER_SECOND
    } else {
      track.playbackHeadPosition.toLong()
    }

    return (writtenFrames - heard).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
  }

  override fun flush() {
    track.pause()
    track.flush()
    track.play()
    writtenFrames = track.playbackHeadPosition.toLong()
  }

  override fun release() {
    track.release()
  }

  class Factory(context: Context) : AudioSink.Factory {

    private val audioManager = requireNotNull(context.getSystemService(AudioManager::class.java))

    override val sampleRate: Int by lazy {
      audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: DEFAULT_SAMPLE_RATE
    }

    @OptIn(UnstableApi::class)
    override fun open(attrs: AudioAttributes): AudioSink {
      val format = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
        .setSampleRate(sampleRate)
        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
        .build()

      val minBufferBytes = AudioTrack.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_OUT_STEREO,
        AudioFormat.ENCODING_PCM_FLOAT,
      )
      val track = AudioTrack.Builder()
        .setAudioAttributes(attrs.audioAttributesV21.audioAttributes)
        .setAudioFormat(format)
        .setBufferSizeInBytes(maxOf(minBufferBytes * 4, sampleRate * BYTES_PER_FRAME / 5))
        .setTransferMode(AudioTrack.MODE_STREAM)
        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
        .build()

      if (track.state != AudioTrack.STATE_INITIALIZED) {
        track.release()
        throw IllegalStateException("failed to initialise the audio track")
      }

      track.play()
      return AudioTrackSink(track)
    }

    override fun onRenderThreadStart() {
      Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
    }
  }

  private companion object {
    const val DEFAULT_SAMPLE_RATE = 48_000
    const val BYTES_PER_FRAME = 8
    const val NANOS_PER_SECOND = 1_000_000_000L
  }
}
