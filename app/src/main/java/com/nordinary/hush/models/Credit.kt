package com.nordinary.hush.models

import java.io.Serializable

/**
 * Source of a recorded sound: a work by [author] published at [url], under [license] whose text is
 * at [licenseUrl].
 */
data class Credit(
  val title: String,
  val author: String,
  val license: String,
  val licenseUrl: String,
  val url: String,
) : Serializable
