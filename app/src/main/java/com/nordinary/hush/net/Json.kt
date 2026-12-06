package com.nordinary.hush.net

import com.google.gson.Gson
import com.google.gson.JsonParseException
import java.io.IOException

/**
 * Reads a response body as [T].
 *
 * @throws IOException if [json] is empty or does not match [T].
 */
inline fun <reified T> Gson.parseResponse(json: String): T {
  return try {
    fromJson(json, T::class.java) ?: throw IOException("empty response")
  } catch (e: JsonParseException) {
    throw IOException("invalid response", e)
  }
}
