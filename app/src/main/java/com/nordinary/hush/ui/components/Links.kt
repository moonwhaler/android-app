package com.nordinary.hush.ui.components

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.nordinary.hush.R

/**
 * Returns a function that opens a URL in a Custom Tab coloured like the current theme.
 */
@Composable
fun rememberOpenUrl(): (String) -> Unit {
  val context = LocalContext.current
  val color = MaterialTheme.colorScheme.surfaceContainer.toArgb()
  return remember(context, color) {
    { url ->
      val colors = CustomTabColorSchemeParams.Builder().setToolbarColor(color).setNavigationBarColor(color).build()
      try {
        CustomTabsIntent.Builder().setDefaultColorSchemeParams(colors).build().launchUrl(context, url.toUri())
      } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.browser_app_not_found, Toast.LENGTH_LONG).show()
      }
    }
  }
}
