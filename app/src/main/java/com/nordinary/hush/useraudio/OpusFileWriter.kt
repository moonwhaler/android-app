package com.nordinary.hush.useraudio

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import com.nordinary.hush.engine.source.recorded.CLIP_SAMPLE_RATE
import com.nordinary.hush.engine.source.recorded.CodecLoop
import com.nordinary.hush.engine.source.recorded.PcmClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteOrder
import java.nio.ShortBuffer

/**
 * Encodes PCM at [CLIP_SAMPLE_RATE] to Opus in an Ogg file with the platform encoder. Files end with a short
 * silence, so that they decode to at least the frames written.
 */
object OpusFileWriter {

  /**
   * Writes [clip] to [target] with [channels] channels: both channels of [clip], or its left channel
   * if [channels] is 1.
   */
  suspend fun write(clip: PcmClip, channels: Int, target: File) {
    require(channels in 1..2) { "channels must be 1 or 2" }
    encode(channels, clip.frames, target) { out, frame, count ->
      for (i in frame until frame + count) {
        out.put(clip.samples[i * 2])
        if (channels == 2) out.put(clip.samples[i * 2 + 1])
      }
    }
  }

  /**
   * Writes the PCM of [wav], which holds one or two channels of 16-bit samples at [CLIP_SAMPLE_RATE], to [target]
   * without holding it in memory.
   */
  suspend fun write(wav: WavFormat, target: File) {
    require(wav.isClipPcm) { "unsupported WAV format $wav" }
    FileInputStream(wav.file).use { stream ->
      stream.channel.position(wav.dataOffset)
      val input = stream.buffered()
      encode(wav.channels, wav.frames, target) { out, _, count ->
        repeat(count * wav.channels) {
          val low = input.read()
          val high = input.read()
          if (high < 0) throw IOException("${wav.file.name}: data ends early")
          out.put((high shl 8 or low).toShort())
        }
      }
    }
  }

  /**
   * Encodes [frames] of [channels] interleaved samples, which [fill] puts into the encoder's input from a frame
   * index on, followed by the closing silence.
   */
  private suspend fun encode(
    channels: Int,
    frames: Int,
    target: File,
    fill: (out: ShortBuffer, frame: Int, count: Int) -> Unit,
  ): Unit = withContext(Dispatchers.IO) {
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, CLIP_SAMPLE_RATE, channels).apply {
      setInteger(MediaFormat.KEY_BIT_RATE, if (channels == 2) STEREO_BIT_RATE else MONO_BIT_RATE)
    }

    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
    try {
      codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      codec.start()
      val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
      var track = -1
      try {
        val totalFrames = frames + PADDING_FRAMES
        var frame = 0
        CodecLoop.run(
          codec = codec,
          name = "Opus encoder",
          fillInput = { index ->
            val shorts = requireNotNull(codec.getInputBuffer(index)).order(ByteOrder.nativeOrder()).asShortBuffer()
            val count = minOf(shorts.remaining() / channels, totalFrames - frame)
            val audible = (frames - frame).coerceIn(0, count)
            if (audible > 0) fill(shorts, frame, audible)
            repeat((count - audible) * channels) { shorts.put(0) }

            val timeUs = frame * 1_000_000L / CLIP_SAMPLE_RATE
            frame += count
            val done = frame >= totalFrames
            val flags = if (done) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
            codec.queueInputBuffer(index, 0, count * channels * 2, timeUs, flags)
            done
          },
          onFormat = {
            track = muxer.addTrack(it)
            muxer.start()
          },
          onOutput = { index, info ->
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
              check(track >= 0) { "encoder output before its format" }
              muxer.writeSampleData(track, requireNotNull(codec.getOutputBuffer(index)), info)
            }

            true
          },
        )
        check(track >= 0) { "encoder gave no output format" }
        muxer.stop()
      } catch (e: Throwable) {
        if (track >= 0) runCatching { muxer.stop() }.onFailure(e::addSuppressed)
        throw e
      } finally {
        muxer.release()
      }
    } finally {
      codec.release()
    }
  }

  private const val STEREO_BIT_RATE = 96_000
  private const val MONO_BIT_RATE = 64_000
  private const val PADDING_FRAMES = CLIP_SAMPLE_RATE / 10
}
