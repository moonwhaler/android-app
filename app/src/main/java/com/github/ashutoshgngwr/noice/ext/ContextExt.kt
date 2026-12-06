package com.github.ashutoshgngwr.noice.ext

import android.app.Service
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.widget.Toast
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.github.ashutoshgngwr.noice.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/**
 * An extension to resolve colour attribute values as declared by the current Context theme.
 */
@ColorInt
fun Context.resolveColorAttributeValue(@AttrRes resId: Int): Int {
  return TypedValue()
    .also { theme.resolveAttribute(resId, it, true) }
    .data
}

/**
 * Launches a [CustomTabsIntent] with default application theme ([R.style.Theme_App]) for the given
 * [uri].
 */
fun Context.startCustomTab(uri: String) {
  val tbColor = resolveColorAttributeValue(com.google.android.material.R.attr.colorSurfaceContainer)
  val colorParams = CustomTabColorSchemeParams.Builder()
    .setToolbarColor(tbColor)
    .setNavigationBarColor(tbColor)
    .build()

  val customTabsIntent = CustomTabsIntent.Builder()
    .setDefaultColorSchemeParams(colorParams)
    .build()

  try {
    customTabsIntent.launchUrl(this, Uri.parse(uri))
  } catch (e: ActivityNotFoundException) {
    Toast
      .makeText(this, R.string.browser_app_not_found, Toast.LENGTH_LONG)
      .show()
  }
}

/**
 * Launches a [CustomTabsIntent] with default application theme ([R.style.Theme_App]) for the given
 * [uri string resource][uriStringRes].
 */
fun Context.startCustomTab(@StringRes uriStringRes: Int) {
  startCustomTab(getString(uriStringRes))
}

/**
 * Starts an activity with [Intent] action [Settings.ACTION_APPLICATION_DETAILS_SETTINGS] for the
 * current context's package name.
 */
fun Context.startAppDetailsSettingsActivity() {
  try {
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
      .setData(Uri.fromParts("package", packageName, null))
      .also { startActivity(it) }
  } catch (e: ActivityNotFoundException) {
    Log.w(this::class.simpleName, "startAppDetailsSettingsActivity: failed to start activity", e)
  }
}

fun Context.hasSelfPermission(permission: String): Boolean {
  return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}

/**
 * Creates a callback flow that binds to the given [ServiceType] and collects the [Flow] returned by
 * the given [block] on a separate coroutine within its scope. It then emits all the collected
 * values on the returned flow. Its purpose is to provide [Flow]s from [BinderType] to its callers.
 */
inline fun <reified ServiceType : Service, reified BinderType : IBinder, ReturnType> Context.bindServiceCallbackFlow(
  crossinline block: (BinderType) -> Flow<ReturnType>,
): Flow<ReturnType> = callbackFlow {
  var collectionJob: Job? = null
  val connection = object : ServiceConnection {
    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
      collectionJob = launch {
        BinderType::class.java.cast(service)
          ?.let { block.invoke(it) }
          ?.collect(this@callbackFlow::trySend)
      }
    }

    override fun onServiceDisconnected(name: ComponentName?) {
      collectionJob?.cancel()
      collectionJob = null
    }
  }

  Intent(this@bindServiceCallbackFlow, ServiceType::class.java)
    .also { bindService(it, connection, Context.BIND_AUTO_CREATE) }

  awaitClose {
    unbindService(connection)
    collectionJob?.cancel()
  }
}
