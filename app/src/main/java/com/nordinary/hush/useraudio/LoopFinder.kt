package com.nordinary.hush.useraudio

import com.nordinary.hush.useraudio.AudioScan.Companion.PEAKS_PER_SECOND
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Finds good loop points in the peak levels of an [AudioScan], one level per 1 / [PEAKS_PER_SECOND] seconds.
 */
object LoopFinder {

  /**
   * The middle of the quietest window within [reach] seconds of [seconds], or [seconds] itself when no window there
   * is clearly quieter than the one at [seconds], as in steady noise.
   */
  fun quietPointNear(peaks: FloatArray, seconds: Double, reach: Double = SNAP_REACH): Double {
    if (peaks.isEmpty()) return seconds
    val center = window(seconds, peaks.size)
    val span = (reach * PEAKS_PER_SECOND).roundToInt()
    var best = center
    for (i in (center - span).coerceAtLeast(0)..(center + span).coerceAtMost(peaks.lastIndex)) {
      val quieter = peaks[i] < peaks[best]
      val asQuietButNearer = peaks[i] == peaks[best] && abs(i - center) < abs(best - center)
      if (quieter || asQuietButNearer) best = i
    }

    if (peaks[best] > peaks[center] * CLEARLY_QUIETER) return seconds
    return (best + 0.5) / PEAKS_PER_SECOND
  }

  /**
   * The span in seconds from the first to the end of the last window that is louder than near silence, measured
   * against the file's loud parts, skipping [skip] seconds at both ends. The whole file when nothing stands out.
   */
  fun soundBounds(peaks: FloatArray, skip: Double = 0.0): ClosedFloatingPointRange<Double> {
    val duration = peaks.size.toDouble() / PEAKS_PER_SECOND
    val from = (skip * PEAKS_PER_SECOND).roundToInt()
    val to = peaks.size - 1 - from
    if (from > to) return 0.0..duration
    val loud = peaks.sorted()[((peaks.size - 1) * LOUD_PERCENTILE).toInt()]
    val threshold = loud * SILENCE_SHARE
    val first = (from..to).firstOrNull { peaks[it] > threshold } ?: return 0.0..duration
    val last = (to downTo from).first { peaks[it] > threshold }
    return first.toDouble() / PEAKS_PER_SECOND..(last + 1.0) / PEAKS_PER_SECOND
  }

  /**
   * The range a new sound starts with: the longest loop within the audible part of [scan], whose crossfade tail ends
   * in it too. Recordings also skip the sound of the record button at their ends.
   */
  fun initialRange(scan: AudioScan, recording: Boolean): LoopRange {
    val bounds = soundBounds(scan.peaks, if (recording) RECORDING_EDGE else 0.0)
    val fade = LoopRange.DEFAULT_CROSSFADE
    val start = bounds.start
    val end = minOf(start + LoopRange.MAX_LOOP, bounds.endInclusive - fade)
    return LoopRange(start, end, fade).constrainedTo(scan.durationSeconds)
  }

  /**
   * The end within [search] seconds of [range]'s end whose crossfade tail sounds most like the loop's head, so the
   * crossfade blends two similar stretches: their levels match and the tail is quiet rather than loud.
   */
  fun smoothLoopEnd(
    peaks: FloatArray,
    range: LoopRange,
    durationSeconds: Double,
    search: Double = SMOOTH_SEARCH,
  ): Double {
    val head = levels(peaks, range.start, range.crossfade)
    if (head.isEmpty()) return range.end
    val first = maxOf(range.end - search, range.start + LoopRange.MIN_LOOP)
    val last = minOf(range.end + search, range.start + LoopRange.MAX_LOOP, durationSeconds - range.crossfade)
    var best = range.end
    var bestScore = score(head, levels(peaks, range.end, range.crossfade))
    var step = ceil(first / LoopRange.STEP).toInt()
    while (step * LoopRange.STEP <= last + 1e-6) {
      val end = step * LoopRange.STEP
      val candidate = score(head, levels(peaks, end, range.crossfade))
      if (candidate < bestScore - IMPROVEMENT) {
        best = end
        bestScore = candidate
      }

      step++
    }

    return best
  }

  private fun score(head: FloatArray, tail: FloatArray): Double {
    if (tail.size != head.size) return Double.MAX_VALUE
    var difference = 0.0
    var level = 0.0
    for (i in head.indices) {
      difference += abs(head[i] - tail[i])
      level += tail[i]
    }

    return (difference + level * LEVEL_WEIGHT) / head.size
  }

  private fun levels(peaks: FloatArray, start: Double, seconds: Double): FloatArray {
    val from = floor(start * PEAKS_PER_SECOND).toInt()
    val count = (seconds * PEAKS_PER_SECOND).roundToInt().coerceAtLeast(1)
    if (from < 0 || from + count > peaks.size) return FloatArray(0)
    return peaks.copyOfRange(from, from + count)
  }

  private fun window(seconds: Double, windows: Int): Int =
    floor(seconds * PEAKS_PER_SECOND).toInt().coerceIn(0, windows - 1)

  private const val SNAP_REACH = 0.4
  private const val CLEARLY_QUIETER = 0.7F
  private const val LOUD_PERCENTILE = 0.95
  private const val SILENCE_SHARE = 0.04F
  private const val RECORDING_EDGE = 0.3
  private const val SMOOTH_SEARCH = 3.0
  private const val LEVEL_WEIGHT = 0.25
  private const val IMPROVEMENT = 1e-4
}
