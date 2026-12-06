package com.nordinary.hush.useraudio

import android.content.Context
import androidx.core.content.ContextCompat
import com.nordinary.hush.engine.mixer.AudioMixer
import com.nordinary.hush.engine.mixer.AudioTrackSink
import com.nordinary.hush.engine.mixer.FadeEnd
import com.nordinary.hush.engine.source.SoundSource
import com.nordinary.hush.engine.source.dsp.Resampler
import com.nordinary.hush.engine.source.recorded.CLIP_SAMPLE_RATE
import com.nordinary.hush.engine.source.recorded.ClipLoop
import com.nordinary.hush.engine.source.recorded.PcmClip
import com.nordinary.hush.engine.source.recorded.RecordedSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds

/**
 * Plays a loop on its own mixer, the way the library plays a user sound. Must be used on the main
 * thread.
 */
class LoopPreview(context: Context) {

  private val mixer = AudioMixer(AudioTrackSink.Factory(context), ContextCompat.getMainExecutor(context))
  private var voiceId: Int? = null
  private val renderedFrames = AtomicLong()
  private var loopFrames = 0

  /**
   * Plays [clip], a section at [CLIP_SAMPLE_RATE] whose last [crossfadeFrames] are crossfaded into
   * its head, until [stop]. [onFailure] runs if the audio output fails.
   */
  suspend fun play(clip: PcmClip, crossfadeFrames: Int, onFailure: () -> Unit) {
    stop()
    val loop = withContext(Dispatchers.Default) {
      val samples = clip.loopWithCrossfade(crossfadeFrames).samples
      PcmClip(Resampler.resample(samples, CLIP_SAMPLE_RATE, mixer.sampleRate, circular = true))
    }

    renderedFrames.set(0)
    loopFrames = loop.frames
    val id = mixer.addVoice(CountingSource(RecordedSource(ClipLoop(loop, 0), emptyList()), renderedFrames), 1F) {
      voiceId = null
      onFailure()
    }

    voiceId = id
    mixer.fade(id, 1F, FADE, FadeEnd.NONE)
  }

  /**
   * The share of the loop played so far, from 0 to 1, or null while no loop plays.
   */
  fun progress(): Float? {
    if (voiceId == null || loopFrames == 0) return null
    return (renderedFrames.get() % loopFrames).toFloat() / loopFrames
  }

  fun stop() {
    voiceId?.let { mixer.fade(it, 0F, FADE, FadeEnd.REMOVE) }
    voiceId = null
  }

  fun release() {
    mixer.release()
  }

  private class CountingSource(private val source: SoundSource, private val frames: AtomicLong) : SoundSource {
    override fun render(out: FloatArray, frames: Int) {
      source.render(out, frames)
      this.frames.addAndGet(frames.toLong())
    }

    override fun release() = source.release()
  }

  private companion object {
    val FADE = 200.milliseconds
  }
}
