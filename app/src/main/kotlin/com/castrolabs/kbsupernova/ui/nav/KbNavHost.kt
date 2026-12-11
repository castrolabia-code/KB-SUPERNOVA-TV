package com.castrolabs.kbsupernova.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.castrolabs.kbsupernova.ui.favorites.FavoritesScreen
import com.castrolabs.kbsupernova.ui.grid.GridScreen
import com.castrolabs.kbsupernova.ui.home.HomeScreen
import com.castrolabs.kbsupernova.ui.intro.IntroScreen
import com.castrolabs.kbsupernova.ui.lists.ListsScreen
import com.castrolabs.kbsupernova.ui.player.PlayerScreen
import com.castrolabs.kbsupernova.ui.settings.SettingsScreen
import com.castrolabs.kbsupernova.ui.theme.KbColors
import java.net.URLDecoder
import java.net.URLEncoder

object Routes {
    const val INTRO = "intro"
    const val HOME = "home"
    const val GRID = "grid?section={section}"
    const val PLAYER = "player/{key}"
    const val SETTINGS = "settings"
    const val FAVORITES = "favorites"
    const val LISTS = "lists"

    fun grid(section: String = "all") = "grid?section=$section"
    fun player(key: String) = "player/" + URLEncoder.encode(key, "UTF-8")
}

@Composable
fun KbNavHost() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = Routes.INTRO, modifier = Modifier.fillMaxSize().background(KbColors.Background).safeDrawingPadding()) {
        composable(Routes.INTRO) {
            IntroScreen(onFinished = {
                nav.navigate(Routes.HOME) { popUpTo(Routes.INTRO) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            HomeScreen(
                onPlay = { nav.navigate(Routes.player(it)) },
                onOpenGrid = { nav.navigate(Routes.grid(it)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenFavorites = { nav.navigate(Routes.FAVORITES) },
                onOpenLists = { nav.navigate(Routes.LISTS) },
            )
        }
        composable(Routes.GRID, arguments = listOf(navArgument("section") { type = NavType.StringType; defaultValue = "all" })) {
            GridScreen(
                initialSection = it.arguments?.getString("section") ?: "all",
                onPlay = { key -> nav.navigate(Routes.player(key)) },
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.PLAYER, arguments = listOf(navArgument("key") { type = NavType.StringType })) {
            val key = URLDecoder.decode(it.arguments?.getString("key").orEmpty(), "UTF-8")
            PlayerScreen(initialKey = key, onExit = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() }, onOpenLists = { nav.navigate(Routes.LISTS) })
        }
        composable(Routes.LISTS) {
            ListsScreen(onBack = { nav.popBackStack() }, onOpenList = { nav.navigate(Routes.grid("list:$it")) })
        }
        composable(Routes.FAVORITES) {
            FavoritesScreen(onBack = { nav.popBackStack() }, onPlay = { nav.navigate(Routes.player(it)) })
        }
    }
}
