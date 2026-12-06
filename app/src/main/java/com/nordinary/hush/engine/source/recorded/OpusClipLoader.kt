package com.nordinary.hush.engine.source.recorded

import android.content.res.AssetManager
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

/**
 * Decodes Opus clips from [assets] or from files with the platform decoder.
 */
class OpusClipLoader(private val assets: AssetManager) : ClipLoader {

  override suspend fun load(clip: ClipRef): PcmClip = withContext(Dispatchers.IO) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
      when (val source = clip.source) {
        is ClipSource.Asset -> assets.openFd(source.path)
          .use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }

        is ClipSource.File -> extractor.setDataSource(source.path)
      }

      val track = (0 until extractor.trackCount).firstOrNull {
        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
      } ?: throw IOException("${clip.source}: no audio track")

      extractor.selectTrack(track)
      val format = extractor.getTrackFormat(track)
      if (format.getInteger(MediaFormat.KEY_SAMPLE_RATE) != CLIP_SAMPLE_RATE) {
        throw IOException("${clip.source}: unsupported format $format")
      }

      val decoder = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
      codec = decoder
      format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
      decoder.configure(format, null, null, 0)
      decoder.start()
      PcmClip(decode(extractor, decoder, clip))
    } finally {
      codec?.release()
      extractor.release()
    }
  }

  private suspend fun decode(extractor: MediaExtractor, codec: MediaCodec, clip: ClipRef): ShortArray {
    val out = ShortArray(clip.frames * 2)
    val info = MediaCodec.BufferInfo()
    var channels = 0
    var written = 0
    var inputDone = false
    var idlePolls = 0
    while (written < out.size) {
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
        channels = checkOutputFormat(codec.outputFormat, clip)
        continue
      }

      if (index < 0) {
        if (++idlePolls > MAX_IDLE_POLLS) throw IOException("${clip.source}: decoder stalled")
        continue
      }

      idlePolls = 0
      if (channels == 0) channels = checkOutputFormat(codec.outputFormat, clip)
      val pcm = requireNotNull(codec.getOutputBuffer(index)).order(ByteOrder.nativeOrder()).asShortBuffer()
      pcm.position(info.offset / 2)
      pcm.limit((info.offset + info.size) / 2)
      while (pcm.hasRemaining() && written < out.size) {
        val left = pcm.get()
        out[written++] = left
        out[written++] = if (channels == 2) pcm.get() else left
      }

      codec.releaseOutputBuffer(index, false)
      if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 && written < out.size) {
        throw IOException("${clip.source}: decoded ${written / 2} of ${clip.frames} frames")
      }
    }

    return out
  }

  /**
   * Returns the channel count of the decoder's output, which must be 16-bit mono or stereo.
   */
  private fun checkOutputFormat(format: MediaFormat, clip: ClipRef): Int {
    val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    val encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
    if (channels !in 1..2 || encoding != AudioFormat.ENCODING_PCM_16BIT) {
      throw IOException("${clip.source}: unsupported decoder output $format")
    }

    return channels
  }

  private companion object {
    const val TIMEOUT_US = 10_000L
    const val MAX_IDLE_POLLS = 500
  }
}
