package com.nordinary.hush.useraudio

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class WaveformTest {

  @Test
  fun downsamplePeaks_keepsTheMaximumOfEachBucket() {
    val peaks = floatArrayOf(0.1F, 0.5F, 0.2F, 0.9F, 0.3F, 0.4F)
    assertArrayEquals(floatArrayOf(0.5F, 0.9F, 0.4F), downsamplePeaks(peaks, 3), 0F)
    assertArrayEquals(floatArrayOf(0.9F), downsamplePeaks(peaks, 1), 0F)
  }

  @Test
  fun downsamplePeaks_repeatsPeaksForMoreBucketsThanPeaks() {
    assertArrayEquals(floatArrayOf(0.1F, 0.1F, 0.5F, 0.5F), downsamplePeaks(floatArrayOf(0.1F, 0.5F), 4), 0F)
    assertArrayEquals(floatArrayOf(0F, 0F), downsamplePeaks(FloatArray(0), 2), 0F)
  }
}
