package com.nordinary.hush.packs

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import com.nordinary.hush.net.HttpClient
import com.nordinary.hush.net.OnlineEndpoints
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds sound packs online: in the built-in index, and in the latest release of a GitHub
 * repository.
 */
@Singleton
class PackCatalog @Inject constructor(
  private val httpClient: HttpClient,
  private val gson: Gson,
  private val endpoints: OnlineEndpoints,
) {

  /**
   * @return the packs of the built-in index that this version of Hush can install.
   * @throws IOException if the index cannot be fetched or read.
   */
  suspend fun index(): List<IndexPack> {
    val index = parse(httpClient.getText(endpoints.packIndexUrl), IndexJson::class.java)
    if (index.format != INDEX_FORMAT) throw IOException("unsupported index format ${index.format}")
    return index.packs.orEmpty().mapNotNull { it.toIndexPack() }
  }

  /**
   * @return the pack in the latest release of the GitHub repository at [repoUrl].
   * @throws IllegalArgumentException if [repoUrl] is not a GitHub repository URL.
   * @throws IOException if the release cannot be fetched or holds no pack.
   */
  suspend fun latestRelease(repoUrl: String): RepoPack {
    val match = requireNotNull(REPO_URL.matchEntire(repoUrl.trim())) { "not a GitHub repository URL" }
    val (owner, repo) = match.destructured
    val release = parse(
      httpClient.getText(
        "${endpoints.gitHubApiUrl}/repos/$owner/$repo/releases/latest",
        mapOf("Accept" to "application/vnd.github+json"),
      ),
      ReleaseJson::class.java,
    )

    val asset = release.assets.orEmpty().firstOrNull { it.name?.endsWith(PACK_EXTENSION) == true }
      ?: throw NoPackInReleaseException()

    val url = asset.downloadUrl?.takeIf(httpClient::accepts) ?: throw IOException("invalid asset URL")
    return RepoPack(
      repoUrl = "https://github.com/$owner/$repo",
      name = release.name?.takeIf { it.isNotBlank() } ?: repo,
      assetId = asset.id ?: throw IOException("asset id missing"),
      url = url,
      size = asset.size ?: -1,
      sha256 = asset.digest?.takeIf { it.startsWith(SHA256_PREFIX) }?.removePrefix(SHA256_PREFIX),
    )
  }

  private fun <T> parse(json: String, type: Class<T>): T {
    return try {
      gson.fromJson(json, type) ?: throw IOException("empty response")
    } catch (e: JsonParseException) {
      throw IOException("invalid response", e)
    }
  }

  private fun IndexPackJson.toIndexPack(): IndexPack? {
    if (id == null || !PackManifest.ID_PATTERN.matches(id)) return null
    if (url == null || !httpClient.accepts(url) || sha256 == null ||
      (minFormat ?: 1) > PackManifest.FORMAT
    ) {
      return null
    }
    return IndexPack(
      id = id,
      version = version ?: return null,
      name = name ?: return null,
      description = description.orEmpty(),
      author = author.orEmpty(),
      url = url,
      sha256 = sha256,
      size = size ?: -1,
      sounds = sounds ?: 0,
      licenses = licenses.orEmpty(),
    )
  }

  private class IndexJson(val format: Int?, val packs: List<IndexPackJson>?)

  private class IndexPackJson(
    val id: String?,
    val version: Int?,
    val name: String?,
    val description: String?,
    val author: String?,
    val url: String?,
    val sha256: String?,
    val size: Long?,
    val sounds: Int?,
    val licenses: List<String>?,
    val minFormat: Int?,
  )

  private class ReleaseJson(val name: String?, val assets: List<AssetJson>?)

  private class AssetJson(
    val id: Long?,
    val name: String?,
    val size: Long?,
    val digest: String?,
    @SerializedName("browser_download_url") val downloadUrl: String?,
  )

  private companion object {
    const val INDEX_FORMAT = 1
    const val PACK_EXTENSION = ".hushpack"
    const val SHA256_PREFIX = "sha256:"
    val REPO_URL = Regex("https://github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?/?")
  }
}

data class IndexPack(
  val id: String,
  val version: Int,
  val name: String,
  val description: String,
  val author: String,
  val url: String,
  val sha256: String,
  val size: Long,
  val sounds: Int,
  val licenses: List<String>,
)

/**
 * The pack asset of a GitHub release. [sha256] is `null` when GitHub reports no digest.
 */
data class RepoPack(
  val repoUrl: String,
  val name: String,
  val assetId: Long,
  val url: String,
  val size: Long,
  val sha256: String?,
)

class NoPackInReleaseException : IOException("the latest release holds no pack")
