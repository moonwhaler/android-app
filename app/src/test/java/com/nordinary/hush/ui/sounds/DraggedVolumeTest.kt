package com.nordinary.hush.ui.sounds

import org.junit.Assert.assertEquals
import org.junit.Test

class DraggedVolumeTest {

  @Test
  fun twoOrbWidthsCoverTheWholeRange() {
    assertEquals(1F, draggedVolume(start = 0F, dragPx = 200F, orbWidthPx = 100))
    assertEquals(0.75F, draggedVolume(start = 0.5F, dragPx = 50F, orbWidthPx = 100))
  }

  @Test
  fun draggingLeftLowersTheVolume() {
    assertEquals(0.25F, draggedVolume(start = 0.5F, dragPx = -50F, orbWidthPx = 100))
  }

  @Test
  fun volumeStaysInRange() {
    assertEquals(0F, draggedVolume(start = 0.2F, dragPx = -500F, orbWidthPx = 100))
    assertEquals(1F, draggedVolume(start = 0.2F, dragPx = 500F, orbWidthPx = 100))
  }

  @Test
  fun anUnmeasuredOrbKeepsItsVolume() {
    assertEquals(0.4F, draggedVolume(start = 0.4F, dragPx = 30F, orbWidthPx = 0))
  }
}
