package com.nordinary.hush.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.editor.EditorScreen
import com.nordinary.hush.ui.editor.importRoute
import com.nordinary.hush.ui.freesound.FreesoundScreen
import com.nordinary.hush.ui.home.HomeScreen
import com.nordinary.hush.ui.nav.EditorRoute
import com.nordinary.hush.ui.nav.FreesoundRoute
import com.nordinary.hush.ui.nav.HomeRoute
import com.nordinary.hush.ui.nav.LaunchRequest
import com.nordinary.hush.ui.nav.LicensesRoute
import com.nordinary.hush.ui.nav.PacksRoute
import com.nordinary.hush.ui.nav.RecorderRoute
import com.nordinary.hush.ui.nav.SettingsPageRoute
import com.nordinary.hush.ui.nav.SettingsRoute
import com.nordinary.hush.ui.packs.PacksScreen
import com.nordinary.hush.ui.recorder.RecorderScreen
import com.nordinary.hush.ui.settings.LicensesScreen
import com.nordinary.hush.ui.settings.SettingsPage
import com.nordinary.hush.ui.settings.SettingsPageScreen
import com.nordinary.hush.ui.settings.SettingsScreen
import com.nordinary.hush.ui.sounds.SoundActions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
fun HushApp(initialTab: HomeTab, launchRequests: Flow<LaunchRequest>) {
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val resources = LocalResources.current
  var tab by rememberSaveable { mutableStateOf(initialTab) }
  var focusedAlarmId by rememberSaveable { mutableStateOf<Int?>(null) }
  val scope = rememberCoroutineScope()
  val soundActions = remember(navController) {
    SoundActions(
      browsePacks = { navController.navigate(PacksRoute) },
      searchFreesound = { navController.navigate(FreesoundRoute) },
      record = { navController.navigate(RecorderRoute) },
      import = { navController.navigate(importRoute(context, it)) },
      edit = { navController.navigate(it) },
    )
  }

  LaunchedEffect(launchRequests) {
    launchRequests.collect { request ->
      when (request) {
        is LaunchRequest.OpenTab -> {
          navController.popBackStack(HomeRoute, inclusive = false)
          tab = request.tab
          focusedAlarmId = request.alarmId
        }

        LaunchRequest.OpenSettings -> navController.navigate(SettingsRoute) { launchSingleTop = true }

        is LaunchRequest.Message -> snackbarHostState.showSnackbar(resources.getString(request.text))
      }
    }
  }

  val axis = SharedAxisX(with(LocalDensity.current) { SharedAxisX.SLIDE.roundToPx() })
  CompositionLocalProvider(LocalSnackbarHostState provides snackbarHostState) {
    NavHost(
      navController = navController,
      startDestination = HomeRoute,
      enterTransition = { axis.enter(this, SlideDirection.Start) },
      exitTransition = { axis.exit(this, SlideDirection.Start) },
      popEnterTransition = { axis.enter(this, SlideDirection.End) },
      popExitTransition = { axis.exit(this, SlideDirection.End) },
    ) {
      composable<HomeRoute> {
        HomeScreen(
          tab = tab,
          onTabChange = { tab = it },
          focusedAlarmId = focusedAlarmId,
          soundActions = soundActions,
          onOpenSettings = { navController.navigate(SettingsRoute) },
        )
      }

      composable<PacksRoute> {
        PacksScreen(onBack = navController::navigateUp)
      }

      composable<FreesoundRoute> {
        FreesoundScreen(
          onBack = navController::navigateUp,
          onOpenSettings = { navController.navigate(SettingsPageRoute(SettingsPage.FREESOUND)) },
          onOpenEditor = { navController.navigate(it) },
        )
      }

      composable<RecorderRoute> {
        RecorderScreen(
          onBack = navController::navigateUp,
          onRecorded = { sessionId ->
            navController.navigate(EditorRoute(sessionId, UserSoundDto.Kind.RECORDING)) {
              popUpTo<RecorderRoute> { inclusive = true }
            }
          },
        )
      }

      composable<EditorRoute> {
        EditorScreen(
          onBack = navController::navigateUp,
          onSaved = {
            navController.popBackStack(HomeRoute, inclusive = false)
            scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.user_sound_saved)) }
          },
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
          onOpen = { navController.navigate(SettingsPageRoute(it)) },
          onOpenLicenses = { navController.navigate(LicensesRoute) },
        )
      }

      composable<LicensesRoute> {
        LicensesScreen(onBack = navController::navigateUp)
      }
    }
  }
}

/**
 * The Material shared axis X transition between screens: both screens move [slidePx] towards the navigation
 * direction while the outgoing screen fades out and the incoming one fades in after it.
 */
private class SharedAxisX(private val slidePx: Int) {

  fun enter(scope: AnimatedContentTransitionScope<NavBackStackEntry>, towards: SlideDirection): EnterTransition =
    scope.slideIntoContainer(towards, tween(DURATION_MILLIS, easing = EMPHASIZED)) { slidePx } +
      fadeIn(tween(DURATION_MILLIS - FADE_OUT_MILLIS, delayMillis = FADE_OUT_MILLIS, easing = EMPHASIZED))

  fun exit(scope: AnimatedContentTransitionScope<NavBackStackEntry>, towards: SlideDirection): ExitTransition =
    scope.slideOutOfContainer(towards, tween(DURATION_MILLIS, easing = EMPHASIZED)) { slidePx } +
      fadeOut(tween(FADE_OUT_MILLIS))

  companion object {
    val SLIDE = 30.dp
    const val DURATION_MILLIS = 300
    const val FADE_OUT_MILLIS = 90
    val EMPHASIZED = CubicBezierEasing(0.2F, 0F, 0F, 1F)
  }
}
