package com.nordinary.hush.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Makes HTTPS GET requests. Plain HTTP is accepted only for loopback hosts and only when
 * [allowLoopbackHttp] is set.
 */
class HttpClient(private val userAgent: String, private val allowLoopbackHttp: Boolean) {

  /**
   * @return the response body of [url] as UTF-8 text.
   * @throws HttpStatusException if the server responds with a status other than 2xx.
   * @throws ResponseTooLargeException if the body exceeds [maxBytes].
   * @throws IOException if the request fails.
   */
  suspend fun getText(url: String, headers: Map<String, String> = emptyMap(), maxBytes: Long = MAX_TEXT_BYTES): String {
    return request(url, headers) { connection ->
      val bytes = connection.inputStream.use { it.readLimited(maxBytes) }
      bytes.toString(Charsets.UTF_8)
    }
  }

  /**
   * Writes the response body of [url] to [target], reporting the bytes written and the total, or -1
   * if the server does not send it, to [onProgress]. [target] is deleted when the download fails.
   *
   * @throws HttpStatusException if the server responds with a status other than 2xx.
   * @throws ResponseTooLargeException if the body exceeds [maxBytes].
   * @throws IOException if the request fails.
   */
  suspend fun download(
    url: String,
    target: File,
    maxBytes: Long,
    headers: Map<String, String> = emptyMap(),
    onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
  ) {
    try {
      request(url, headers) { connection ->
        val total = connection.contentLengthLong
        if (total > maxBytes) throw ResponseTooLargeException(maxBytes)
        connection.inputStream.use { input ->
          target.outputStream().use { output ->
            val buffer = ByteArray(BUFFER_SIZE)
            var written = 0L
            while (true) {
              coroutineContext.ensureActive()
              val count = input.read(buffer)
              if (count < 0) break
              written += count
              if (written > maxBytes) throw ResponseTooLargeException(maxBytes)
              output.write(buffer, 0, count)
              onProgress(written, total)
            }
          }
        }
      }
    } catch (e: Throwable) {
      target.delete()
      throw e
    }
  }

  /**
   * @return whether this client fetches [url].
   */
  fun accepts(url: String): Boolean {
    val parsed = runCatching { URL(url) }.getOrNull() ?: return false
    return parsed.protocol == "https" || (allowLoopbackHttp && parsed.protocol == "http" && parsed.host in LOOPBACK)
  }

  private suspend fun <T> request(
    url: String,
    headers: Map<String, String>,
    read: suspend (HttpURLConnection) -> T,
  ): T = withContext(Dispatchers.IO) {
    require(accepts(url)) { "refusing to fetch $url" }
    val parsed = URL(url)
    val connection = parsed.openConnection() as HttpURLConnection
    try {
      connection.connectTimeout = TIMEOUT_MS
      connection.readTimeout = TIMEOUT_MS
      connection.setRequestProperty("User-Agent", userAgent)
      headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
      val status = connection.responseCode
      if (status !in 200..299) throw HttpStatusException(status, "${parsed.host}${parsed.path}")
      read(connection)
    } finally {
      connection.disconnect()
    }
  }

  private suspend fun InputStream.readLimited(maxBytes: Long): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_SIZE)
    while (true) {
      coroutineContext.ensureActive()
      val count = read(buffer)
      if (count < 0) return output.toByteArray()
      if (output.size() + count > maxBytes) throw ResponseTooLargeException(maxBytes)
      output.write(buffer, 0, count)
    }
  }

  private companion object {
    const val TIMEOUT_MS = 20_000
    const val BUFFER_SIZE = 64 * 1024
    const val MAX_TEXT_BYTES = 4L * 1024 * 1024
    val LOOPBACK = setOf("localhost", "127.0.0.1")
  }
}

/**
 * The server answered a request for [resource] (host and path, without query) with [status].
 */
class HttpStatusException(val status: Int, resource: String) : IOException("HTTP $status for $resource")

class ResponseTooLargeException(maxBytes: Long) : IOException("response exceeds $maxBytes bytes")
