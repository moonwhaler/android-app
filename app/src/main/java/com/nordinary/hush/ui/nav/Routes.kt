package com.nordinary.hush.ui.nav

import com.nordinary.hush.ui.settings.SettingsPage
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object SettingsRoute

@Serializable
data class SettingsPageRoute(val page: SettingsPage)

@Serializable
data object LicensesRoute
