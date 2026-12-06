package com.nordinary.hush.engine.source.recorded

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.IOException
import java.nio.ByteOrder
import java.nio.ShortBuffer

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
   * @throws IOException if the decoder fails, stalls, produces output other than 16-bit PCM, or
   * changes its sample rate or channel count.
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
      var output: PcmFormat? = null
      CodecLoop.run(
        codec = codec,
        name = name,
        fillInput = { index ->
          val size = extractor.readSampleData(requireNotNull(codec.getInputBuffer(index)), 0)
          if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
          } else {
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
          }

          size < 0
        },
        onFormat = { output = PcmFormat.of(it, output, name) },
        onOutput = { index, info ->
          val pcmFormat = output ?: PcmFormat.of(codec.outputFormat, null, name).also { output = it }
          val pcm = requireNotNull(codec.getOutputBuffer(index)).order(ByteOrder.nativeOrder()).asShortBuffer()
          pcm.position(info.offset / 2)
          pcm.limit((info.offset + info.size) / 2)
          onPcm(pcm, pcmFormat.channels, pcmFormat.sampleRate, info.presentationTimeUs)
        },
      )
    } finally {
      codec.release()
    }
  }

  private data class PcmFormat(val channels: Int, val sampleRate: Int) {
    companion object {
      /**
       * Reads the decoder's output [format], which must be 16-bit PCM with the channel count and
       * sample rate of the [previous] output format, if any.
       */
      fun of(format: MediaFormat, previous: PcmFormat?, name: String): PcmFormat {
        val encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        val pcmFormat = PcmFormat(
          format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
          format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
        )

        if (pcmFormat.channels < 1 || encoding != AudioFormat.ENCODING_PCM_16BIT) {
          throw IOException("$name: unsupported decoder output $format")
        }

        if (previous != null && previous != pcmFormat) throw IOException("$name: decoder output changed to $format")
        return pcmFormat
      }
    }
  }
}
