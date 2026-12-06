package com.nordinary.hush.ui

import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.home.HomeScreen
import com.nordinary.hush.ui.nav.HomeRoute
import com.nordinary.hush.ui.nav.LaunchRequest
import com.nordinary.hush.ui.nav.LicensesRoute
import com.nordinary.hush.ui.nav.SettingsPageRoute
import com.nordinary.hush.ui.nav.SettingsRoute
import com.nordinary.hush.ui.settings.LicensesScreen
import com.nordinary.hush.ui.settings.SettingsPageScreen
import com.nordinary.hush.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.Flow

private const val TRANSITION_MILLIS = 350

@Composable
fun HushApp(initialTab: HomeTab, launchRequests: Flow<LaunchRequest>) {
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  var tab by rememberSaveable { mutableStateOf(initialTab) }
  var focusedAlarmId by rememberSaveable { mutableStateOf<Int?>(null) }

  LaunchedEffect(launchRequests) {
    launchRequests.collect { request ->
      when (request) {
        is LaunchRequest.OpenTab -> {
          navController.popBackStack(HomeRoute, inclusive = false)
          tab = request.tab
          focusedAlarmId = request.alarmId
        }

        LaunchRequest.OpenSettings -> navController.navigate(SettingsRoute) { launchSingleTop = true }

        is LaunchRequest.Message -> snackbarHostState.showSnackbar(context.getString(request.text))
      }
    }
  }

  CompositionLocalProvider(LocalSnackbarHostState provides snackbarHostState) {
    NavHost(
      navController = navController,
      startDestination = HomeRoute,
      enterTransition = { slideIntoContainer(SlideDirection.Start, tween(TRANSITION_MILLIS)) + fadeIn() },
      exitTransition = { fadeOut(tween(TRANSITION_MILLIS)) },
      popEnterTransition = { fadeIn(tween(TRANSITION_MILLIS)) },
      popExitTransition = { slideOutOfContainer(SlideDirection.End, tween(TRANSITION_MILLIS)) + fadeOut() },
    ) {
      composable<HomeRoute> {
        HomeScreen(
          tab = tab,
          onTabChange = { tab = it },
          focusedAlarmId = focusedAlarmId,
          onOpenSettings = { navController.navigate(SettingsRoute) },
        )
      }

      composable<SettingsRoute> {
        SettingsScreen(
          onBack = navController::navigateUp,
          onOpen = { navController.navigate(SettingsPageRoute(it)) },
        )
      }

      composable<SettingsPageRoute> { entry ->
        SettingsPageScreen(
          page = entry.toRoute<SettingsPageRoute>().page,
          onBack = navController::navigateUp,
          onOpenLicenses = { navController.navigate(LicensesRoute) },
        )
      }

      composable<LicensesRoute> {
        LicensesScreen(onBack = navController::navigateUp)
      }
    }
  }
}
