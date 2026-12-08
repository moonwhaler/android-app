package com.nordinary.hush.ui.home

import com.nordinary.hush.R
import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {

  @Test
  fun greetingFollowsTheHour() {
    assertEquals(R.string.greeting_evening, greetingRes(4))
    assertEquals(R.string.greeting_morning, greetingRes(5))
    assertEquals(R.string.greeting_morning, greetingRes(11))
    assertEquals(R.string.greeting_afternoon, greetingRes(12))
    assertEquals(R.string.greeting_afternoon, greetingRes(17))
    assertEquals(R.string.greeting_evening, greetingRes(18))
    assertEquals(R.string.greeting_evening, greetingRes(23))
    assertEquals(R.string.greeting_evening, greetingRes(0))
  }
}
