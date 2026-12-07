package com.nordinary.hush.engine.source.recorded

import android.content.res.AssetManager
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Decodes Opus clips from [assets] or from files with the platform decoder.
 */
class OpusClipLoader(private val assets: AssetManager) : ClipLoader {

  override suspend fun load(clip: ClipRef): PcmClip {
    val out = ShortArray(clip.frames * 2)
    decode(clip, out) {}
    return PcmClip(out)
  }

  override suspend fun decode(clip: ClipRef, out: ShortArray, onProgress: (frames: Int) -> Unit) =
    withContext(Dispatchers.IO) {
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

        val size = minOf(out.size, clip.frames * 2)
        var written = 0
        PcmDecoder.decode(extractor, format, name) { pcm, channels, _, _ ->
          if (channels > 2) throw IOException("$name: $channels channels")
          while (pcm.hasRemaining() && written < size) {
            val left = pcm.get()
            out[written++] = left
            out[written++] = if (channels == 2) pcm.get() else left
          }

          onProgress(written / 2)
          written < size
        }

        if (written < size) throw IOException("$name: decoded ${written / 2} of ${clip.frames} frames")
      } finally {
        extractor.release()
      }
    }
}
