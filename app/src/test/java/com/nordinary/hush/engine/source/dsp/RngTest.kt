package com.nordinary.hush.engine.source.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RngTest {

  @Test
  fun sameSeed_producesSameSequence() {
    val a = Rng(42)
    val b = Rng(42)
    repeat(1000) { assertEquals(a.nextLong(), b.nextLong()) }
  }

  @Test
  fun differentSeeds_produceDifferentSequences() {
    val a = Rng(1)
    val b = Rng(2)
    assertNotEquals(List(10) { a.nextLong() }, List(10) { b.nextLong() })
  }

  @Test
  fun zeroSeed_producesNonDegenerateSequence() {
    val rng = Rng(0)
    assertEquals(100, List(100) { rng.nextLong() }.toSet().size)
  }

  @Test
  fun bipolar_isUniformInRange() {
    val rng = Rng(7)
    val values = List(200_000) { rng.nextBipolar() }
    assertTrue(values.all { it >= -1F && it < 1F })
    assertEquals(0.0, values.average(), 0.01)
    assertEquals(1.0 / 3, values.sumOf { it.toDouble() * it } / values.size, 0.01)
  }

  @Test
  fun rangedFloat_staysInRange() {
    val rng = Rng(9)
    repeat(10_000) {
      val v = rng.nextFloat(3F, 5F)
      assertTrue(v >= 3F && v < 5F)
    }
  }
}
