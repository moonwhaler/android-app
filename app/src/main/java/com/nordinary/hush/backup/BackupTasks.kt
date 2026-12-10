package com.nordinary.hush.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import com.nordinary.hush.packs.NotEnoughSpaceException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the backups and restores started by hand in an app-wide scope, so they finish when the user leaves the page
 * that started them. Their outcomes wait in [events] and [result] until the page shows them.
 */
@Singleton
class BackupTasks @Inject constructor(
  @ApplicationContext private val context: Context,
  private val writer: BackupWriter,
  private val restorer: BackupRestorer,
  private val autoBackup: AutoBackup,
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _work = MutableStateFlow<Work?>(null)
  val work: StateFlow<Work?> = _work.asStateFlow()

  private val _result = MutableStateFlow<RestoreResult?>(null)
  val result: StateFlow<RestoreResult?> = _result.asStateFlow()

  private val _events = Channel<Event>(Channel.BUFFERED)
  val events = _events.receiveAsFlow()

  /**
   * Writes a backup to [document], which is deleted again if writing fails.
   */
  fun create(document: Uri) = start(Work.CREATING) {
    try {
      writer.writeDocument(document, autoBackup.status().includeOriginals)
      autoBackup.recordBackup()
      Event.SAVED
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(LOG_TAG, "create: failed", e)
      Event.SAVE_FAILED
    }
  }

  /**
   * Reads what the backup in [file] holds.
   */
  suspend fun inspect(file: Uri): BackupSummary = restorer.inspect { open(file) }

  fun restore(file: Uri, mode: RestoreMode, restoreSettings: Boolean) = start(Work.RESTORING) {
    try {
      _result.value = restorer.restore({ open(file) }, mode, restoreSettings)
      null
    } catch (e: Exception) {
      failure(e) ?: throw e
    }
  }

  fun dismissResult() {
    _result.value = null
  }

  /**
   * Starts the download of the packs that the last restore found missing.
   */
  fun downloadMissingPacks() {
    val packs = _result.value?.missingPacks ?: return
    _result.value = null
    scope.launch {
      val event = try {
        restorer.downloadPacks(packs)
        Event.PACKS_DOWNLOADING
      } catch (e: IOException) {
        Log.w(LOG_TAG, "downloadMissingPacks: failed", e)
        Event.PACKS_FAILED
      }

      _events.send(event)
    }
  }

  private fun start(work: Work, block: suspend () -> Event?) {
    if (_work.value != null) return
    _work.value = work
    scope.launch {
      try {
        block()?.let { _events.send(it) }
      } finally {
        _work.value = null
      }
    }
  }

  private fun open(uri: Uri): InputStream {
    return context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("$uri")
  }

  enum class Work { CREATING, RESTORING }

  enum class Event { SAVED, SAVE_FAILED, NEWER, INVALID, NO_SPACE, READ_FAILED, PACKS_DOWNLOADING, PACKS_FAILED }

  companion object {
    private const val LOG_TAG = "BackupTasks"

    /**
     * The event for a backup file that can't be restored, or `null` for an error that isn't about the file.
     */
    fun failure(error: Exception): Event? {
      val event = when (error) {
        is NewerBackupException -> Event.NEWER
        is InvalidBackupException -> Event.INVALID
        is NotEnoughSpaceException -> Event.NO_SPACE
        is IOException -> Event.READ_FAILED
        else -> return null
      }

      Log.w(LOG_TAG, "restore failed", error)
      return event
    }
  }
}
