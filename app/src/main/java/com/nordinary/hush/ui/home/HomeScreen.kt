package com.nordinary.hush.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_EXPANDED_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND
import com.nordinary.hush.R
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.ui.alarms.AlarmsTab
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.player.MiniPlayer
import com.nordinary.hush.ui.player.PlayerPanel
import com.nordinary.hush.ui.presets.PresetsTab
import com.nordinary.hush.ui.sounds.SoundActions
import com.nordinary.hush.ui.sounds.SoundsTab

private enum class TabItem(
  val tab: HomeTab,
  @StringRes val label: Int,
  @DrawableRes val icon: Int,
  @DrawableRes val selectedIcon: Int,
  val hasFab: Boolean,
) {
  SOUNDS(HomeTab.SOUNDS, R.string.sounds, R.drawable.sym_graphic_eq, R.drawable.sym_graphic_eq_fill, hasFab = true),
  PRESETS(
    HomeTab.PRESETS,
    R.string.presets,
    R.drawable.sym_library_music,
    R.drawable.sym_library_music_fill,
    hasFab = false,
  ),
  ALARMS(HomeTab.ALARMS, R.string.alarms, R.drawable.sym_alarm, R.drawable.sym_alarm_fill, hasFab = true),
}

@Composable
fun HomeScreen(
  tab: HomeTab,
  onTabChange: (HomeTab) -> Unit,
  focusedAlarmId: Int?,
  soundActions: SoundActions,
  onOpenSettings: () -> Unit,
  viewModel: HomeViewModel = hiltViewModel(),
) {
  LaunchedEffect(tab) { viewModel.onTabShown(tab) }
  val current = TabItem.entries.first { it.tab == tab }
  val adaptiveInfo = currentWindowAdaptiveInfoV2()
  val wide = adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_DP_EXPANDED_LOWER_BOUND)
  val navigationType = if (adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND)) {
    NavigationSuiteType.NavigationRail
  } else {
    NavigationSuiteScaffoldDefaults.navigationSuiteType(adaptiveInfo)
  }
  NavigationSuiteScaffold(
    layoutType = navigationType,
    navigationSuiteItems = {
      TabItem.entries.forEach { item ->
        val selected = item.tab == tab
        item(
          selected = selected,
          onClick = { onTabChange(item.tab) },
          icon = { Icon(painterResource(if (selected) item.selectedIcon else item.icon), contentDescription = null) },
          label = { Text(stringResource(item.label)) },
        )
      }
    },
  ) {
    Row {
      Scaffold(
        modifier = Modifier.weight(1F),
        topBar = {
          TopAppBar(
            title = { Text(stringResource(current.label)) },
            actions = {
              IconButton(onClick = onOpenSettings) {
                Icon(painterResource(R.drawable.sym_settings), contentDescription = stringResource(R.string.settings))
              }
            },
          )
        },
        snackbarHost = {
          SnackbarHost(
            LocalSnackbarHostState.current,
            Modifier.padding(bottom = if (current.hasFab) FAB_CLEARANCE else 0.dp),
          )
        },
        bottomBar = {
          if (!wide) MiniPlayer(Modifier.background(MaterialTheme.colorScheme.surface))
        },
      ) { padding ->
        when (tab) {
          HomeTab.SOUNDS -> SoundsTab(soundActions, contentPadding = padding)
          HomeTab.PRESETS -> PresetsTab(contentPadding = padding)
          HomeTab.ALARMS -> AlarmsTab(focusedAlarmId, contentPadding = padding)
        }
      }

      if (wide) PlayerPanel()
    }
  }
}

/**
 * The height of a tab's floating action button and its margin, so snackbars show above the button.
 */
private val FAB_CLEARANCE = 72.dp
