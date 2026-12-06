package com.nordinary.hush.engine.source.recorded

import com.nordinary.hush.engine.source.SoundSource
import com.nordinary.hush.engine.source.SoundSourceFactory
import com.nordinary.hush.engine.source.dsp.Resampler
import com.nordinary.hush.engine.source.dsp.Rng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Builds [RecordedSource]s for [spec], with clips from [loader] converted to the mixer's rate on a
 * background thread.
 */
class RecordedSourceFactory(private val spec: RecordedSpec, private val loader: ClipLoader) : SoundSourceFactory {

  override suspend fun create(sampleRate: Int, seed: Long): SoundSource = withContext(Dispatchers.Default) {
    val rng = Rng(seed)
    val bed = spec.bed?.let { bed ->
      val loop = loader.load(bed.clip).loopWithCrossfade(bed.crossfadeFrames)
      coroutineContext.ensureActive()
      val clip = PcmClip(Resampler.resample(loop.samples, ASSET_SAMPLE_RATE, sampleRate, circular = true))
      ClipLoop(clip, (rng.nextFloat() * clip.frames).toInt().coerceAtMost(clip.frames - 1))
    }

    val layers = spec.layers.map { layer ->
      val clips = layer.clips.map {
        val samples = loader.load(it).samples
        coroutineContext.ensureActive()
        PcmClip(Resampler.resample(samples, ASSET_SAMPLE_RATE, sampleRate, circular = false))
      }

      ClipLayer(clips, layer.params, sampleRate, rng.nextLong())
    }

    RecordedSource(bed, layers)
  }
}
