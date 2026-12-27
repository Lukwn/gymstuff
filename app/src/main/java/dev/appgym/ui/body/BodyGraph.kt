package dev.appgym.ui.body

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import dev.appgym.domain.MeasureType
import dev.appgym.domain.enumOrNull
import dev.appgym.ui.nav.GoalsRoute
import dev.appgym.ui.nav.MeasureRoute
import dev.appgym.ui.nav.MeasuresRoute
import dev.appgym.ui.nav.NoteRoute
import dev.appgym.ui.nav.NotesRoute
import dev.appgym.ui.nav.PhotosRoute
import dev.appgym.ui.nav.composable

fun NavGraphBuilder.bodyGraph(nav: NavController) {
    composable<MeasuresRoute> { MeasuresScreen(nav) }
    composable<MeasureRoute> {
        MeasureScreen(nav, enumOrNull<MeasureType>(it.toRoute<MeasureRoute>().type) ?: MeasureType.BODY_WEIGHT)
    }
    composable<PhotosRoute> {
        val route = it.toRoute<PhotosRoute>()
        PhotosScreen(nav, route.addAt, route.show)
    }
    composable<GoalsRoute> { GoalsScreen(nav) }
    composable<NotesRoute> { NotesScreen(nav) }
    composable<NoteRoute> { NoteScreen(nav, it.toRoute<NoteRoute>().id) }
}
