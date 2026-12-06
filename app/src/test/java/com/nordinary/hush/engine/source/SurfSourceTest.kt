package com.nordinary.hush.engine.source

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class SurfSourceTest {

  @Test
  fun level_risesAndFallsWithWaves() {
    val sampleRate = 48_000
    val left = channel(renderFrames(SurfSource(sampleRate, 1L), sampleRate * 120), 0)
    val window = sampleRate / 2
    val levels = (0 until left.size / window).map { w ->
      sqrt((0 until window).sumOf { left[w * window + it].toDouble().let { x -> x * x } } / window)
    }

    val sorted = levels.sorted()
    val quiet = sorted[sorted.size / 10]
    val loud = sorted[sorted.size * 9 / 10]
    assertTrue("wave contrast", loud / quiet > 2)

    // count swells: crossings of the median level from below, with hysteresis
    val median = sorted[sorted.size / 2]
    var swells = 0
    var below = true
    for (level in levels) {
      if (below && level > median * 1.2) {
        swells++
        below = false
      } else if (level < median * 0.8) {
        below = true
      }
    }

    assertTrue("swells in two minutes: $swells", swells in 8..22)
  }
}
