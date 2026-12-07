package com.nordinary.hush.engine.source.recorded

import android.util.Log
import com.nordinary.hush.engine.source.SoundSource
import com.nordinary.hush.engine.source.SoundSourceFactory
import com.nordinary.hush.engine.source.dsp.Resampler
import com.nordinary.hush.engine.source.dsp.Rng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Builds [RecordedSource]s for [spec], with clips from [loader] converted to the mixer's rate on a
 * background thread. At [CLIP_SAMPLE_RATE] the bed starts from its first frame once [STREAM_START_FRAMES] are
 * decoded and the rest decodes while it plays; at other rates the whole bed is decoded and resampled first and
 * starts at a random frame.
 */
class RecordedSourceFactory(private val spec: RecordedSpec, private val loader: ClipLoader) : SoundSourceFactory {

  override suspend fun create(sampleRate: Int, seed: Long): SoundSource = withContext(Dispatchers.Default) {
    val rng = Rng(seed)
    val decoding = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    try {
      val bedSpec = spec.bed
      val streamed = if (bedSpec != null && sampleRate == CLIP_SAMPLE_RATE) stream(bedSpec, decoding) else null
      val bed = streamed?.first ?: bedSpec?.let { bed ->
        val loop = loader.load(bed.clip).loopWithCrossfade(bed.crossfadeFrames)
        coroutineContext.ensureActive()
        val clip = PcmClip(Resampler.resample(loop.samples, CLIP_SAMPLE_RATE, sampleRate, circular = true))
        ClipLoop(clip, (rng.nextFloat() * clip.frames).toInt().coerceAtMost(clip.frames - 1))
      }

      val layers = spec.layers.map { layer ->
        val clips = layer.clips.map {
          val samples = loader.load(it).samples
          coroutineContext.ensureActive()
          PcmClip(Resampler.resample(samples, CLIP_SAMPLE_RATE, sampleRate, circular = false))
        }

        ClipLayer(clips, layer.params, sampleRate, rng.nextLong())
      }

      streamed?.second?.await()
      RecordedSource(bed, layers) { decoding.cancel() }
    } catch (e: Throwable) {
      decoding.cancel()
      throw e
    }
  }

  /**
   * Starts decoding [bed] in [scope] and returns its loop with a signal that completes once the loop can start, or
   * fails if decoding fails before that.
   */
  private fun stream(bed: BedSpec, scope: CoroutineScope): Pair<StreamedLoop, CompletableDeferred<Unit>> {
    val samples = ShortArray(bed.clip.frames * 2)
    val loop = StreamedLoop(samples, bed.crossfadeFrames)
    val ready = CompletableDeferred<Unit>()
    scope.launch {
      try {
        loader.decode(bed.clip, samples) { frames ->
          loop.onDecoded(frames)
          if (frames >= STREAM_START_FRAMES) ready.complete(Unit)
        }

        loop.onComplete()
        ready.complete(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "stream: decoding ${bed.clip.source} failed", e)
        ready.completeExceptionally(e)
      }
    }

    return loop to ready
  }

  private companion object {
    const val LOG_TAG = "RecordedSourceFactory"
    const val STREAM_START_FRAMES = CLIP_SAMPLE_RATE
  }
}
