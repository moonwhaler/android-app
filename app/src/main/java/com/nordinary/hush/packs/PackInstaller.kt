package com.nordinary.hush.packs

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.nordinary.hush.engine.source.recorded.ClipLoader
import com.nordinary.hush.engine.source.recorded.ClipRef
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.net.HttpClient
import com.nordinary.hush.repository.PresetSoundRemover
import com.nordinary.hush.service.SoundPlaybackService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads, verifies and installs sound packs. Each download is keyed by [PackDownload.key] and
 * runs until it finishes, fails or is cancelled, also after the screen that started it closes.
 * Call its functions on the main thread.
 */
@Singleton
class PackInstaller internal constructor(
  private val downloadDir: File,
  private val httpClient: HttpClient,
  private val gson: Gson,
  private val packRepository: PackRepository,
  private val presetSoundRemover: PresetSoundRemover,
  private val clipLoader: ClipLoader,
  private val stopSound: (String) -> Unit,
  private val scope: CoroutineScope,
) {

  @Inject
  constructor(
    @ApplicationContext context: Context,
    httpClient: HttpClient,
    gson: Gson,
    packRepository: PackRepository,
    presetSoundRemover: PresetSoundRemover,
    clipLoader: ClipLoader,
    playbackServiceController: SoundPlaybackService.Controller,
  ) : this(
    File(context.cacheDir, "pack_downloads"),
    httpClient,
    gson,
    packRepository,
    presetSoundRemover,
    clipLoader,
    playbackServiceController::stopSound,
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
  )

  private val statesFlow = MutableStateFlow<Map<String, State>>(emptyMap())
  private val jobs = mutableMapOf<String, Job>()
  private val pending = mutableMapOf<String, Staged>()
  private val commitMutex = Mutex()

  /**
   * The state of every download that is running, waiting for confirmation or failed.
   */
  val states: StateFlow<Map<String, State>> = statesFlow

  fun install(download: PackDownload) {
    if (download.key in jobs) return
    pending.remove(download.key)?.let { scope.launch { packRepository.discard(it.dir) } }
    setState(download.key, State.Downloading(0, download.size))
    launchJob(download.key) {
      var staging: File? = null
      try {
        val staged = stage(download).also { staging = it.dir }
        commitMutex.withLock {
          val confirmation = confirmationFor(staged)
          if (confirmation == null) {
            commit(staged)
            setState(download.key, null)
          } else {
            pending[download.key] = staged
            staging = null
            setState(download.key, confirmation)
          }
        }
      } catch (e: CancellationException) {
        setState(download.key, null)
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "install: ${download.key} failed", e)
        setState(download.key, State.Failed(e))
      } finally {
        staging?.let { packRepository.discard(it) }
      }
    }
  }

  /**
   * Installs a pack that waits in [State.AwaitingConfirmation].
   */
  fun confirm(key: String) {
    val staged = pending.remove(key) ?: return
    setState(key, State.Verifying)
    launchJob(key) {
      try {
        commitMutex.withLock { commit(staged) }
        setState(key, null)
      } catch (e: CancellationException) {
        packRepository.discard(staged.dir)
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "confirm: $key failed", e)
        packRepository.discard(staged.dir)
        setState(key, State.Failed(e))
      }
    }
  }

  /**
   * Stops the sounds of [pack], removes them from the saved presets and deletes the pack. Presets
   * that contain no other sound are deleted with their shortcuts.
   */
  suspend fun remove(pack: InstalledPack) = withContext(NonCancellable) {
    commitMutex.withLock {
      pack.pack.soundIds.forEach(stopSound)
      presetSoundRemover.removeSounds(pack.pack.soundIds)
      packRepository.delete(pack)
    }
  }

  /**
   * Stops the download with [key], discards a pack that waits for confirmation and clears a failure.
   */
  fun cancel(key: String) {
    jobs.remove(key)?.cancel()
    pending.remove(key)?.let { scope.launch { packRepository.discard(it.dir) } }
    setState(key, null)
  }

  private fun launchJob(key: String, block: suspend () -> Unit) {
    val job = scope.launch { block() }
    jobs[key] = job
    job.invokeOnCompletion { if (jobs[key] == job) jobs.remove(key) }
  }

  private suspend fun stage(download: PackDownload): Staged {
    val needed = download.size * 2 + SPARE_BYTES
    val space = withContext(Dispatchers.IO) { downloadDir.apply { mkdirs() }.usableSpace }
    if (space < needed) throw NotEnoughSpaceException()
    val archive = File(downloadDir, "${UUID.randomUUID()}.zip")
    try {
      httpClient.download(download.url, archive, MAX_ARCHIVE_BYTES) { written, total ->
        setState(download.key, State.Downloading(written, if (total > 0) total else download.size))
      }

      setState(download.key, State.Verifying)
      download.sha256?.let { expected ->
        val actual = withContext(Dispatchers.IO) { sha256(archive) }
        if (!actual.equals(expected, ignoreCase = true)) throw InvalidPackException("checksum mismatch")
      }

      val dir = packRepository.createStagingDir()
      try {
        val pack = verify(archive, dir)
        if (download.packId != null && download.packId != pack.id) {
          throw InvalidPackException("expected pack ${download.packId}, got ${pack.id}")
        }

        return Staged(dir, pack, download.source)
      } catch (e: Throwable) {
        packRepository.discard(dir)
        throw e
      }
    } finally {
      withContext(Dispatchers.IO) { archive.delete() }
    }
  }

  private suspend fun verify(archive: File, dir: File): SoundPack = withContext(Dispatchers.IO) {
    val names = PackArchive.extract(archive, dir, MAX_EXTRACTED_BYTES)
    val pack = PackManifest.parse(File(dir, PackManifest.FILE_NAME).readText(), gson)
    pack.sounds.flatMap { it.clips }.forEach { clip ->
      if (clip.file !in names) throw InvalidPackException("${clip.file} missing")
      clipLoader.load(ClipRef(ClipSource.File(File(dir, clip.file).path), clip.frames))
    }

    pack
  }

  private suspend fun confirmationFor(staged: Staged): State.AwaitingConfirmation? {
    val installed = packRepository.get(staged.pack.id) ?: return null
    val replacesOtherSource = installed.source.repoUrl != staged.source.repoUrl
    val affectedPresets = presetSoundRemover.presetsUsing(droppedSounds(staged)).map { it.name }
    if (!replacesOtherSource && affectedPresets.isEmpty()) return null
    return State.AwaitingConfirmation(replacesOtherSource, affectedPresets)
  }

  private suspend fun commit(staged: Staged) = withContext(NonCancellable) {
    val dropped = droppedSounds(staged)
    dropped.forEach(stopSound)
    if (dropped.isNotEmpty()) presetSoundRemover.removeSounds(dropped)
    packRepository.commit(staged.dir, staged.pack, staged.source)
  }

  private suspend fun droppedSounds(staged: Staged): Set<String> {
    return packRepository.get(staged.pack.id)?.pack?.soundIds.orEmpty() - staged.pack.soundIds
  }

  private fun setState(key: String, state: State?) {
    statesFlow.update { if (state == null) it - key else it + (key to state) }
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }

    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  sealed interface State {
    /** [total] is -1 when unknown. */
    data class Downloading(val written: Long, val total: Long) : State
    data object Verifying : State

    /**
     * The pack is ready but replaces a pack from another source, or removes sounds that
     * [affectedPresets] use.
     */
    data class AwaitingConfirmation(
      val replacesOtherSource: Boolean,
      val affectedPresets: List<String>,
    ) : State

    data class Failed(val error: Exception) : State
  }

  private class Staged(val dir: File, val pack: SoundPack, val source: PackSource)

  private companion object {
    const val LOG_TAG = "PackInstaller"
    const val MAX_ARCHIVE_BYTES = 300L * 1024 * 1024
    const val MAX_EXTRACTED_BYTES = 300L * 1024 * 1024
    const val SPARE_BYTES = 16L * 1024 * 1024
  }
}

class NotEnoughSpaceException : IOException("not enough free space")

/**
 * A pack archive to download from [url]. [packId] is the id the pack must have, if known before the
 * download; [sha256] the archive's checksum, if known; [size] its size in bytes, or -1.
 */
data class PackDownload(
  val key: String,
  val packId: String?,
  val url: String,
  val sha256: String?,
  val size: Long,
  val source: PackSource,
) {

  companion object {
    fun of(pack: IndexPack) = PackDownload(pack.id, pack.id, pack.url, pack.sha256, pack.size, PackSource.INDEX)

    fun of(pack: RepoPack) =
      PackDownload(pack.repoUrl, null, pack.url, pack.sha256, pack.size, PackSource(pack.repoUrl, pack.assetId))
  }
}
