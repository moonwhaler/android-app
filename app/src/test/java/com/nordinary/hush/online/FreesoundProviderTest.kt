package com.nordinary.hush.online

import com.google.gson.Gson
import com.nordinary.hush.models.Credit
import com.nordinary.hush.net.HttpClient
import com.nordinary.hush.net.HttpStatusException
import com.nordinary.hush.net.OnlineEndpoints
import com.nordinary.hush.repository.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FreesoundProviderTest {

  private val server = MockWebServer()
  private val settings = mockk<SettingsRepository>()
  private lateinit var provider: FreesoundProvider

  @Before
  fun setUp() {
    server.start()
    every { settings.getFreesoundApiKey() } returns "secret"
    provider = FreesoundProvider(
      HttpClient("Hush/test", allowLoopbackHttp = true),
      Gson(),
      OnlineEndpoints("", "", server.url("/apiv2").toString()),
      settings,
    )
  }

  @After
  fun tearDown() {
    server.close()
  }

  @Test
  fun search_sendsTheKeyAndKeepsAllowedLicenses() = runTest {
    val base = server.url("/").toString()
    server.enqueue(
      MockResponse.Builder().body(
        """
        {"next": "https://freesound.org/apiv2/search/text/?page=2", "results": [
          {"id": 1, "name": "Rain.wav", "username": "a", "license": "https://creativecommons.org/licenses/by/4.0/",
           "url": "https://freesound.org/s/1/", "duration": 30.5,
           "previews": {"preview-lq-mp3": "${base}1.mp3", "preview-hq-ogg": "${base}1.ogg"}},
          {"id": 2, "name": "Sampling", "username": "b", "license": "http://creativecommons.org/licenses/sampling+/1.0/",
           "url": "https://freesound.org/s/2/", "duration": 30,
           "previews": {"preview-lq-mp3": "${base}2.mp3", "preview-hq-ogg": "${base}2.ogg"}},
          {"id": 3, "name": "Zero", "username": "c", "license": "http://creativecommons.org/publicdomain/zero/1.0/",
           "url": "https://freesound.org/s/3/", "duration": 12,
           "previews": {"preview-lq-mp3": "${base}3.mp3", "preview-hq-ogg": "${base}3.ogg"}}
        ]}
        """,
      ).build(),
    )

    val page = provider.search("rain roof", 1)
    val request = server.takeRequest()
    assertEquals("Token secret", request.headers["Authorization"])
    assertEquals("rain roof", request.url.queryParameter("query"))
    assertTrue(request.url.queryParameter("filter")!!.contains("license:(\"Creative Commons 0\" OR \"Attribution\")"))
    assertTrue(page.hasMore)
    assertEquals(listOf("1", "3"), page.sounds.map { it.id })
    assertEquals(
      Credit(
        "Rain.wav",
        "a",
        "CC BY 4.0",
        "https://creativecommons.org/licenses/by/4.0/",
        "https://freesound.org/s/1/",
      ),
      page.sounds.first().credit,
    )
    assertEquals("${base}1.ogg", page.sounds.first().downloadUrl)
  }

  @Test
  fun search_reportsRejectedAndMissingKeys() = runTest {
    server.enqueue(MockResponse.Builder().code(401).build())
    val rejected = runCatching { provider.search("rain", 1) }.exceptionOrNull()
    assertEquals(401, (rejected as HttpStatusException).status)

    every { settings.getFreesoundApiKey() } returns null
    assertFalse(provider.hasApiKey())
    assertTrue(runCatching { provider.search("rain", 1) }.exceptionOrNull() is MissingApiKeyException)
  }

  @Test
  fun search_endsWhenAPageIsGone() = runTest {
    server.enqueue(MockResponse.Builder().code(404).build())
    val page = provider.search("rain", 3)
    assertTrue(page.sounds.isEmpty())
    assertFalse(page.hasMore)
  }
}
