package dev.appgym.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.appgym.domain.WeekSummary
import dev.appgym.domain.bannerCaption
import dev.appgym.domain.headline
import dev.appgym.ui.components.LocalRailInset
import dev.appgym.ui.theme.PolygonShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart

/** La franja de Inicio: abre el resumen de la última semana o la quita. */
@Composable
internal fun WeekBanner(s: WeekSummary, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val left = PolygonShape { size ->
        listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(size.width - 25.dp.toPx(), size.height), Offset(0f, size.height))
    }
    val right = PolygonShape { size ->
        listOf(Offset(25.dp.toPx(), 0f), Offset(size.width, 0f), Offset(size.width, size.height), Offset(0f, size.height))
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 104.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight().clip(left).background(gym.ink)
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(start = 16.dp, top = 15.dp, end = 26.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(bannerCaption(s.start), color = gym.onInk, style = MaterialTheme.typography.bodySmall)
            Text(
                headline(s.kind), color = gym.onInk, style = MaterialTheme.typography.displaySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        // La muesca lateral pasa por encima: la X queda a su izquierda.
        Box(
            Modifier.width(64.dp + LocalRailInset.current).fillMaxHeight().overlapSlantStart(22.dp).clip(right)
                .background(colors.surfaceContainerHigh)
                .clickable(role = Role.Button, onClick = onDismiss)
                .padding(start = 10.dp, end = LocalRailInset.current),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Close, "Quitar el resumen de Inicio", tint = colors.onSurface) }
    }
}
