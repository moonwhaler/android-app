package com.nordinary.hush.ui.nav

import androidx.annotation.StringRes
import com.nordinary.hush.repository.SettingsRepository.HomeTab

/**
 * What an intent asks the main screen to show.
 */
sealed interface LaunchRequest {
  data class OpenTab(val tab: HomeTab, val alarmId: Int? = null) : LaunchRequest

  data object OpenSettings : LaunchRequest

  data class Message(@StringRes val text: Int) : LaunchRequest
}
