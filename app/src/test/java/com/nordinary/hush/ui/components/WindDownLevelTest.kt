package com.nordinary.hush.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class WindDownLevelTest {

  @Test
  fun aLongTimerWindsDownOverItsLastFiveMinutes() {
    val hour = 60 * 60_000L
    assertEquals(0F, windDownLevel(remainingMillis = 6 * 60_000L, totalMillis = hour))
    assertEquals(0F, windDownLevel(remainingMillis = 5 * 60_000L, totalMillis = hour))
    assertEquals(0.5F, windDownLevel(remainingMillis = 150_000L, totalMillis = hour))
    assertEquals(1F, windDownLevel(remainingMillis = 0L, totalMillis = hour))
  }

  @Test
  fun aShortTimerWindsDownOverItsLastQuarter() {
    val total = 8 * 60_000L
    assertEquals(0F, windDownLevel(remainingMillis = 3 * 60_000L, totalMillis = total))
    assertEquals(0.5F, windDownLevel(remainingMillis = 60_000L, totalMillis = total))
  }

  @Test
  fun aTimerOfUnknownLengthWindsDownOverFiveMinutes() {
    assertEquals(0.5F, windDownLevel(remainingMillis = 150_000L, totalMillis = null))
  }

  @Test
  fun theLevelStaysInRangePastTheStop() {
    assertEquals(1F, windDownLevel(remainingMillis = -5000L, totalMillis = 60 * 60_000L))
    assertEquals(0F, windDownLevel(remainingMillis = 1000L, totalMillis = 0L))
  }
}
