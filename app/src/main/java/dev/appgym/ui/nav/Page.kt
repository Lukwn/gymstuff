package dev.appgym.ui.nav

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import dev.appgym.ui.components.BackLayer
import androidx.navigation.compose.composable as navigationComposable

/** El `composable` de Navigation con la capa que anima el gesto atrás. Las rutas de la app usan este. */
inline fun <reified T : Any> NavGraphBuilder.composable(
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    navigationComposable<T> { entry -> BackLayer { content(entry) } }
}
