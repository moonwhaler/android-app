package com.nordinary.hush.testing

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.activity.MainActivity
import com.nordinary.hush.ext.defaultPreferences
import com.nordinary.hush.repository.SettingsRepository.HomeTab

private val context: Context get() = ApplicationProvider.getApplicationContext()

fun string(@StringRes resId: Int, vararg args: Any): String = context.getString(resId, *args)

fun launchHome(tab: HomeTab): ActivityScenario<MainActivity> {
  return ActivityScenario.launch(MainActivity.intent(context, tab))
}

fun clearSettings() {
  context.defaultPreferences().edit(commit = true) { clear() }
}
