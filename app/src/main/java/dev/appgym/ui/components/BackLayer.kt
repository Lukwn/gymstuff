package dev.appgym.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.NavigationEventTransitionState.Idle
import androidx.navigationevent.NavigationEventTransitionState.InProgress
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.min

/** Duración de la vuelta con botón o flecha. */
const val BackMillis = 300

/** Duración que recorre el gesto con el dedo. Es mayor porque al soltar solo queda por animar el resto. */
private const val GestureMillis = 450

/** Lo último que se sabe del dedo. Al soltar se conserva: desde ahí la capa sale o vuelve a su sitio. */
private class BackDrag(start: NavigationEventTransitionState) {
    /** Falso si la capa entra o sale sin gesto: entonces solo cuentan las transiciones normales. */
    val driven = start is InProgress
    var active by mutableStateOf(driven)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(0f)
        private set
    var fromRight by mutableStateOf(false)
        private set
    private var startY = Float.NaN

    init {
        update(start)
    }

    fun update(state: NavigationEventTransitionState, fraction: Float = 0f) {
        if (state !is InProgress) {
            active = false
            return
        }
        // Capa ya confirmada: un gesto nuevo es para la siguiente.
        if (!active && fraction > progress) return
        val event = state.latestEvent
        if (startY.isNaN()) startY = event.touchY
        active = true
        progress = event.progress
        fromRight = event.swipeEdge == NavigationEvent.EDGE_RIGHT
        y = event.touchY - startY
    }

    /** Cuánto ha salido la capa tras soltar, de 0 a 1. */
    fun released(fraction: Float) = when {
        active -> 0f
        progress >= 1f -> if (fraction >= 1f) 1f else 0f
        else -> ((fraction - progress) / (1 - progress)).coerceIn(0f, 1f)
    }
}

/** Capa opaca de una pantalla: la que sale sigue al gesto atrás y la que hay debajo asoma oscurecida. */
@Composable
fun AnimatedVisibilityScope.BackLayer(content: @Composable () -> Unit) {
    val gesture = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher.transitionState
    val leaving = transition.targetState == EnterExitState.PostExit
    // Una capa ya asentada no sigue el gesto: la base de una Subscreen puede componerse en mitad de uno ajeno.
    val drag = remember(transition.targetState) {
        BackDrag(if (transition.currentState != transition.targetState) gesture.value else Idle)
    }
    val away = transition.animateFloat({ tween(if (drag.driven) GestureMillis else BackMillis, easing = LinearEasing) }, "atrás") {
        if (it == EnterExitState.Visible) 0f else 1f
    }
    // Fracción recorrida de la transición.
    fun fraction() = if (leaving) away.value else 1f - away.value
    LaunchedEffect(drag) { if (drag.driven) gesture.collect { drag.update(it, fraction()) } }
    val scrim = MaterialTheme.colorScheme.scrim
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (leaving && drag.driven) {
                    val f = fraction()
                    val out = LinearOutSlowInEasing.transform(drag.released(f))
                    val held = if (drag.active) f else min(f, drag.progress)
                    val pull = 1 - (1 - held) * (1 - held)
                    scaleX = 1 - 0.1f * pull
                    scaleY = scaleX
                    val shift = (if (drag.fromRight) -0.25f else 0.25f) * size.width * pull
                    translationX = shift + (size.width - shift) * out
                    translationY = (drag.y / size.height).coerceIn(-1f, 1f) * 0.05f * size.height * pull
                    shape = RoundedCornerShape(28.dp * min(1f, pull * 4))
                    clip = pull > 0
                }
            }
            .drawWithContent {
                drawContent()
                if (!leaving && drag.driven) drawRect(scrim, alpha = 0.4f * (1 - drag.released(fraction())))
            }
            .background(MaterialTheme.colorScheme.background)
            // Mientras sale no admite toques: un segundo toque en Guardar repetiría la acción.
            .then(
                if (leaving) Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                } else Modifier
            )
    ) { content() }
}

/**
 * Pantalla que se abre sobre [base] sin ruta propia. Con [value] nulo solo se ve la base; el gesto atrás la enseña antes de soltar.
 * [content] recibe el último valor también mientras sale. [key] distingue pantallas: si no cambia, el valor se actualiza sin animar.
 */
@Composable
fun <T : Any> Subscreen(
    value: T?,
    onClose: () -> Unit,
    content: @Composable (T) -> Unit,
    key: (T) -> Any = { Unit },
    base: @Composable () -> Unit,
) {
    val state = remember { SeekableTransitionState(value) }
    val transition = rememberTransition(state, "subpantalla")
    val gesture = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher.transitionState
    var progress by remember { mutableStateOf<Float?>(null) }

    PredictiveBackHandler(value != null) { events ->
        try {
            events.collect { progress = it.progress }
            onClose()
        } finally {
            progress = null
        }
    }
    val seek = progress
    if (seek != null) {
        LaunchedEffect(seek) { state.seekTo(seek, null) }
    } else {
        LaunchedEffect(value) {
            if (state.currentState != value) {
                state.animateTo(value)
            } else {
                // Gesto cancelado: volver a cero desde donde quedó, como hace NavHost.
                if (state.fraction > 0f) coroutineScope {
                    animate(state.fraction, 0f, animationSpec = tween((state.fraction * GestureMillis).toInt())) { v, _ ->
                        launch { state.seekTo(v) }
                    }
                }
                state.snapTo(value)
            }
        }
    }

    // Solo la base conserva su estado; los formularios empiezan de cero en cada apertura.
    val holder = rememberSaveableStateHolder()
    transition.AnimatedContent(
        transitionSpec = {
            if (targetState != null) {
                (fadeIn() togetherWith fadeOut()).apply { targetContentZIndex = 1f }
            } else {
                // Con gesto la salida la pinta BackLayer.
                val exit = if (gesture.value is InProgress) ExitTransition.KeepUntilTransitionsFinished
                else slideOutHorizontally(tween(BackMillis)) { it }
                (EnterTransition.None togetherWith exit).apply { targetContentZIndex = 0f }
            }.using(null)
        },
        contentKey = { it?.let(key) },
    ) {
        BackLayer { if (it == null) holder.SaveableStateProvider("base", base) else content(it) }
    }
}
