package com.nordinary.hush.ui.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nordinary.hush.R
import com.nordinary.hush.backup.AutoBackup
import com.nordinary.hush.backup.BackupEstimate
import com.nordinary.hush.backup.BackupInterval
import com.nordinary.hush.backup.BackupRestorer
import com.nordinary.hush.backup.BackupSummary
import com.nordinary.hush.backup.BackupWriter
import com.nordinary.hush.backup.InvalidBackupException
import com.nordinary.hush.backup.NewerBackupException
import com.nordinary.hush.backup.RestoreMode
import com.nordinary.hush.backup.RestoreResult
import com.nordinary.hush.packs.NotEnoughSpaceException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  private val writer: BackupWriter,
  private val restorer: BackupRestorer,
  private val autoBackup: AutoBackup,
) : ViewModel() {

  val status = autoBackup.status.stateIn(viewModelScope, SharingStarted.Eagerly, autoBackup.status())

  private val _estimate = MutableStateFlow<BackupEstimate?>(null)
  val estimate: StateFlow<BackupEstimate?> = _estimate.asStateFlow()

  private val _work = MutableStateFlow<Work?>(null)
  val work: StateFlow<Work?> = _work.asStateFlow()

  private val _pendingRestore = MutableStateFlow<PendingRestore?>(null)
  val pendingRestore: StateFlow<PendingRestore?> = _pendingRestore.asStateFlow()

  private val _result = MutableStateFlow<RestoreResult?>(null)
  val result: StateFlow<RestoreResult?> = _result.asStateFlow()

  private val _messages = Channel<Int>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  fun loadEstimate() {
    viewModelScope.launch { _estimate.value = writer.estimate() }
  }

  fun setIncludeOriginals(include: Boolean) = autoBackup.setIncludeOriginals(include)

  /**
   * Writes a backup to the document at [uri], which is deleted again if writing fails.
   */
  fun create(uri: Uri) {
    viewModelScope.launch {
      _work.value = Work.CREATING
      val message = try {
        writer.writeDocument(uri, status.value.includeOriginals)
        autoBackup.recordBackup()
        R.string.backup_saved
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "create: failed", e)
        R.string.backup_failed
      } finally {
        _work.value = null
      }

      _messages.send(message)
    }
  }

  /**
   * Reads what the file at [uri] holds and asks how to restore it.
   */
  fun inspect(uri: Uri) {
    viewModelScope.launch {
      try {
        _pendingRestore.value = PendingRestore(uri, restorer.inspect { open(uri) })
      } catch (e: Exception) {
        _messages.send(failureMessage(e) ?: throw e)
      }
    }
  }

  fun dismissRestore() {
    _pendingRestore.value = null
  }

  fun restore(mode: RestoreMode, restoreSettings: Boolean) {
    val pending = _pendingRestore.value ?: return
    _pendingRestore.value = null
    viewModelScope.launch {
      _work.value = Work.RESTORING
      try {
        _result.value = restorer.restore({ open(pending.uri) }, mode, restoreSettings)
      } catch (e: Exception) {
        _messages.send(failureMessage(e) ?: throw e)
      } finally {
        _work.value = null
      }
    }
  }

  fun dismissResult() {
    _result.value = null
  }

  fun downloadMissingPacks() {
    val packs = _result.value?.missingPacks ?: return
    _result.value = null
    viewModelScope.launch {
      val message = try {
        restorer.downloadPacks(packs)
        R.string.restore_packs_downloading
      } catch (e: IOException) {
        Log.w(LOG_TAG, "downloadMissingPacks: failed", e)
        R.string.restore_packs_failed
      }

      _messages.send(message)
    }
  }

  fun setFolder(tree: Uri) = autoBackup.setFolder(tree)

  fun turnOffAutoBackup() = autoBackup.turnOff()

  fun setInterval(interval: BackupInterval) = autoBackup.setInterval(interval)

  private fun open(uri: Uri): InputStream {
    return context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("$uri")
  }

  /**
   * The message for a failed restore, or `null` for an error that isn't about the file.
   */
  private fun failureMessage(error: Exception): Int? {
    val message = when (error) {
      is NewerBackupException -> R.string.restore_newer
      is InvalidBackupException -> R.string.restore_invalid
      is NotEnoughSpaceException -> R.string.restore_no_space
      is IOException -> R.string.restore_read_failed
      else -> return null
    }

    Log.w(LOG_TAG, "restore failed", error)
    return message
  }

  enum class Work { CREATING, RESTORING }

  data class PendingRestore(val uri: Uri, val summary: BackupSummary)

  private companion object {
    const val LOG_TAG = "BackupViewModel"
  }
}
