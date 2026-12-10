package com.nordinary.hush.repository

import android.app.AlarmManager
import android.app.AlarmManager.AlarmClockInfo
import android.app.PendingIntent
import android.os.Build
import androidx.room.withTransaction
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.models.Alarm
import com.nordinary.hush.models.toDomainEntity
import com.nordinary.hush.models.toRoomDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class AlarmRepository(
  private val alarmManager: AlarmManager,
  private val presetRepository: PresetRepository,
  private val settingsRepository: SettingsRepository,
  private val appDb: AppDatabase,
  private val pendingIntentBuilder: PendingIntentBuilder,
) {

  suspend fun save(alarm: Alarm): Int {
    val alarmId = appDb.alarms().save(alarm.toRoomDto())
    val saved = alarm.copy(id = alarmId.toInt())
    alarmManager.cancel(saved)
    if (saved.isEnabled) {
      alarmManager.setAlarmClock(saved)
    }

    return saved.id
  }

  suspend fun delete(alarm: Alarm) {
    alarmManager.cancel(alarm)
    appDb.alarms().deleteById(alarm.id)
  }

  suspend fun get(alarmId: Int): Alarm? {
    val alarmDto = appDb.alarms().getById(alarmId)
    val preset = alarmDto?.presetId?.let { presetRepository.get(it) }
    return alarmDto?.toDomainEntity(preset)
  }

  /**
   * @return a [Flow] of all alarms ordered by their time of day, with their presets.
   */
  fun listFlow(): Flow<List<Alarm>> {
    return combine(appDb.alarms().listFlow(), presetRepository.listFlow()) { alarms, presets ->
      val presetsById = presets.associateBy { it.id }
      alarms.map { it.toDomainEntity(it.presetId?.let(presetsById::get)) }
    }
  }

  fun canScheduleAlarms(): Boolean = alarmManager.canScheduleExactAlarms()

  suspend fun reportTrigger(alarmId: Int, isSnoozed: Boolean) {
    val alarm = get(alarmId) ?: return
    if (alarm.weeklySchedule == 0) {
      appDb.alarms().save(alarm.copy(isEnabled = false).toRoomDto())
    }

    alarmManager.cancel(alarm)
    if (isSnoozed) {
      val snoozeMillis = settingsRepository.getAlarmSnoozeDuration().inWholeMilliseconds
      alarmManager.setAlarmClock(alarm, System.currentTimeMillis() + snoozeMillis)
    } else if (alarm.weeklySchedule != 0) {
      alarmManager.setAlarmClock(alarm)
    }
  }

  suspend fun rescheduleAll() {
    appDb.alarms()
      .listEnabled()
      .map { it.toDomainEntity(null) } // preset association is not needed here
      .forEach { alarm ->
        alarmManager.cancel(alarm)
        alarmManager.setAlarmClock(alarm)
      }
  }

  /**
   * Cancels the scheduled triggers of all alarms without changing them.
   */
  suspend fun cancelAll() {
    appDb.alarms().list().forEach { alarmManager.cancel(it.toDomainEntity(null)) }
  }

  suspend fun disableAll() {
    appDb.withTransaction {
      appDb.alarms()
        .listEnabled()
        .forEach { alarmDto ->
          alarmManager.cancel(alarmDto.toDomainEntity(null)) // preset association is not needed here
          appDb.alarms().save(alarmDto.copy(isEnabled = false))
        }
    }
  }

  private fun AlarmManager.setAlarmClock(alarm: Alarm) {
    setAlarmClock(alarm, alarm.getTriggerTimeMillis())
  }

  private fun AlarmManager.setAlarmClock(alarm: Alarm, triggerTimeMillis: Long) {
    AlarmClockInfo(triggerTimeMillis, pendingIntentBuilder.buildShowIntent(alarm))
      .also { setAlarmClock(it, pendingIntentBuilder.buildTriggerIntent(alarm)) }
  }

  private fun AlarmManager.cancel(alarm: Alarm) {
    cancel(pendingIntentBuilder.buildTriggerIntent(alarm))
  }

  interface PendingIntentBuilder {
    fun buildShowIntent(alarm: Alarm): PendingIntent
    fun buildTriggerIntent(alarm: Alarm): PendingIntent
  }
}
