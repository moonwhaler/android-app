package com.nordinary.hush.online

import com.nordinary.hush.models.Credit
import java.io.File

/**
 * A service that offers single recordings to import as user sounds.
 */
interface SoundProvider {

  /**
   * @return page [page] (from 1) of the recordings matching [query].
   */
  suspend fun search(query: String, page: Int): ResultPage

  /**
   * Downloads the audio of [sound] to [target].
   */
  suspend fun download(sound: RemoteSound, target: File)
}

data class ResultPage(val sounds: List<RemoteSound>, val hasMore: Boolean)

/**
 * A recording offered by a [SoundProvider]; [previewUrl] streams a short-latency preview.
 */
data class RemoteSound(
  val id: String,
  val durationSeconds: Double,
  val previewUrl: String,
  val downloadUrl: String,
  val credit: Credit,
)
