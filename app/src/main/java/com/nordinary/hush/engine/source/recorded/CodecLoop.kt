package com.nordinary.hush.engine.source.recorded

import android.media.MediaCodec
import android.media.MediaFormat
import kotlinx.coroutines.ensureActive
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * Drives a started [MediaCodec] until its output ends.
 */
internal object CodecLoop {

  /**
   * Runs [codec] until its output reaches the end of the stream or [onOutput] returns `false`.
   * [fillInput] fills and queues the input buffer at an index and returns `true` once it has queued
   * the end of the stream. [onFormat] receives every output format change. [onOutput] receives each
   * output buffer before the loop releases it.
   *
   * @throws IOException if the codec produces no output for too long.
   */
  suspend fun run(
    codec: MediaCodec,
    name: String,
    fillInput: (index: Int) -> Boolean,
    onFormat: (MediaFormat) -> Unit,
    onOutput: (index: Int, info: MediaCodec.BufferInfo) -> Boolean,
  ) {
    val info = MediaCodec.BufferInfo()
    var inputDone = false
    var idlePolls = 0
    while (true) {
      coroutineContext.ensureActive()
      while (!inputDone) {
        val index = codec.dequeueInputBuffer(0)
        if (index < 0) break
        inputDone = fillInput(index)
      }

      val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
      if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
        onFormat(codec.outputFormat)
        continue
      }

      if (index < 0) {
        if (++idlePolls > MAX_IDLE_POLLS) throw IOException("$name: codec stalled")
        continue
      }

      idlePolls = 0
      val more = onOutput(index, info)
      codec.releaseOutputBuffer(index, false)
      if (!more || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
    }
  }

  private const val TIMEOUT_US = 10_000L
  private const val MAX_IDLE_POLLS = 500
}
