package dev.appgym

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.ui.nav.AppNav
import dev.appgym.ui.theme.AppTheme
import kotlinx.coroutines.channels.Channel

class MainActivity : ComponentActivity() {
    /** Toques en la notificación del entreno. */
    private val openWorkout = Channel<Unit>(Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Al recrear la actividad el intent sigue siendo el mismo: no se repite el salto.
        if (savedInstanceState == null) handle(intent)
        setContent {
            val settings by app.settings.state.collectAsStateWithLifecycle()
            AppTheme(settings.theme, settings.dynamicColor) { AppNav(openWorkout) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.action == ACTION_OPEN_WORKOUT) openWorkout.trySend(Unit)
    }

    companion object {
        const val ACTION_OPEN_WORKOUT = "dev.appgym.OPEN_WORKOUT"
    }
}
