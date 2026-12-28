package dev.appgym.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.appgym.BuildConfig
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.IndexRow
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.nav.BackupRoute
import dev.appgym.ui.nav.CalculatorsRoute
import dev.appgym.ui.nav.IntervalTimerRoute
import dev.appgym.ui.nav.SettingsRoute
import dev.appgym.ui.nav.StopwatchRoute
import dev.appgym.ui.nav.UpdateRoute

@Composable
internal fun MoreScreen(nav: NavController) {
    Screen("Más") { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                IndexRow("Cronómetro", "Con vueltas") { nav.navigate(StopwatchRoute) }
                IndexRow("Intervalos", "Series de trabajo y descanso") { nav.navigate(IntervalTimerRoute) }
                IndexRow("Calculadoras", "Para planificar cargas y medidas") { nav.navigate(CalculatorsRoute) }
                IndexRow("Copias e importación", "Guardar, restaurar, exportar e importar") { nav.navigate(BackupRoute) }
                IndexRow("Ajustes", "Apariencia, unidades, entreno y descanso") { nav.navigate(SettingsRoute) }
                IndexRow("Actualizar gymstuff", "Versión ${BuildConfig.VERSION_NAME} · Busca una nueva en GitHub") {
                    nav.navigate(UpdateRoute)
                }
                Rule()
                Text(
                    "Datos de ejercicios: free-exercise-db (Unlicense)\n" +
                        "Tipografías Barlow y Sofia Sans (SIL Open Font License)",
                    Modifier.padding(horizontal = Gutter).padding(top = 16.dp, bottom = 24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
