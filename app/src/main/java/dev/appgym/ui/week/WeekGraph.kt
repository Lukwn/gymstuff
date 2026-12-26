package dev.appgym.ui.week

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import dev.appgym.ui.nav.BackupRoute
import dev.appgym.ui.nav.SurveyRoute
import dev.appgym.ui.nav.WeekRoute
import dev.appgym.ui.nav.WeeksRoute
import dev.appgym.ui.nav.composable
import java.time.LocalDate

fun NavGraphBuilder.weekGraph(nav: NavController) {
    composable<WeekRoute> {
        WeekScreen(LocalDate.ofEpochDay(it.toRoute<WeekRoute>().start), onClose = { nav.popBackStack() })
    }
    composable<WeeksRoute> {
        WeeksScreen(onBack = { nav.popBackStack() }) { nav.navigate(WeekRoute(it.toEpochDay())) }
    }
    composable<SurveyRoute> {
        SurveyScreen(onClose = { nav.popBackStack() }, onBackup = { nav.navigate(BackupRoute) })
    }
}
