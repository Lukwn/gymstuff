package dev.appgym.ui.week

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import dev.appgym.domain.WeekSummary
import dev.appgym.domain.bannerCaption
import dev.appgym.domain.headline
import dev.appgym.ui.components.ListRow

/** La franja de Inicio: abre el resumen de la última semana o la quita. */
@Composable
internal fun WeekBanner(s: WeekSummary, onOpen: () -> Unit, onDismiss: () -> Unit) {
    ListRow(
        bannerCaption(s.start),
        detail = headline(s.kind),
        trailing = {
            IconButton(onDismiss) { Icon(Icons.Outlined.Close, "Quitar el resumen de Inicio") }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null)
        },
        onClick = onOpen,
    )
}
