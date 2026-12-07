package com.nordinary.hush.ui.settings

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nordinary.hush.R
import com.nordinary.hush.ui.components.ChoiceRow
import java.util.Locale

/**
 * The app's language: the system's, or one of the languages in `locales_config.xml`, each named in
 * itself. Android recreates the activity when it changes.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun LanguageRow() {
  val localeManager = LocalContext.current.getSystemService(LocaleManager::class.java)
  var selected by remember { mutableStateOf(localeManager.applicationLocales.get(0)?.language.orEmpty()) }
  ChoiceRow(
    title = stringResource(R.string.app_language),
    options = LANGUAGES,
    selected = selected.takeIf { it in LANGUAGES }.orEmpty(),
    label = { tag ->
      if (tag.isEmpty()) {
        stringResource(R.string.language_system)
      } else {
        Locale.forLanguageTag(tag).let { it.getDisplayName(it).replaceFirstChar { c -> c.titlecase(it) } }
      }
    },
    onSelect = { tag ->
      selected = tag
      localeManager.applicationLocales = LocaleList.forLanguageTags(tag)
    },
  )
}

private val LANGUAGES = listOf("", "en", "de")
