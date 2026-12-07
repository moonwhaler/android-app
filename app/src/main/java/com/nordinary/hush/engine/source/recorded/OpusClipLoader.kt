package com.nordinary.hush.engine.source.recorded

import android.content.res.AssetManager
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteOrder

/**
 * Decodes Opus clips from [assets] or from files with the platform decoder.
 */
class OpusClipLoader(private val assets: AssetManager) : ClipLoader {

  override suspend fun load(clip: ClipRef): PcmClip {
    val out = ShortArray(clip.frames * 2)
    decode(clip, out, 0) {}
    return PcmClip(out)
  }

  override suspend fun decode(clip: ClipRef, out: ShortArray, startFrame: Int, onProgress: (frames: Int) -> Unit) =
    withContext(Dispatchers.IO) {
      val frames = minOf(out.size / 2, clip.frames)
      require(startFrame in 0 until frames) { "start frame $startFrame outside the clip" }
      decodeRange(clip, out, startFrame, frames, onProgress)
      if (startFrame > 0) decodeRange(clip, out, 0, startFrame) { onProgress(frames - startFrame + it) }
    }

  /**
   * Decodes the frames from [from] until [until] of [clip] into [out], seeking to [from] with a pre-roll that lets
   * the decoder settle, and passes the number of frames written so far to [onProgress].
   */
  private suspend fun decodeRange(
    clip: ClipRef,
    out: ShortArray,
    from: Int,
    until: Int,
    onProgress: (frames: Int) -> Unit,
  ) {
    val name = clip.source.toString()
    val extractor = MediaExtractor()
    try {
      when (val source = clip.source) {
        is ClipSource.Asset -> assets.openFd(source.path)
          .use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }

        is ClipSource.File -> extractor.setDataSource(source.path)
      }

      val format = PcmDecoder.selectAudioTrack(extractor, name)
      if (format.getInteger(MediaFormat.KEY_SAMPLE_RATE) != CLIP_SAMPLE_RATE) {
        throw IOException("$name: unsupported format $format")
      }

      if (from > 0) {
        val seekUs = (from - PRE_ROLL_FRAMES).coerceAtLeast(0) * 1_000_000L / CLIP_SAMPLE_RATE
        extractor.seekTo(seekUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
      }

      var position = -1L
      var written = from * 2
      PcmDecoder.decode(extractor, format, name) { pcm, channels, _, timeUs ->
        if (channels > 2) throw IOException("$name: $channels channels")
        if (position < 0) {
          val packetFrame = timeUs * CLIP_SAMPLE_RATE / 1_000_000
          position = if (packetFrame > 0) packetFrame + codecDelayFrames(format) else 0
          if (position > from) throw IOException("$name: seek to frame $from landed at $position")
        }

        while (pcm.remaining() >= channels && written < until * 2) {
          val left = pcm.get()
          val right = if (channels == 2) pcm.get() else left
          if (position++ >= from) {
            out[written++] = left
            out[written++] = right
          }
        }

        onProgress(written / 2 - from)
        written < until * 2
      }

      if (written < until * 2) throw IOException("$name: decoded ${written / 2} of $until frames")
    } finally {
      extractor.release()
    }
  }

  /**
   * The frames the decoder drops from its first output: the stream's pre-skip, or audio after a seek.
   */
  private fun codecDelayFrames(format: MediaFormat): Long {
    val delayNs = format.getByteBuffer(CODEC_DELAY_KEY)?.order(ByteOrder.nativeOrder())?.getLong(0) ?: 0
    return delayNs * CLIP_SAMPLE_RATE / 1_000_000_000
  }

  private companion object {
    const val PRE_ROLL_FRAMES = CLIP_SAMPLE_RATE / 5
    const val CODEC_DELAY_KEY = "csd-1"
  }
}
