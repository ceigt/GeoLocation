package io.github.ceigt.geolocation.manager.ui.navigation

sealed class Screen(val route: String) {
    object Disclaimer : Screen("disclaimer")
    object Map : Screen("map")
    object Permissions : Screen("permissions")
}
