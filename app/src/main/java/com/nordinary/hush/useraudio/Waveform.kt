package com.nordinary.hush.useraudio

import kotlin.math.ceil

/**
 * Groups [peaks] into buckets of [peaksPerBucket] peaks each, counted from the first peak, and keeps the maximum of
 * each bucket. Buckets on this fixed grid keep their values while a view of them scrolls.
 */
fun bucketPeaks(peaks: FloatArray, peaksPerBucket: Double): FloatArray {
  require(peaksPerBucket > 0) { "peaksPerBucket must be positive" }
  val out = FloatArray(ceil(peaks.size / peaksPerBucket).toInt())
  for (bucket in out.indices) {
    val from = (bucket * peaksPerBucket).toInt()
    val to = maxOf(from + 1, ((bucket + 1) * peaksPerBucket).toInt()).coerceAtMost(peaks.size)
    var peak = 0F
    for (i in from until to) peak = maxOf(peak, peaks[i])
    out[bucket] = peak
  }

  return out
}
