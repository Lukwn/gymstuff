package dev.appgym

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.data.repo.AppSettings
import dev.appgym.data.repo.ThemeMode
import dev.appgym.ui.nav.AppNav
import dev.appgym.ui.theme.AppTheme
import dev.appgym.ui.theme.LauncherIcon
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel

class AppActivity : ComponentActivity() {
    /** Toques en la notificación del entreno. */
    private val openWorkout = Channel<Unit>(Channel.CONFLATED)

    /** Toques en la notificación del resumen: el inicio de la semana que hay que abrir. */
    private val openWeek = Channel<LocalDate>(Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.updateNotice.dismiss()
        // Al recrear la actividad el intent sigue siendo el mismo: no se repite el salto.
        if (savedInstanceState == null) handle(intent)
        setContent {
            SettingsTheme { settings ->
                LaunchedEffect(settings.accent) { LauncherIcon.sync(this@AppActivity, settings.accent) }
                AppNav(openWorkout, openWeek)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            ACTION_OPEN_WORKOUT -> openWorkout.trySend(Unit)
            ACTION_OPEN_WEEK -> openWeek.trySend(LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_WEEK, 0)))
        }
    }

    companion object {
        const val ACTION_OPEN_WORKOUT = "dev.appgym.OPEN_WORKOUT"
        const val ACTION_OPEN_WEEK = "dev.appgym.OPEN_WEEK"
        const val EXTRA_WEEK = "week"
    }
}

/** Tema, acento y barras del sistema según Ajustes. */
@Composable
internal fun ComponentActivity.SettingsTheme(content: @Composable (AppSettings) -> Unit) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    LaunchedEffect(dark) {
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
    AppTheme(settings.theme, settings.accent) { content(settings) }
}
