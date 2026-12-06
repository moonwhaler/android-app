package com.nordinary.hush.useraudio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * Records mono 16-bit audio at [SAMPLE_RATE] from the microphone to WAV files, with as little
 * processing as the device allows.
 */
class MicRecorder(private val context: Context) {

  /**
   * Records to [file] until the calling coroutine is cancelled or [maxFrames] are recorded.
   * [onLevel] receives the peak level, from 0 to 1, and the recorded frame count after every read.
   *
   * @throws IOException if the microphone is not available or the app lacks the permission.
   */
  suspend fun record(file: File, maxFrames: Int, onLevel: (Float, Int) -> Unit) = withContext(Dispatchers.IO) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      throw IOException("missing microphone permission")
    }

    val minBuffer = AudioRecord.getMinBufferSize(
      SAMPLE_RATE,
      AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    )
    if (minBuffer <= 0) throw IOException("microphone does not support $SAMPLE_RATE Hz")
    val record = AudioRecord(
      audioSource(),
      SAMPLE_RATE,
      AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
      minBuffer * 4,
    )
    try {
      if (record.state != AudioRecord.STATE_INITIALIZED) throw IOException("microphone is not available")
      record.startRecording()
      val buffer = ShortArray(SAMPLE_RATE / 10)
      var frames = 0
      WavWriter(file, SAMPLE_RATE, 1).use { writer ->
        while (coroutineContext.isActive && frames < maxFrames) {
          val count = record.read(buffer, 0, minOf(buffer.size, maxFrames - frames))
          if (count < 0) throw IOException("microphone read failed: $count")
          writer.write(buffer, count)
          frames += count
          var peak = 0
          for (i in 0 until count) peak = maxOf(peak, abs(buffer[i].toInt()))
          onLevel(peak / 32768F, frames)
        }
      }
    } finally {
      record.release()
    }
  }

  private fun audioSource(): Int {
    val unprocessed = context.getSystemService<AudioManager>()
      ?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)
      .toBoolean()

    return if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
  }

  companion object {
    const val SAMPLE_RATE = 48_000
  }
}
