package com.nordinary.hush.useraudio

import com.nordinary.hush.useraudio.AudioScan.Companion.PEAKS_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopFinderTest {

  @Test
  fun quietPointNear_movesToTheQuietestWindowWithinReach() {
    val peaks = level(0.5F, seconds = 4.0).apply {
      this[window(1.9)] = 0.05F
      this[window(3.0)] = 0.01F
    }

    assertEquals(1.925, LoopFinder.quietPointNear(peaks, 2.0), 1e-9)
  }

  @Test
  fun quietPointNear_staysInSteadyNoise() {
    val peaks = level(0.5F, seconds = 4.0).apply { this[window(1.9)] = 0.45F }
    assertEquals(2.0, LoopFinder.quietPointNear(peaks, 2.0), 1e-9)
  }

  @Test
  fun soundBounds_leaveOutSilenceAtBothEnds() {
    val peaks = level(0.001F, 2.0) + level(0.6F, 10.0) + level(0.001F, 2.0)
    val bounds = LoopFinder.soundBounds(peaks)
    assertEquals(2.0, bounds.start, 1e-9)
    assertEquals(12.0, bounds.endInclusive, 1e-9)
  }

  @Test
  fun soundBounds_skipTheEdgesTheyAreAskedTo() {
    val peaks = level(0.9F, 0.2) + level(0.4F, 10.0) + level(0.9F, 0.2)
    val bounds = LoopFinder.soundBounds(peaks, skip = 0.3)
    assertEquals(0.3, bounds.start, 1e-9)
    assertEquals(10.1, bounds.endInclusive, 1e-9)
  }

  @Test
  fun initialRange_isTheLongestLoopFromTheStartOfTheSound() {
    assertRange(LoopRange(0.0, 10.0, 2.0), LoopFinder.initialRange(scan(level(0.5F, 12.0)), recording = false))
    assertRange(LoopRange(0.0, 180.0, 2.0), LoopFinder.initialRange(scan(level(0.5F, 600.0)), recording = false))
  }

  @Test
  fun initialRange_startsAndEndsInsideTheSound() {
    val peaks = level(0.001F, 2.0) + level(0.6F, 10.0) + level(0.001F, 2.0)
    val range = LoopFinder.initialRange(scan(peaks), recording = true)
    assertRange(LoopRange(2.0, 10.0, 2.0), range)
  }

  @Test
  fun smoothLoopEnd_picksTheEndWhoseTailMatchesTheHead() {
    val peaks = level(0.2F, 30.0)
    val bump = window(21.0)
    for (i in bump until bump + PEAKS_PER_SECOND * 2) peaks[i] = 0.9F
    val range = LoopRange(0.0, 20.0, 2.0)

    val end = LoopFinder.smoothLoopEnd(peaks, range, 30.0)
    assertTrue("end $end", end <= 19.0 || end >= 23.0)
    assertTrue(end in 17.0..23.0)
  }

  @Test
  fun smoothLoopEnd_keepsAnEndThatAlreadyMatches() {
    assertEquals(20.0, LoopFinder.smoothLoopEnd(level(0.3F, 30.0), LoopRange(0.0, 20.0, 2.0), 30.0), 1e-9)
  }

  private fun level(value: Float, seconds: Double) = FloatArray((seconds * PEAKS_PER_SECOND).toInt()) { value }

  private fun window(seconds: Double) = (seconds * PEAKS_PER_SECOND).toInt()

  private fun scan(peaks: FloatArray) =
    AudioScan(SAMPLE_RATE, 1, peaks.size.toLong() * SAMPLE_RATE / PEAKS_PER_SECOND, peaks)

  private fun assertRange(expected: LoopRange, actual: LoopRange) {
    assertEquals(expected.start, actual.start, 1e-9)
    assertEquals(expected.end, actual.end, 1e-9)
    assertEquals(expected.crossfade, actual.crossfade, 1e-9)
  }

  private companion object {
    const val SAMPLE_RATE = 48_000
  }
}
