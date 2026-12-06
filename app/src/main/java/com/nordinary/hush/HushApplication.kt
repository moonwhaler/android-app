package com.nordinary.hush

import android.app.Application
import android.content.Intent
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.nordinary.hush.receiver.AlarmInitReceiver
import com.nordinary.hush.repository.SettingsRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class HushApplication : Application() {

  @set:Inject
  internal lateinit var settingsRepository: SettingsRepository

  override fun onCreate() {
    super.onCreate()
    DynamicColorsOptions.Builder()
      .setPrecondition { _, _ -> settingsRepository.shouldUseMaterialYouColors() }
      .build()
      .also { DynamicColors.applyToActivitiesIfAvailable(this, it) }

    Intent(this, AlarmInitReceiver::class.java)
      .setAction(AlarmInitReceiver.ACTION_INIT)
      .also { sendBroadcast(it) }
  }
}
