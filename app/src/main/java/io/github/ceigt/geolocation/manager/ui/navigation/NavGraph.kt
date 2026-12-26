package io.github.ceigt.geolocation.manager.ui.navigation

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import io.github.ceigt.geolocation.data.repository.PreferencesRepository
import io.github.ceigt.geolocation.manager.ui.disclaimer.DisclaimerScreen
import io.github.ceigt.geolocation.manager.ui.map.MapScreen
import io.github.ceigt.geolocation.manager.ui.map.MapViewModel
import io.github.ceigt.geolocation.manager.ui.permissions.PermissionsScreen

@Composable
fun AppNavGraph(
    navController: NavHostController,
) {
    val mapViewModel: MapViewModel = viewModel()
    val context = LocalContext.current
    val preferencesRepository = remember {
        PreferencesRepository(context.applicationContext)
    }
    val hasAcceptedDisclaimer = remember {
        preferencesRepository.hasAcceptedDisclaimer()
    }
    val firstContentRoute = Screen.Permissions.route
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

    BackHandler(enabled = currentRoute == Screen.Map.route) {
        (context as? Activity)?.finish()
    }

    NavHost(
        modifier = Modifier.fillMaxSize(),
        navController = navController,
        startDestination = if (hasAcceptedDisclaimer) firstContentRoute else Screen.Disclaimer.route,
        enterTransition = { fadeIn(animationSpec = tween(180)) },
        exitTransition = { fadeOut(animationSpec = tween(90)) }
    ) {
        composable(route = Screen.Disclaimer.route) {
            DisclaimerScreen(
                navController = navController,
                preferencesRepository = preferencesRepository,
                nextRoute = firstContentRoute
            )
        }
        composable(route = Screen.Permissions.route) {
            PermissionsScreen(navController = navController)
        }
        composable(route = Screen.Map.route) {
            MapScreen(mapViewModel = mapViewModel)
        }
    }
}
