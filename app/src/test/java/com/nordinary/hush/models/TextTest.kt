package com.nordinary.hush.models

import org.junit.Assert.assertEquals
import org.junit.Test

class TextTest {

  @Test
  fun translated_usesTheTranslationOfTheLanguageOrTheValue() {
    val text = Text.Translated("Fireplace", mapOf("de" to "Kamin"))
    assertEquals("Kamin", text.valueFor("de"))
    assertEquals("Fireplace", text.valueFor("en"))
    assertEquals("Fireplace", text.valueFor("fr"))
  }
}
