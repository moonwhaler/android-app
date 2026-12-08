package com.nordinary.hush.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyBackdropTest {

  @Test
  fun starField_isTheSameEveryTime() {
    assertEquals(starField(), starField())
  }

  @Test
  fun starField_staysInsideTheSky() {
    assertTrue(starField().all { it.x in 0F..1F && it.y in 0F..1F && it.radius > 0F })
  }
}
