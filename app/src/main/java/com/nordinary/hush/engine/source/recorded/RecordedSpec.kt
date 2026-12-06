package com.nordinary.hush.engine.source.recorded

/**
 * An Opus file in the app's assets at [ASSET_SAMPLE_RATE], [frames] long.
 */
data class AssetClip(val path: String, val frames: Int)

/**
 * A looping bed: [clip] runs [crossfadeFrames] past its loop length.
 */
data class BedSpec(val clip: AssetClip, val crossfadeFrames: Int)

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

data class LayerSpec(val clips: List<AssetClip>, val params: LayerParams) {
  init {
    require(clips.isNotEmpty()) { "a layer needs clips" }
  }
}

data class RecordedSpec(val bed: BedSpec?, val layers: List<LayerSpec>)

/**
 * Decodes an [AssetClip] to PCM at [ASSET_SAMPLE_RATE].
 */
fun interface ClipLoader {
  suspend fun load(clip: AssetClip): PcmClip
}

const val ASSET_SAMPLE_RATE = 48_000
