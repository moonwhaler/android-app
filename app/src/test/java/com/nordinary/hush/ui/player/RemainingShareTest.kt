package com.nordinary.hush.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class RemainingShareTest {

  @Test
  fun share_isTheRemainingPartOfTheTimer() {
    assertEquals(0.25F, remainingShare(startMillis = 1000, stopAtMillis = 5000, remainingMillis = 1000))
  }

  @Test
  fun share_isFullWithoutAStart() {
    assertEquals(1F, remainingShare(startMillis = null, stopAtMillis = 5000, remainingMillis = 1000))
  }

  @Test
  fun share_staysBetweenNoneAndFull() {
    assertEquals(1F, remainingShare(startMillis = 4000, stopAtMillis = 5000, remainingMillis = 3000))
    assertEquals(1F, remainingShare(startMillis = 5000, stopAtMillis = 5000, remainingMillis = 0))
  }
}
