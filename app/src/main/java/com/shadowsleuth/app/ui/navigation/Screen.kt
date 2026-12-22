package com.shadowsleuth.app.ui.navigation

sealed class Screen(val route: String) {
    data object Library : Screen("library")
    data object Results : Screen("results")
    data object Search : Screen("search")
    data object Settings : Screen("settings")
    data object Preview : Screen("preview/{imageId}") {
        fun createRoute(imageId: String) = "preview/$imageId"
    }
}
