package com.nordinary.hush.useraudio

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class WaveformTest {

  @Test
  fun bucketPeaks_keepsTheMaximumOfEachBucket() {
    val peaks = floatArrayOf(0.1F, 0.5F, 0.2F, 0.9F, 0.3F, 0.4F)
    assertArrayEquals(floatArrayOf(0.5F, 0.9F, 0.4F), bucketPeaks(peaks, 2.0), 0F)
    assertArrayEquals(floatArrayOf(0.9F, 0.4F), bucketPeaks(peaks, 4.0), 0F)
  }

  @Test
  fun bucketPeaks_repeatsPeaksForBucketsSmallerThanAPeak() {
    assertArrayEquals(floatArrayOf(0.1F, 0.1F, 0.5F, 0.5F), bucketPeaks(floatArrayOf(0.1F, 0.5F), 0.5), 0F)
    assertArrayEquals(FloatArray(0), bucketPeaks(FloatArray(0), 2.0), 0F)
  }
}
