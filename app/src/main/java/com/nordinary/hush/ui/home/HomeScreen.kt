package com.nordinary.hush.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.nordinary.hush.R
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.player.MiniPlayer
import com.nordinary.hush.ui.presets.PresetsTab
import com.nordinary.hush.ui.sounds.AddSoundActions
import com.nordinary.hush.ui.sounds.SoundsTab

private enum class TabItem(
  val tab: HomeTab,
  @StringRes val label: Int,
  @DrawableRes val icon: Int,
  @DrawableRes val selectedIcon: Int,
) {
  SOUNDS(HomeTab.SOUNDS, R.string.sounds, R.drawable.sym_graphic_eq, R.drawable.sym_graphic_eq_fill),
  PRESETS(HomeTab.PRESETS, R.string.presets, R.drawable.sym_library_music, R.drawable.sym_library_music_fill),
  ALARMS(HomeTab.ALARMS, R.string.alarms, R.drawable.sym_alarm, R.drawable.sym_alarm_fill),
}

@Composable
fun HomeScreen(
  tab: HomeTab,
  onTabChange: (HomeTab) -> Unit,
  focusedAlarmId: Int?,
  addSoundActions: AddSoundActions,
  onOpenSettings: () -> Unit,
  viewModel: HomeViewModel = hiltViewModel(),
) {
  LaunchedEffect(tab) { viewModel.onTabShown(tab) }
  NavigationSuiteScaffold(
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
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(stringResource(TabItem.entries.first { it.tab == tab }.label)) },
          actions = {
            IconButton(onClick = onOpenSettings) {
              Icon(painterResource(R.drawable.sym_settings), contentDescription = stringResource(R.string.settings))
            }
          },
        )
      },
      snackbarHost = { SnackbarHost(LocalSnackbarHostState.current) },
      bottomBar = { MiniPlayer(Modifier.background(MaterialTheme.colorScheme.surface)) },
    ) { padding ->
      when (tab) {
        HomeTab.SOUNDS -> SoundsTab(addSoundActions, contentPadding = padding)
        HomeTab.PRESETS -> PresetsTab(contentPadding = padding)
        HomeTab.ALARMS -> Box(Modifier.fillMaxSize())
      }
    }
  }
}
