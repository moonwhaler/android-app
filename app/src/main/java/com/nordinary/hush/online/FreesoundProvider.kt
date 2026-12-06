package com.nordinary.hush.online

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import com.nordinary.hush.models.Credit
import com.nordinary.hush.net.HttpClient
import com.nordinary.hush.net.HttpStatusException
import com.nordinary.hush.net.OnlineEndpoints
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.useraudio.LoopRange
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Searches Freesound with the user's API key for recordings under CC0 1.0, CC BY 3.0 or CC BY 4.0
 * that are long enough for a loop.
 */
@Singleton
class FreesoundProvider @Inject constructor(
  private val httpClient: HttpClient,
  private val gson: Gson,
  private val endpoints: OnlineEndpoints,
  private val settingsRepository: SettingsRepository,
) : SoundProvider {

  /**
   * @throws MissingApiKeyException if no API key is set.
   * @throws IOException if the search fails; a rejected key is an HTTP 401.
   */
  override suspend fun search(query: String, page: Int): ResultPage {
    val parameters = mapOf(
      "query" to query,
      "filter" to FILTER,
      "fields" to FIELDS,
      "page" to page.toString(),
      "page_size" to PAGE_SIZE.toString(),
    ).entries.joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8")}" }

    val json = try {
      httpClient.getText("${endpoints.freesoundApiUrl}/search/text/?$parameters", authorization())
    } catch (e: HttpStatusException) {
      if (e.status == 404 && page > 1) return ResultPage(emptyList(), false)
      throw e
    }

    val response = try {
      gson.fromJson(json, SearchJson::class.java) ?: throw IOException("empty response")
    } catch (e: JsonParseException) {
      throw IOException("invalid response", e)
    }

    return ResultPage(response.results.orEmpty().mapNotNull { it.toRemoteSound() }, response.next != null)
  }

  override suspend fun download(sound: RemoteSound, target: File, onProgress: (Long, Long) -> Unit) {
    httpClient.download(sound.downloadUrl, target, MAX_DOWNLOAD_BYTES, onProgress = onProgress)
  }

  fun hasApiKey(): Boolean = settingsRepository.getFreesoundApiKey() != null

  private fun authorization(): Map<String, String> {
    val key = settingsRepository.getFreesoundApiKey() ?: throw MissingApiKeyException()
    return mapOf("Authorization" to "Token $key")
  }

  private fun SoundJson.toRemoteSound(): RemoteSound? {
    val licenseName = license?.let { LICENSES[it.substringAfter("://").trimEnd('/')] } ?: return null
    val previewUrl = previews?.lowQuality?.takeIf(httpClient::accepts) ?: return null
    val downloadUrl = previews.highQuality?.takeIf(httpClient::accepts) ?: return null
    if (id == null || name == null || username == null || url == null || duration == null) return null
    return RemoteSound(
      id = id.toString(),
      durationSeconds = duration,
      previewUrl = previewUrl,
      downloadUrl = downloadUrl,
      credit = Credit(name, username, licenseName, license, url),
    )
  }

  private class SearchJson(val next: String?, val results: List<SoundJson>?)

  private class SoundJson(
    val id: Long?,
    val name: String?,
    val username: String?,
    val license: String?,
    val url: String?,
    val duration: Double?,
    val previews: PreviewsJson?,
  )

  private class PreviewsJson(
    @SerializedName("preview-lq-mp3") val lowQuality: String?,
    @SerializedName("preview-hq-ogg") val highQuality: String?,
  )

  private companion object {
    const val PAGE_SIZE = 20
    const val FIELDS = "id,name,username,license,url,duration,previews"
    const val FILTER = "duration:[${LoopRange.MIN_DURATION} TO *] license:(\"Creative Commons 0\" OR \"Attribution\")"
    const val MAX_DOWNLOAD_BYTES = 64L * 1024 * 1024
    val LICENSES = mapOf(
      "creativecommons.org/publicdomain/zero/1.0" to "CC0 1.0",
      "creativecommons.org/licenses/by/3.0" to "CC BY 3.0",
      "creativecommons.org/licenses/by/4.0" to "CC BY 4.0",
    )
  }
}

class MissingApiKeyException : IOException("no Freesound API key")
