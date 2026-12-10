package com.nordinary.hush.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.nordinary.hush.R
import com.nordinary.hush.activity.MainActivity
import com.nordinary.hush.ext.keysFlow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes backups on a schedule into a folder the user picked, when the saved data changed since the last one, and
 * keeps the newest [KEPT_BACKUPS] of them. Its state lives in its own preferences file, which device transfers leave
 * out, as the folder permission doesn't carry over.
 */
@Singleton
class AutoBackup @Inject constructor(
  @ApplicationContext private val context: Context,
  private val writer: BackupWriter,
) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  val status: Flow<BackupStatus> = prefs.keysFlow(KEYS).map { status() }

  fun status() = BackupStatus(
    folder = prefs.getString(KEY_FOLDER, null)?.toUri(),
    folderName = prefs.getString(KEY_FOLDER_NAME, null),
    interval = prefs.getString(KEY_INTERVAL, null)
      ?.let { name -> BackupInterval.entries.find { it.name == name } }
      ?: BackupInterval.WEEKLY,
    includeOriginals = prefs.getBoolean(KEY_INCLUDE_ORIGINALS, true),
    lastBackupAt = prefs.getLong(KEY_LAST_BACKUP, 0).takeIf { it > 0 },
    failures = prefs.getInt(KEY_FAILURES, 0),
  )

  /**
   * Turns automatic backups on, into the folder at [tree] from the system folder picker.
   */
  fun setFolder(tree: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    context.contentResolver.takePersistableUriPermission(tree, flags)
    status().folder?.takeIf { it != tree }?.let(::releaseFolder)
    prefs.edit {
      putString(KEY_FOLDER, tree.toString())
      putString(KEY_FOLDER_NAME, folderName(tree))
      remove(KEY_FINGERPRINT)
      putInt(KEY_FAILURES, 0)
    }

    clearFailureNotification()
    schedule()
  }

  fun turnOff() {
    status().folder?.let(::releaseFolder)
    prefs.edit {
      remove(KEY_FOLDER)
      remove(KEY_FOLDER_NAME)
      remove(KEY_FINGERPRINT)
      putInt(KEY_FAILURES, 0)
    }

    clearFailureNotification()
    schedule()
  }

  /**
   * Schedules the periodic job again when a folder is set but the job is gone, as after a force stop.
   */
  fun ensureScheduled() {
    val scheduler = context.getSystemService(JobScheduler::class.java)
    if (status().folder != null && scheduler.getPendingJob(JOB_ID) == null) schedule()
  }

  fun setInterval(interval: BackupInterval) {
    prefs.edit { putString(KEY_INTERVAL, interval.name) }
    schedule()
  }

  /**
   * Sets whether backups hold the originals of the user sounds, for backups made by hand and automatic ones.
   */
  fun setIncludeOriginals(include: Boolean) {
    prefs.edit { putBoolean(KEY_INCLUDE_ORIGINALS, include) }
  }

  /**
   * Notes the time of a backup made by hand.
   */
  fun recordBackup() {
    prefs.edit { putLong(KEY_LAST_BACKUP, System.currentTimeMillis()) }
  }

  /**
   * Writes a backup into the folder unless nothing changed since the last one and that one is still there. A failure
   * is noted, and from the second in a row on, a notification tells about it.
   */
  suspend fun run() = withContext(Dispatchers.IO) {
    val status = status()
    val tree = status.folder ?: return@withContext
    try {
      val fingerprint = writer.fingerprint(status.includeOriginals)
      val saved = children(tree).keys.any { it.startsWith(AUTO_PREFIX) }
      if (saved && fingerprint == prefs.getString(KEY_FINGERPRINT, null)) {
        recordSuccess()
        return@withContext
      }

      write(tree, status.includeOriginals)
      prefs.edit {
        putString(KEY_FINGERPRINT, fingerprint)
        putLong(KEY_LAST_BACKUP, System.currentTimeMillis())
      }

      recordSuccess()
      prune(tree)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(LOG_TAG, "run: backup failed", e)
      val failures = status.failures + 1
      prefs.edit { putInt(KEY_FAILURES, failures) }
      if (failures >= NOTIFY_AFTER_FAILURES) notifyFailure()
    }
  }

  private suspend fun write(tree: Uri, includeOriginals: Boolean) {
    val name = "$AUTO_PREFIX${LocalDateTime.now().format(NAME_TIME)}.zip"
    val document = DocumentsContract.createDocument(context.contentResolver, folderDocument(tree), MIME_TYPE, name)
      ?: throw IOException("can't create $name")

    writer.writeDocument(document, includeOriginals)
  }

  private fun recordSuccess() {
    prefs.edit { putInt(KEY_FAILURES, 0) }
    clearFailureNotification()
  }

  /**
   * The folder's documents by display name, mapped to their document ids. Throws when the folder can't be read.
   */
  private fun children(tree: Uri): Map<String, String> {
    val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val projection =
      arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
    val cursor =
      context.contentResolver.query(uri, projection, null, null, null) ?: throw IOException("can't list $tree")
    return cursor.use { buildMap { while (it.moveToNext()) put(it.getString(1), it.getString(0)) } }
  }

  /**
   * Deletes the automatic backups beyond the newest [KEPT_BACKUPS]. A failure leaves them for the next run.
   */
  private fun prune(tree: Uri) {
    try {
      val documents = children(tree)
      staleAutoBackups(documents.keys).forEach { name ->
        DocumentsContract.deleteDocument(
          context.contentResolver,
          DocumentsContract.buildDocumentUriUsingTree(tree, documents.getValue(name)),
        )
      }
    } catch (e: Exception) {
      Log.w(LOG_TAG, "prune: failed", e)
    }
  }

  private fun folderDocument(tree: Uri): Uri {
    return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
  }

  private fun folderName(tree: Uri): String? {
    val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
    return context.contentResolver.query(folderDocument(tree), projection, null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) cursor.getString(0) else null
    }
  }

  private fun releaseFolder(tree: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    try {
      context.contentResolver.releasePersistableUriPermission(tree, flags)
    } catch (e: SecurityException) {
      Log.w(LOG_TAG, "releaseFolder: no permission held for $tree", e)
    }
  }

  private fun schedule() {
    val scheduler = context.getSystemService(JobScheduler::class.java)
    if (status().folder == null) {
      scheduler.cancel(JOB_ID)
      return
    }

    JobInfo.Builder(JOB_ID, ComponentName(context, AutoBackupJob::class.java))
      .setPeriodic(status().interval.days * DAY_MILLIS)
      .setPersisted(true)
      .setRequiresBatteryNotLow(true)
      .setRequiresStorageNotLow(true)
      .build()
      .also(scheduler::schedule)
  }

  private fun notifyFailure() {
    val notifications = NotificationManagerCompat.from(context)
    if (!notifications.areNotificationsEnabled()) return
    NotificationChannel(
      CHANNEL_ID,
      context.getString(R.string.notification_channel_backups__name),
      NotificationManager.IMPORTANCE_LOW,
    )
      .apply { description = context.getString(R.string.notification_channel_backups__description) }
      .also(notifications::createNotificationChannel)

    val open = PendingIntent.getActivity(
      context,
      0,
      MainActivity.backupIntent(context),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.launcher_24)
      .setContentTitle(context.getString(R.string.auto_backup_failed))
      .setContentText(context.getString(R.string.auto_backup_failed_summary))
      .setContentIntent(open)
      .setAutoCancel(true)
      .build()

    try {
      notifications.notify(NOTIFICATION_ID, notification)
    } catch (e: SecurityException) {
      Log.w(LOG_TAG, "notifyFailure: notifications not allowed", e)
    }
  }

  private fun clearFailureNotification() {
    NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
  }

  companion object {
    const val PREFS_NAME = "backup_state"
    const val KEPT_BACKUPS = 3
    const val AUTO_PREFIX = "hush-auto-"
    const val MIME_TYPE = "application/zip"

    /**
     * The automatic backups among the files named [names] that are older than the newest [KEPT_BACKUPS].
     */
    fun staleAutoBackups(names: Collection<String>): List<String> {
      return names.filter { it.startsWith(AUTO_PREFIX) && it.endsWith(".zip") }.sortedDescending().drop(KEPT_BACKUPS)
    }

    private const val LOG_TAG = "AutoBackup"
    private const val JOB_ID = 0x4b42
    private const val NOTIFICATION_ID = 0x4b42
    private const val NOTIFY_AFTER_FAILURES = 2
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000
    private const val CHANNEL_ID = "com.nordinary.hush.backups"
    private const val KEY_FOLDER = "folder"
    private const val KEY_FOLDER_NAME = "folder_name"
    private const val KEY_INTERVAL = "interval"
    private const val KEY_INCLUDE_ORIGINALS = "include_originals"
    private const val KEY_LAST_BACKUP = "last_backup"
    private const val KEY_FINGERPRINT = "fingerprint"
    private const val KEY_FAILURES = "failures"
    private val KEYS =
      listOf(KEY_FOLDER, KEY_FOLDER_NAME, KEY_INTERVAL, KEY_INCLUDE_ORIGINALS, KEY_LAST_BACKUP, KEY_FAILURES)
    private val NAME_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
  }
}

enum class BackupInterval(val days: Int) { DAILY(1), WEEKLY(7) }

/**
 * The state of backups: the [folder] of automatic backups, `null` when they are off, the time of the last backup and
 * the number of automatic backups that failed in a row.
 */
data class BackupStatus(
  val folder: Uri?,
  val folderName: String?,
  val interval: BackupInterval,
  val includeOriginals: Boolean,
  val lastBackupAt: Long?,
  val failures: Int,
)
