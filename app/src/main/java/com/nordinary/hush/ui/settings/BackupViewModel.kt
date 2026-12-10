package com.nordinary.hush.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nordinary.hush.R
import com.nordinary.hush.backup.AutoBackup
import com.nordinary.hush.backup.BackupEstimate
import com.nordinary.hush.backup.BackupInterval
import com.nordinary.hush.backup.BackupSummary
import com.nordinary.hush.backup.BackupTasks
import com.nordinary.hush.backup.BackupWriter
import com.nordinary.hush.backup.RestoreMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject constructor(
  private val writer: BackupWriter,
  private val tasks: BackupTasks,
  private val autoBackup: AutoBackup,
) : ViewModel() {

  val status = autoBackup.status.stateIn(viewModelScope, SharingStarted.Eagerly, autoBackup.status())

  private val _estimate = MutableStateFlow<BackupEstimate?>(null)
  val estimate: StateFlow<BackupEstimate?> = _estimate.asStateFlow()

  val work = tasks.work

  private val _pendingRestore = MutableStateFlow<PendingRestore?>(null)
  val pendingRestore: StateFlow<PendingRestore?> = _pendingRestore.asStateFlow()

  val result = tasks.result

  private val inspectFailures = Channel<BackupTasks.Event>(Channel.BUFFERED)
  val messages = merge(tasks.events, inspectFailures.receiveAsFlow()).map(::message)

  fun loadEstimate() {
    viewModelScope.launch { _estimate.value = writer.estimate() }
  }

  fun setIncludeOriginals(include: Boolean) = autoBackup.setIncludeOriginals(include)

  fun create(uri: Uri) = tasks.create(uri)

  /**
   * Reads what the file at [uri] holds and asks how to restore it.
   */
  fun inspect(uri: Uri) {
    viewModelScope.launch {
      try {
        _pendingRestore.value = PendingRestore(uri, tasks.inspect(uri))
      } catch (e: Exception) {
        inspectFailures.send(BackupTasks.failure(e) ?: throw e)
      }
    }
  }

  fun dismissRestore() {
    _pendingRestore.value = null
  }

  fun restore(mode: RestoreMode, restoreSettings: Boolean) {
    val pending = _pendingRestore.value ?: return
    _pendingRestore.value = null
    tasks.restore(pending.uri, mode, restoreSettings)
  }

  fun dismissResult() = tasks.dismissResult()

  fun downloadMissingPacks() = tasks.downloadMissingPacks()

  fun setFolder(tree: Uri) = autoBackup.setFolder(tree)

  fun turnOffAutoBackup() = autoBackup.turnOff()

  fun setInterval(interval: BackupInterval) = autoBackup.setInterval(interval)

  private fun message(event: BackupTasks.Event): Int = when (event) {
    BackupTasks.Event.SAVED -> R.string.backup_saved
    BackupTasks.Event.SAVE_FAILED -> R.string.backup_failed
    BackupTasks.Event.NEWER -> R.string.restore_newer
    BackupTasks.Event.INVALID -> R.string.restore_invalid
    BackupTasks.Event.NO_SPACE -> R.string.restore_no_space
    BackupTasks.Event.READ_FAILED -> R.string.restore_read_failed
    BackupTasks.Event.PACKS_DOWNLOADING -> R.string.restore_packs_downloading
    BackupTasks.Event.PACKS_FAILED -> R.string.restore_packs_failed
  }

  data class PendingRestore(val uri: Uri, val summary: BackupSummary)
}
