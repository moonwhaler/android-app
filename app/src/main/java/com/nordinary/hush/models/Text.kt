package com.nordinary.hush.models

import android.content.Context
import androidx.annotation.StringRes
import java.io.Serializable

/**
 * A user-presentable text: a string resource formatted with [Res.args], or a [Plain] string.
 */
sealed interface Text : Serializable {
  data class Res(@StringRes val id: Int, val args: List<String> = emptyList()) : Text

  data class Plain(val value: String) : Text
}

fun Context.getString(text: Text): String = when (text) {
  is Text.Res -> getString(text.id, *text.args.toTypedArray())
  is Text.Plain -> text.value
}
