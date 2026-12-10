package com.nordinary.hush.engine.mixer

import androidx.media3.common.AudioAttributes

/**
 * A stream of interleaved stereo float samples to the audio output.
 */
interface AudioSink {

  /**
   * Number of frames the output buffers.
   */
  val bufferFrames: Int

  /**
   * Number of times the output ran out of data.
   */
  val underrunCount: Int

  /**
   * Writes [frames] stereo frames from [buffer], blocking until all are queued.
   *
   * @return `false` if the output failed.
   */
  fun write(buffer: FloatArray, frames: Int): Boolean

  /**
   * Number of written frames that have not reached the listener yet.
   */
  fun pendingFrames(): Int

  /**
   * Discards queued audio that has not been played yet. The sink keeps accepting writes.
   */
  fun flush()

  fun release()

  interface Factory {
    val sampleRate: Int

    /**
     * Opens a playing sink.
     *
     * @throws Exception if the output cannot be opened.
     */
    fun open(attrs: AudioAttributes): AudioSink

    /**
     * Invoked on the render thread before it opens a sink.
     */
    fun onRenderThreadStart() = Unit
  }
}
