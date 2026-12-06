package com.nordinary.hush.di

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import com.nordinary.hush.R
import com.nordinary.hush.activity.MainActivity
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.fragment.AlarmsFragmentArgs
import com.nordinary.hush.models.Alarm
import com.nordinary.hush.repository.AlarmRepository
import com.nordinary.hush.repository.PresetRepository
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.service.AlarmRingerService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AlarmRepositoryModule {

  @Provides
  @Singleton
  fun alarmRepository(
    @ApplicationContext context: Context,
    appDb: AppDatabase,
    presetRepository: PresetRepository,
    settingsRepository: SettingsRepository,
  ): AlarmRepository {
    val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    val piBuilder = object : AlarmRepository.PendingIntentBuilder {
      override fun buildShowIntent(alarm: Alarm): PendingIntent {
        val alarmsFragmentArgs = AlarmsFragmentArgs(alarm.id).toBundle()
        return Intent(context, MainActivity::class.java)
          .putExtra(MainActivity.EXTRA_HOME_DESTINATION, R.id.alarms)
          .putExtra(MainActivity.EXTRA_HOME_DESTINATION_ARGS, alarmsFragmentArgs)
          .let { PendingIntent.getActivity(context, alarm.id, it, piFlags) }
      }

      override fun buildTriggerIntent(alarm: Alarm): PendingIntent {
        return AlarmRingerService.buildRingIntent(context, alarm.id)
          .let { PendingIntent.getForegroundService(context, alarm.id, it, piFlags) }
      }
    }

    return AlarmRepository(
      requireNotNull(context.getSystemService()),
      presetRepository,
      settingsRepository,
      appDb,
      piBuilder,
    )
  }
}
