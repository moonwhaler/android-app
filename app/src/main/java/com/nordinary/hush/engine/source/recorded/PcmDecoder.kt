package com.nordinary.hush.engine.source.recorded

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.coroutines.coroutineContext

/**
 * Decodes the first audio track of a source to 16-bit PCM with the platform decoder.
 */
internal object PcmDecoder {

  /**
   * The first audio track's format, after selecting the track on [extractor].
   *
   * @throws IOException if the source has no audio track.
   */
  fun selectAudioTrack(extractor: MediaExtractor, name: String): MediaFormat {
    val track = (0 until extractor.trackCount).firstOrNull {
      extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
    } ?: throw IOException("$name: no audio track")

    extractor.selectTrack(track)
    return extractor.getTrackFormat(track)
  }

  /**
   * Decodes the selected track of [extractor] from its current position. [onPcm] receives every
   * chunk of interleaved samples with its channel count, sample rate and presentation time, and
   * returns `false` to stop decoding.
   *
   * @throws IOException if the decoder fails, stalls or produces output other than 16-bit PCM.
   */
  suspend fun decode(
    extractor: MediaExtractor,
    format: MediaFormat,
    name: String,
    onPcm: (pcm: ShortBuffer, channels: Int, sampleRate: Int, timeUs: Long) -> Boolean,
  ) {
    val codec = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
    try {
      format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
      codec.configure(format, null, null, 0)
      codec.start()
      drain(extractor, codec, name, onPcm)
    } finally {
      codec.release()
    }
  }

  private suspend fun drain(
    extractor: MediaExtractor,
    codec: MediaCodec,
    name: String,
    onPcm: (ShortBuffer, Int, Int, Long) -> Boolean,
  ) {
    val info = MediaCodec.BufferInfo()
    var output: MediaFormat? = null
    var inputDone = false
    var idlePolls = 0
    while (true) {
      coroutineContext.ensureActive()
      while (!inputDone) {
        val index = codec.dequeueInputBuffer(0)
        if (index < 0) break
        val size = extractor.readSampleData(requireNotNull(codec.getInputBuffer(index)), 0)
        if (size < 0) {
          codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
          inputDone = true
        } else {
          codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
          extractor.advance()
        }
      }

      val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
      if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
        output = checkOutputFormat(codec.outputFormat, name)
        continue
      }

      if (index < 0) {
        if (++idlePolls > MAX_IDLE_POLLS) throw IOException("$name: decoder stalled")
        continue
      }

      idlePolls = 0
      val format = output ?: checkOutputFormat(codec.outputFormat, name).also { output = it }
      val pcm = requireNotNull(codec.getOutputBuffer(index)).order(ByteOrder.nativeOrder()).asShortBuffer()
      pcm.position(info.offset / 2)
      pcm.limit((info.offset + info.size) / 2)
      val more = onPcm(
        pcm,
        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
        format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
        info.presentationTimeUs,
      )

      codec.releaseOutputBuffer(index, false)
      if (!more || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
    }
  }

  private fun checkOutputFormat(format: MediaFormat, name: String): MediaFormat {
    val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    val encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
    if (channels < 1 || encoding != AudioFormat.ENCODING_PCM_16BIT) {
      throw IOException("$name: unsupported decoder output $format")
    }

    return format
  }

  private const val TIMEOUT_US = 10_000L
  private const val MAX_IDLE_POLLS = 500
}
