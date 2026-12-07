package com.nordinary.hush

import android.app.Application
import android.content.Intent
import com.nordinary.hush.receiver.AlarmInitReceiver
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class HushApplication : Application() {

  override fun onCreate() {
    super.onCreate()
    Intent(this, AlarmInitReceiver::class.java)
      .setAction(AlarmInitReceiver.ACTION_INIT)
      .also { sendBroadcast(it) }
  }
}
