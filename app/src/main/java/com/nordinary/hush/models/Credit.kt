package com.nordinary.hush.models

import java.io.Serializable
import kotlinx.serialization.Serializable as KSerializable

/**
 * Source of a recorded sound: a work by [author] published at [url], under [license] whose text is
 * at [licenseUrl].
 */
@KSerializable
data class Credit(
  val title: String,
  val author: String,
  val license: String,
  val licenseUrl: String,
  val url: String,
) : Serializable
