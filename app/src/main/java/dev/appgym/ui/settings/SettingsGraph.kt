package dev.appgym.ui.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.appgym.ui.nav.BackupRoute
import dev.appgym.ui.nav.MoreRoute
import dev.appgym.ui.nav.SettingsRoute

fun NavGraphBuilder.settingsGraph(nav: NavController) {
    composable<MoreRoute> { MoreScreen(nav) }
    composable<SettingsRoute> { SettingsScreen(onBack = { nav.popBackStack() }) }
    composable<BackupRoute> { BackupScreen(onBack = { nav.popBackStack() }) }
}
