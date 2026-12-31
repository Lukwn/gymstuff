package dev.appgym.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.appgym.domain.Level
import dev.appgym.domain.Physique
import dev.appgym.domain.UserGoal
import dev.appgym.domain.WeightUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Claro"), DARK("Oscuro") }

/** Paleta de acento (mismos 8 colores obi de mangastuff) más el color del fondo de pantalla en Android 12+. */
enum class AppAccent(val label: String, val alias: String) {
    YELLOW("Amarillo", "MainActivity"),
    ORANGE("Naranja", "MainActivityOrange"),
    RED("Rojo", "MainActivityRed"),
    PINK("Rosa", "MainActivityPink"),
    PURPLE("Morado", "MainActivityPurple"),
    BLUE("Azul", "MainActivityBlue"),
    TEAL("Turquesa", "MainActivityTeal"),
    GREEN("Verde", "MainActivityGreen"),
    DYNAMIC("Fondo de pantalla", "MainActivity"),
}

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: AppAccent = AppAccent.YELLOW,
    val weightUnit: WeightUnit = WeightUnit.KG,
    /** ISO: 1 = lunes, 7 = domingo. */
    val firstDayOfWeek: Int = 1,
    val keepScreenOn: Boolean = true,
    val restAuto: Boolean = true,
    val restWorkSec: Int = 120,
    val restSidesSec: Int = 30,
    val restWarmupSec: Int = 60,
    val restAfterExerciseSec: Int = 180,
    val restSound: Boolean = true,
    val restVibrate: Boolean = true,
    /** Paso de los botones −/+, en la unidad elegida. */
    val weightStep: Double = 2.5,
    val repsStep: Double = 1.0,
    val timeStepSec: Int = 15,
    val distanceStepM: Double = 100.0,
    /** Al terminar un ejercicio, saltar al siguiente. */
    val autoNextExercise: Boolean = true,
    /** Tras cada serie de una superserie, pasar al siguiente ejercicio del grupo. */
    val autoNextInSuperset: Boolean = true,
    /** Copia automática al terminar cada entreno. */
    val autoBackup: Boolean = true,
    /** Discos que hay en el gimnasio, en cada unidad. */
    val platesKg: List<Double> = listOf(20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val platesLb: List<Double> = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5),
    /** Respuestas de la encuesta; null = sin responder. */
    val goal: UserGoal? = null,
    val weeklyDays: Int? = null,
    val level: Level? = null,
    val weeklyNotice: Boolean = true,
    val physique: Physique? = null,
) {
    fun plates(unit: WeightUnit = weightUnit): List<Double> = if (unit == WeightUnit.KG) platesKg else platesLb

    fun togglePlate(unit: WeightUnit, size: Double): AppSettings {
        val now = plates(unit)
        val next = (if (size in now) now - size else now + size).sortedDescending()
        return if (unit == WeightUnit.KG) copy(platesKg = next) else copy(platesLb = next)
    }
}

private val Context.store by preferencesDataStore("settings")

class SettingsRepo(private val context: Context, scope: CoroutineScope) {
    private val key = stringPreferencesKey("app")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

    /** Lo guardado; [state] empieza con los valores por defecto. */
    val flow = context.store.data.map { decode(it[key]) }

    val state: StateFlow<AppSettings> = flow.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    suspend fun get(): AppSettings = flow.first()

    suspend fun update(change: (AppSettings) -> AppSettings) {
        context.store.edit { it[key] = json.encodeToString(AppSettings.serializer(), change(decode(it[key]))) }
    }

    private fun decode(raw: String?): AppSettings =
        raw?.let { runCatching { json.decodeFromString(AppSettings.serializer(), it) }.getOrNull() } ?: AppSettings()
}
