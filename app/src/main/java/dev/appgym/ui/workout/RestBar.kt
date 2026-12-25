package dev.appgym.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.appgym.app
import dev.appgym.domain.Fmt
import dev.appgym.timer.Rest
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
    Surface(
        color = if (done) colors.tertiaryContainer else colors.primaryContainer,
        contentColor = if (done) colors.onTertiaryContainer else colors.onPrimaryContainer,
    ) {
        Column(if (padBottom) Modifier.navigationBarsPadding() else Modifier) {
            LinearProgressIndicator(
                progress = { (left.toFloat() / rest.totalMs).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                trackColor = colors.surfaceVariant,
                drawStopIndicator = {},
            )
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Redondeo hacia arriba: el 0:00 coincide con el aviso.
                Text(
                    if (done) "+${Fmt.clock(-left / 1000)}" else Fmt.clock((left + 999) / 1000),
                    style = MaterialTheme.typography.headlineLarge,
                )
                Column(Modifier.weight(1f)) {
                    Text(if (done) "Descanso terminado" else "Descanso", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Text(rest.label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!done) {
                    TextButton({ timer.add(-15) }) { Text("−15") }
                    TextButton({ timer.add(15) }) { Text("+15") }
                }
                IconButton(timer::stop) { Icon(Icons.Outlined.Close, if (done) "Cerrar" else "Saltar descanso") }
            }
        }
    }
}
