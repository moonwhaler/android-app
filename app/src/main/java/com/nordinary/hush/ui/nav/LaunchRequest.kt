package com.nordinary.hush.ui.nav

import androidx.annotation.StringRes
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.ui.settings.SettingsPage

/**
 * What an intent asks the main screen to show.
 */
sealed interface LaunchRequest {
  data class OpenTab(val tab: HomeTab, val alarmId: Int? = null) : LaunchRequest

  data object OpenSettings : LaunchRequest

  data class OpenSettingsPage(val page: SettingsPage) : LaunchRequest

  data class Message(@StringRes val text: Int) : LaunchRequest
}
