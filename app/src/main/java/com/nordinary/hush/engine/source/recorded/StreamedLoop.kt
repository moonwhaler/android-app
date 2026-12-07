package com.nordinary.hush.engine.source.recorded

/**
 * Plays a looping bed from [startFrame] on while its clip is still being decoded into [samples]. [samples] holds the
 * whole clip, which runs [fadeFrames] past the loop length. The decoder fills it from [startFrame] to the end and then
 * from the first frame, publishes the frames written so far with [onDecoded] and calls [onComplete] once the clip is
 * whole. Until the first wrap, playback follows the clip as recorded; each pass after it starts with the head
 * crossfaded with the tail, as [PcmClip.loopWithCrossfade] does. Where playback reaches frames that are not decoded
 * yet, it renders silence and waits.
 */
internal class StreamedLoop(private val samples: ShortArray, private val fadeFrames: Int, startFrame: Int) : BedLoop {

  private val loopSamples = samples.size - fadeFrames * 2
  private val start = startFrame * 2

  init {
    require(fadeFrames * 2 <= loopSamples) { "crossfade of $fadeFrames frames does not fit the clip" }
    require(start in 0 until loopSamples) { "start frame $startFrame outside the loop" }
  }

  @Volatile
  private var decodedSamples = 0

  @Volatile
  private var head: ShortArray? = null

  private var position = start
  private var wrapped = false

  /**
   * Publishes that the [frames] from the start frame on, wrapping to the first frame, are decoded.
   */
  fun onDecoded(frames: Int) {
    decodedSamples = frames * 2
  }

  fun onComplete() {
    head = PcmClip(samples).crossfadedHead(fadeFrames)
    decodedSamples = samples.size
  }

  override fun addTo(out: FloatArray, frames: Int) {
    val decoded = decodedSamples
    val head = head
    var i = 0
    while (i < frames * 2) {
      val inHead = wrapped && position < fadeFrames * 2
      val sample = when {
        inHead && head != null -> head[position]
        !inHead && Math.floorMod(position - start, samples.size) < decoded -> samples[position]
        else -> return
      }

      out[i++] += sample * SHORT_TO_FLOAT
      if (++position == loopSamples) {
        position = 0
        wrapped = true
      }
    }
  }
}
