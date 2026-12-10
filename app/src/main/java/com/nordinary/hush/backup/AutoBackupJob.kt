package com.nordinary.hush.backup

import android.app.job.JobParameters
import android.app.job.JobService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Runs [AutoBackup] when the system starts its periodic job.
 */
@AndroidEntryPoint
class AutoBackupJob : JobService() {

  @Inject
  lateinit var autoBackup: AutoBackup

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var job: Job? = null

  override fun onStartJob(params: JobParameters): Boolean {
    job = scope.launch {
      autoBackup.run()
      jobFinished(params, false)
    }

    return true
  }

  override fun onStopJob(params: JobParameters): Boolean {
    job?.cancel()
    return true
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }
}
