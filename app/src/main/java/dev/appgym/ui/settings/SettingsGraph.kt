package dev.appgym.ui.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import dev.appgym.ui.nav.BackupRoute
import dev.appgym.ui.nav.DriveRoute
import dev.appgym.ui.nav.ExportRoute
import dev.appgym.ui.nav.MoreRoute
import dev.appgym.ui.nav.SettingsRoute
import dev.appgym.ui.nav.UpdateRoute
import dev.appgym.ui.nav.composable

fun NavGraphBuilder.settingsGraph(nav: NavController) {
    composable<MoreRoute> { MoreScreen(nav) }
    composable<SettingsRoute> { SettingsScreen(onBack = { nav.popBackStack() }) }
    composable<BackupRoute> {
        BackupScreen(
            onBack = { nav.popBackStack() },
            onExport = { nav.navigate(ExportRoute(it)) },
            onDrive = { nav.navigate(DriveRoute) },
        )
    }
    composable<DriveRoute> { DriveScreen(onBack = { nav.popBackStack() }) }
    composable<UpdateRoute> { UpdateScreen(onBack = { nav.popBackStack() }) }
    composable<ExportRoute> { ExportScreen(it.toRoute<ExportRoute>().ai, onBack = { nav.popBackStack() }) }
}
