package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.appgym.app
import dev.appgym.domain.Fmt
import dev.appgym.timer.Rest
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.delay

/** Reloj para cronómetros en pantalla. */
@Composable
fun rememberNow(everyMs: Long = 250): State<Long> = produceState(System.currentTimeMillis(), everyMs) {
    while (true) {
        value = System.currentTimeMillis()
        delay(everyMs)
    }
}

/** Descanso en curso, visible en toda la app. Al llegar a cero cuenta el tiempo de más. */
@Composable
fun RestBar(rest: Rest, padBottom: Boolean) {
    val timer = LocalContext.current.app.restTimer
    val now by rememberNow()
    val left = rest.endsAt - now
    val done = left <= 0
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val progress = (left.toFloat() / rest.totalMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val content = if (done) colors.onTertiaryContainer else colors.onSurface
    val fill = if (done) colors.tertiaryContainer else gym.softObi
    Box(
        Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(top = 5.dp)
            .background(if (done) colors.tertiaryContainer else colors.surfaceContainerLow)
            .then(if (padBottom) Modifier.navigationBarsPadding() else Modifier)
            .height(64.dp),
    ) {
        if (!done && progress > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .clip(SlantRightShape())
                    .background(fill)
            )
        }
        CompositionLocalProvider(LocalContentColor provides content) {
            Row(
                Modifier.fillMaxWidth().fillMaxHeight().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Timer, if (done) "Descanso terminado" else "Descanso", Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                // Redondeo hacia arriba: el 0:00 coincide con el aviso.
                Text(
                    if (done) "+${Fmt.clock(-left / 1000)}" else Fmt.clock((left + 999) / 1000),
                    style = MaterialTheme.typography.headlineLarge,
                )
                Text(
                    if (done) "Terminado · ${rest.label}" else rest.label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!done) {
                    TextButton({ timer.add(-15) }) { Text("−15", color = content) }
                    TextButton({ timer.add(15) }) { Text("+15", color = content) }
                }
                IconButton(timer::stop) { Icon(Icons.Outlined.Close, if (done) "Cerrar" else "Saltar descanso") }
            }
        }
    }
}
