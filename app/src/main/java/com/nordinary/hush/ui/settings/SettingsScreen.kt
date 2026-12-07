package com.nordinary.hush.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nordinary.hush.BuildConfig
import com.nordinary.hush.R
import com.nordinary.hush.ui.components.ActionRow
import com.nordinary.hush.ui.components.DetailScaffold
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.components.RowGroup
import com.nordinary.hush.ui.theme.ColorSource
import com.nordinary.hush.ui.theme.ThemeMode
import kotlinx.serialization.Serializable

/**
 * A settings page, listed on the [parent] page or, without one, on the settings hub.
 */
@Keep
@Serializable
enum class SettingsPage(@StringRes val title: Int, @DrawableRes val icon: Int, val parent: SettingsPage? = null) {
  APPEARANCE(R.string.appearance, R.drawable.sym_palette),
  PLAYBACK(R.string.playback, R.drawable.sym_tune),
  PRESETS(R.string.presets, R.drawable.sym_library_music),
  ONLINE(R.string.online_sources, R.drawable.sym_cloud),
  ALARMS(R.string.alarms, R.drawable.sym_alarm),
  ABOUT(R.string.about, R.drawable.sym_info),
  FREESOUND(R.string.freesound, R.drawable.sym_travel_explore, parent = ONLINE),
  ;

  val children: List<SettingsPage> get() = entries.filter { it.parent == this }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpen: (SettingsPage) -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
  val summaries = pageSummaries(viewModel)

  DetailScaffold(title = stringResource(R.string.settings), onBack = onBack) { padding ->
    LazyColumn(contentPadding = padding) {
      item {
        RowGroup {
          SettingsPage.entries.filter { it.parent == null && it != SettingsPage.ABOUT }.forEach { page ->
            row { HubRow(page, summaries[page], onOpen) }
          }
        }
      }

      item {
        Spacer(Modifier.height(16.dp))
        RowGroup { row { HubRow(SettingsPage.ABOUT, summaries[SettingsPage.ABOUT], onOpen) } }
        Spacer(Modifier.height(24.dp))
      }
    }
  }
}

/**
 * The summary of each page's current values, shown under its title where the page is listed.
 */
@Composable
internal fun pageSummaries(viewModel: SettingsViewModel): Map<SettingsPage, String?> {
  val appearance by viewModel.appearance.collectAsStateWithLifecycle()
  val playback by viewModel.playback.collectAsStateWithLifecycle()
  val alarms by viewModel.alarms.collectAsStateWithLifecycle()
  val freesoundKey by viewModel.freesoundApiKey.collectAsStateWithLifecycle()

  return mapOf(
    SettingsPage.APPEARANCE to stringResource(
      R.string.summary_pair,
      stringResource(appearance.mode.label),
      when (val source = appearance.colorSource) {
        ColorSource.Wallpaper -> stringResource(R.string.color_source_wallpaper)
        is ColorSource.Palette -> stringResource(source.palette.label)
        is ColorSource.Custom -> stringResource(R.string.color_source_custom)
      },
    ),
    SettingsPage.PLAYBACK to playback?.let {
      stringResource(
        R.string.summary_pair,
        stringResource(R.string.fade_in_summary, it.fadeInSeconds),
        stringResource(R.string.fade_out_summary, it.fadeOutSeconds),
      )
    },
    SettingsPage.PRESETS to stringResource(R.string.presets_settings_summary),
    SettingsPage.ONLINE to SettingsPage.ONLINE.children.map { stringResource(it.title) }.joinToString(),
    SettingsPage.FREESOUND to stringResource(
      if (freesoundKey == null) R.string.freesound_api_key_not_set else R.string.freesound_api_key_set,
    ),
    SettingsPage.ALARMS to alarms?.let {
      stringResource(
        R.string.summary_pair,
        stringResource(R.string.snooze_summary, it.snoozeMinutes),
        stringResource(R.string.ring_up_to_summary, it.ringerMaxMinutes),
      )
    },
    SettingsPage.ABOUT to stringResource(R.string.version_summary, BuildConfig.VERSION_NAME),
  )
}

@Composable
internal fun HubRow(page: SettingsPage, summary: String?, onOpen: (SettingsPage) -> Unit) {
  ActionRow(
    title = stringResource(page.title),
    summary = summary,
    onClick = { onOpen(page) },
    trailing = {
      Icon(
        painterResource(R.drawable.sym_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    modifier = Modifier.padding(vertical = 4.dp),
    leading = {
      Box(
        Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painterResource(page.icon),
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(22.dp),
        )
      }
    },
  )
}

@Composable
fun SettingsPageScreen(
  page: SettingsPage,
  onBack: () -> Unit,
  onOpen: (SettingsPage) -> Unit,
  onOpenLicenses: () -> Unit,
  viewModel: SettingsViewModel = hiltViewModel(),
) {
  val snackbar = LocalSnackbarHostState.current
  val resources = LocalResources.current
  LaunchedEffect(viewModel) {
    viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) }
  }

  DetailScaffold(title = stringResource(page.title), onBack = onBack) { padding ->
    LazyColumn(contentPadding = padding) {
      item {
        when (page) {
          SettingsPage.APPEARANCE -> AppearancePage(viewModel)
          SettingsPage.PLAYBACK -> PlaybackPage(viewModel)
          SettingsPage.PRESETS -> PresetsPage(viewModel)
          SettingsPage.ONLINE -> OnlineSourcesPage(viewModel, onOpen)
          SettingsPage.FREESOUND -> FreesoundPage(viewModel)
          SettingsPage.ALARMS -> AlarmsPage(viewModel)
          SettingsPage.ABOUT -> AboutPage(viewModel, onOpenLicenses)
        }

        Spacer(Modifier.height(24.dp))
      }
    }
  }
}

val ThemeMode.label: Int
  get() = when (this) {
    ThemeMode.SYSTEM -> R.string.app_theme_system_default
    ThemeMode.LIGHT -> R.string.app_theme_light
    ThemeMode.DARK -> R.string.app_theme_dark
  }
