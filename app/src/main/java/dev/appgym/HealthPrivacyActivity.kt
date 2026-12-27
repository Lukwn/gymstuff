package dev.appgym

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Screen

/** La política de privacidad que Health Connect abre desde sus permisos. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsTheme {
                Screen("Privacidad de Salud", onBack = ::finish) { padding ->
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
                            .padding(horizontal = Gutter, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("gymstuff lee de Health Connect tus pasos y tu peso solo si lo permites, para enseñártelos.")
                        Text("Los lee al abrir Inicio y al abrir Progreso → Salud.")
                        Text("No escribe nada en Health Connect.")
                        Text("No guarda esos datos en el móvil ni los envía a ningún sitio. Lo que enseña Inicio se queda solo en memoria mientras la app sigue abierta.")
                        Text("Puedes quitar el permiso cuando quieras en Health Connect.")
                    }
                }
            }
        }
    }
}
