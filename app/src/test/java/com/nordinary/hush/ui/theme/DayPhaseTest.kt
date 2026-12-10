package com.nordinary.hush.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayPhaseTest {

  @Test
  fun eachPhaseHoldsBetweenItsBlends() {
    assertEquals(SkyMoment(DayPhase.NIGHT, DayPhase.NIGHT, 0F), skyMoment(3 * 60))
    assertEquals(SkyMoment(DayPhase.MORNING, DayPhase.MORNING, 0F), skyMoment(8 * 60))
    assertEquals(SkyMoment(DayPhase.MIDDAY, DayPhase.MIDDAY, 0F), skyMoment(14 * 60))
    assertEquals(SkyMoment(DayPhase.DUSK, DayPhase.DUSK, 0F), skyMoment(19 * 60))
    assertEquals(SkyMoment(DayPhase.NIGHT, DayPhase.NIGHT, 0F), skyMoment(23 * 60))
  }

  @Test
  fun aPhaseBlendsIntoTheNextAroundItsStart() {
    for (phase in DayPhase.entries) {
      val atStart = skyMoment(phase.startMinute)
      assertEquals(phase, atStart.to)
      assertEquals(0.5F, atStart.blend, 0.001F)
      assertTrue(skyMoment(phase.startMinute - 29).blend < 0.01F)
      assertTrue(skyMoment(phase.startMinute + 29).blend > 0.99F)
      assertEquals(SkyMoment(phase, phase, 0F), skyMoment(phase.startMinute + 30))
    }
  }

  @Test
  fun nightBlendsIntoMorningAcrossMidnightHours() {
    assertEquals(DayPhase.NIGHT, skyMoment(4 * 60 + 40).from)
    assertEquals(DayPhase.MORNING, skyMoment(4 * 60 + 40).to)
    assertEquals(SkyMoment(DayPhase.NIGHT, DayPhase.NIGHT, 0F), skyMoment(0))
  }

  @Test
  fun theSunStandsInMorningAndMidday() {
    assertTrue(skyMoment(8 * 60).daylight)
    assertTrue(skyMoment(14 * 60).daylight)
    assertFalse(skyMoment(19 * 60).daylight)
    assertFalse(skyMoment(23 * 60).daylight)
    assertFalse(skyMoment(DayPhase.MORNING.startMinute - 10).daylight)
    assertTrue(skyMoment(DayPhase.MORNING.startMinute + 10).daylight)
  }
}
