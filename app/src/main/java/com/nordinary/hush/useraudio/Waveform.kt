package com.nordinary.hush.useraudio

/**
 * Reduces [peaks] to [buckets] values, each the maximum of the peaks that fall into its bucket.
 */
fun downsamplePeaks(peaks: FloatArray, buckets: Int): FloatArray {
  require(buckets > 0) { "buckets must be positive" }
  val out = FloatArray(buckets)
  if (peaks.isEmpty()) return out
  for (bucket in 0 until buckets) {
    val from = (bucket.toLong() * peaks.size / buckets).toInt()
    val to = maxOf(from + 1, ((bucket + 1L) * peaks.size / buckets).toInt()).coerceAtMost(peaks.size)
    var peak = 0F
    for (i in from until to) peak = maxOf(peak, peaks[i])
    out[bucket] = peak
  }

  return out
}
