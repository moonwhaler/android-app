package com.nordinary.hush.ext

import android.os.Build
import android.os.Bundle
import kotlin.reflect.KClass
import kotlin.reflect.safeCast

/**
 * Reads the serializable stored under [key]: through the typed platform method from Android 13 on, through a checked
 * cast below.
 */
fun <T : java.io.Serializable> Bundle.getSerializableCompat(
  key: String,
  kClass: KClass<T>,
): T? {
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    getSerializable(key, kClass.java)
  } else {
    @Suppress("DEPRECATION")
    getSerializable(key)?.let { kClass.safeCast(it) }
  }
}
