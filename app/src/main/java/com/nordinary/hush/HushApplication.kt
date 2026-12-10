package com.nordinary.hush

import android.app.Application
import android.content.Intent
import com.nordinary.hush.backup.AutoBackup
import com.nordinary.hush.receiver.AlarmInitReceiver
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class HushApplication : Application() {

  @Inject
  lateinit var autoBackup: AutoBackup

  override fun onCreate() {
    super.onCreate()
    Intent(this, AlarmInitReceiver::class.java)
      .setAction(AlarmInitReceiver.ACTION_INIT)
      .also { sendBroadcast(it) }

    autoBackup.ensureScheduled()
  }
}
