package dev.appgym.data.repo

import android.content.Context
import androidx.core.content.edit
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.SetRow
import dev.appgym.data.db.Workout
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureType
import dev.appgym.domain.WeekExercise
import dev.appgym.domain.WeekInput
import dev.appgym.domain.WeekSession
import dev.appgym.domain.WeekSet
import dev.appgym.domain.WeekSummary
import dev.appgym.domain.Weighing
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.weekStart
import dev.appgym.domain.weekSummary
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn

/**
 * El resumen semanal y lo que se recuerda de él. Las marcas van en SharedPreferences propias: fuera de la copia y
 * legibles al momento, sin parpadeo. Las semanas son el día en que empiezan; 0 o null, ninguna.
 */
class WeekRepo(private val app: App) {
    private val prefs = app.getSharedPreferences("week", Context.MODE_PRIVATE)

    private val _surveyDone = MutableStateFlow(prefs.getBoolean("surveyDone", false))
    val surveyDone: StateFlow<Boolean> = _surveyDone.asStateFlow()

    private val _seen = MutableStateFlow(date("seen"))
    /** La última semana cuyo resumen se ha abierto o quitado de Inicio. */
    val seen: StateFlow<LocalDate?> = _seen.asStateFlow()

    var notified: LocalDate?
        get() = date("notified")
        set(value) = put("notified", value)

    /** Aviso pendiente de que acabe el entreno en curso. */
    var waiting: LocalDate?
        get() = date("waiting")
        set(value) = put("waiting", value)

    /** Hora (epoch ms) de la alarma puesta. */
    var alarm: Long
        get() = prefs.getLong("alarm", 0)
        set(value) = prefs.edit { putLong("alarm", value) }

    fun finishSurvey() {
        prefs.edit { putBoolean("surveyDone", true) }
        _surveyDone.value = true
    }

    fun markSeen(start: LocalDate) {
        put("seen", start)
        _seen.value = start
        app.weekNotifier.dismiss()
    }

    /** El inicio de la última semana completa. */
    fun lastWeekStart(today: LocalDate, firstDay: Int): LocalDate = weekStart(today, firstDay).minusWeeks(1)

    /**
     * null si esa semana no hay entrenos. Los [steps] solo los pasa la pantalla del resumen: el aviso va en segundo
     * plano, donde Health Connect no deja leer, y ni Inicio ni la encuesta los enseñan.
     */
    fun summary(
        start: LocalDate,
        steps: Flow<Map<LocalDate, Long>> = flowOf(emptyMap()),
    ): Flow<WeekSummary?> = combine(
        app.db.workouts().headers(),
        app.db.workouts().setRows(),
        app.db.exercises().all(),
        app.db.body().measuresOf(MeasureType.BODY_WEIGHT),
        // combine no llega a seis flujos con tipos.
        combine(app.settings.flow, steps, ::Pair),
    ) { headers, rows, exercises, weights, (settings, walked) ->
        weekSummary(
            WeekInput(
                start = start,
                sessions = sessions(headers),
                sets = sets(rows),
                exercises = exercises.map(::exercise),
                weights = weights.map { Weighing(Fmt.localDate(it.measuredAt), it.value) },
                goal = settings.goal,
                weeklyDays = settings.weeklyDays,
                level = settings.level,
                steps = walked,
            )
        )
    }.flowOn(Dispatchers.Default)

    private fun sessions(headers: List<Workout>) = headers.filter { it.status == WorkoutStatus.DONE }
        .map { WeekSession(it.id, Fmt.localDate(it.startedAt), it.durationSec ?: 0) }

    private fun sets(rows: List<SetRow>) = rows.map {
        WeekSet(
            it.workoutId, it.exerciseId, Fmt.localDate(it.startedAt), it.muscle, it.secondary,
            it.workoutExerciseId, it.setGroup, it.weightKg, it.reps, it.timeSec, it.distanceM, it.effort,
        )
    }

    private fun exercise(e: Exercise) = WeekExercise(e.id, e.name, e.category, e.mechanic)

    private fun date(key: String): LocalDate? =
        prefs.getLong(key, 0).takeIf { it != 0L }?.let(LocalDate::ofEpochDay)

    private fun put(key: String, value: LocalDate?) = prefs.edit { putLong(key, value?.toEpochDay() ?: 0) }
}
