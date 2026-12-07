package com.nordinary.hush.engine.source.recorded

/**
 * Where an Opus clip is stored.
 */
sealed interface ClipSource {
  /** A file in the app's assets, stored uncompressed in the APK. */
  data class Asset(val path: String) : ClipSource

  /** A file on the device. */
  data class File(val path: String) : ClipSource
}

/**
 * An Opus clip at [CLIP_SAMPLE_RATE], [frames] long.
 */
data class ClipRef(val source: ClipSource, val frames: Int)

/**
 * A looping bed: [clip] runs [crossfadeFrames] past its loop length.
 */
data class BedSpec(val clip: ClipRef, val crossfadeFrames: Int)

/**
 * Timing, level and placement of the one-shots in a layer.
 */
data class LayerParams(
  val minGapSeconds: Float,
  val maxGapSeconds: Float,
  val minGainDb: Float,
  val maxGainDb: Float,
  val maxPan: Float,
  val maxOverlap: Int,
) {
  init {
    require(maxGapSeconds > 0F && minGapSeconds in 0F..maxGapSeconds) { "invalid gap range" }
    require(minGainDb <= maxGainDb && maxPan in 0F..1F && maxOverlap >= 1) { "invalid layer parameters" }
  }
}

data class LayerSpec(val clips: List<ClipRef>, val params: LayerParams) {
  init {
    require(clips.isNotEmpty()) { "a layer needs clips" }
  }
}

data class RecordedSpec(val bed: BedSpec?, val layers: List<LayerSpec>)

/**
 * Decodes a [ClipRef] to PCM at [CLIP_SAMPLE_RATE].
 */
fun interface ClipLoader {
  suspend fun load(clip: ClipRef): PcmClip

  /**
   * Decodes [clip] into [out], which holds `clip.frames * 2` samples: the frames from [startFrame] to the end, then
   * those before it. After each decoded chunk, [onProgress] receives the number of frames written so far in that
   * order, counted from [startFrame].
   */
  suspend fun decode(clip: ClipRef, out: ShortArray, startFrame: Int, onProgress: (frames: Int) -> Unit) {
    load(clip).samples.copyInto(out)
    onProgress(clip.frames)
  }
}

const val CLIP_SAMPLE_RATE = 48_000
