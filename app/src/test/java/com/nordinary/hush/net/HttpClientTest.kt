package com.nordinary.hush.net

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HttpClientTest {

  @get:Rule
  val folder = TemporaryFolder()

  private val server = MockWebServer()
  private val client = HttpClient("Hush/test", allowLoopbackHttp = true)

  @Before
  fun setUp() {
    server.start()
  }

  @After
  fun tearDown() {
    server.close()
  }

  @Test
  fun getText_sendsHeadersAndReturnsBody() = runTest {
    server.enqueue(MockResponse.Builder().body("hello").build())
    assertEquals("hello", client.getText(server.url("/a").toString(), mapOf("Authorization" to "Token k")))
    val request = server.takeRequest()
    assertEquals("Hush/test", request.headers["User-Agent"])
    assertEquals("Token k", request.headers["Authorization"])
  }

  @Test
  fun getText_throwsOnErrorStatusWithoutQuery() = runTest {
    server.enqueue(MockResponse.Builder().code(401).build())
    val error = runCatching { client.getText(server.url("/a?token=secret").toString()) }.exceptionOrNull()
    assertEquals(401, (error as HttpStatusException).status)
    assertFalse(error.message!!.contains("secret"))
  }

  @Test
  fun download_writesFileAndReportsProgress() = runTest {
    server.enqueue(MockResponse.Builder().body("x".repeat(100_000)).build())
    val target = folder.newFile()
    var last = 0L
    client.download(server.url("/f").toString(), target, maxBytes = 200_000) { written, _ -> last = written }
    assertEquals(100_000L, target.length())
    assertEquals(100_000L, last)
  }

  @Test
  fun download_deletesTargetWhenTooLarge() = runTest {
    server.enqueue(MockResponse.Builder().body("x".repeat(10_000)).build())
    val target = folder.newFile()
    val error = runCatching { client.download(server.url("/f").toString(), target, maxBytes = 1_000) }.exceptionOrNull()
    assertTrue(error is ResponseTooLargeException)
    assertFalse(target.exists())
  }

  @Test
  fun refusesPlainHttpToOtherHosts() = runTest {
    val strict = HttpClient("Hush/test", allowLoopbackHttp = false)
    val error = runCatching { strict.getText(server.url("/a").toString()) }.exceptionOrNull()
    assertTrue(error is IllegalArgumentException)
  }
}
