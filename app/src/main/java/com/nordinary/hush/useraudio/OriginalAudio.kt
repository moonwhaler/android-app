package com.nordinary.hush.useraudio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Keeps the audio a user sound was cut from, so that its loop can be edited again.
 */
object OriginalAudio {

  /**
   * Writes [source] to [target]: WAV with 16-bit samples at the clip rate as Opus, other files as they are.
   */
  suspend fun write(source: File, target: File) {
    val wav = withContext(Dispatchers.IO) { WavFormat.read(source) }
    if (wav != null && wav.isClipPcm) {
      OpusFileWriter.write(wav, target)
    } else {
      withContext(Dispatchers.IO) { source.copyTo(target, overwrite = true) }
    }
  }
}
