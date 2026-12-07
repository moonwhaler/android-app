package com.nordinary.hush.ui.alarms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nordinary.hush.models.Alarm
import com.nordinary.hush.models.Preset
import com.nordinary.hush.repository.AlarmRepository
import com.nordinary.hush.repository.PresetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlarmsViewModel @Inject constructor(
  private val alarmRepository: AlarmRepository,
  presetRepository: PresetRepository,
  private val savedState: SavedStateHandle,
) : ViewModel() {

  /**
   * The alarms ordered by time of day, or null until they load.
   */
  val alarms: StateFlow<List<Alarm>?> = alarmRepository.listFlow()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

  val presets: StateFlow<List<Preset>> = presetRepository.listFlow()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val expandedAlarmId: StateFlow<Int?> = savedState.getStateFlow(KEY_EXPANDED_ALARM_ID, null)

  fun setExpanded(alarmId: Int?) {
    savedState[KEY_EXPANDED_ALARM_ID] = alarmId
  }

  fun canScheduleAlarms(): Boolean = alarmRepository.canScheduleAlarms()

  fun create(minuteOfDay: Int) = viewModelScope.launch {
    val alarm = Alarm(
      id = 0,
      label = null,
      isEnabled = canScheduleAlarms(),
      minuteOfDay = minuteOfDay,
      weeklySchedule = 0,
      preset = null,
      vibrate = true,
    )

    setExpanded(alarmRepository.save(alarm))
  }

  fun save(alarm: Alarm) = viewModelScope.launch { alarmRepository.save(alarm) }

  fun delete(alarm: Alarm) = viewModelScope.launch {
    if (expandedAlarmId.value == alarm.id) setExpanded(null)
    alarmRepository.delete(alarm)
  }

  private companion object {
    const val STOP_TIMEOUT_MILLIS = 5000L
    const val KEY_EXPANDED_ALARM_ID = "expandedAlarmId"
  }
}
