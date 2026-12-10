package com.nordinary.hush.models

import android.content.Context
import androidx.annotation.StringRes
import java.io.Serializable

/**
 * A user-presentable text: a string resource formatted with [Res.args], a [Plain] string, or a [Translated] string.
 */
sealed interface Text : Serializable {
  data class Res(@StringRes val id: Int, val args: List<String> = emptyList()) : Text

  data class Plain(val value: String) : Text

  /**
   * [value], or its translation from [translations], keyed by ISO 639 language code.
   */
  data class Translated(val value: String, val translations: Map<String, String>) : Text {
    fun valueFor(language: String): String = translations[language] ?: value
  }
}

fun Context.getString(text: Text): String = when (text) {
  is Text.Res -> getString(text.id, *text.args.toTypedArray())
  is Text.Plain -> text.value
  is Text.Translated -> text.valueFor(resources.configuration.locales[0].language)
}
