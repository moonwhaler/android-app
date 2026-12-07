package com.nordinary.hush.engine.source.recorded

/**
 * Plays a looping bed while its clip is still being decoded into [samples], from the first frame on. [samples]
 * holds the whole clip, which runs [fadeFrames] past the loop length. The decoder publishes its progress with
 * [onDecoded] and calls [onComplete] once the clip is whole. The first pass plays the clip as recorded; later
 * passes start with the head crossfaded with the tail, as [PcmClip.loopWithCrossfade] does. Where playback
 * reaches frames that are not decoded yet, it renders silence and waits.
 */
internal class StreamedLoop(private val samples: ShortArray, private val fadeFrames: Int) : BedLoop {

  private val loopSamples = samples.size - fadeFrames * 2

  init {
    require(fadeFrames * 2 <= loopSamples) { "crossfade of $fadeFrames frames does not fit the clip" }
  }

  @Volatile
  private var decodedSamples = 0

  @Volatile
  private var head: ShortArray? = null

  private var position = 0
  private var wrapped = false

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
        !inHead && position < decoded -> samples[position]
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
