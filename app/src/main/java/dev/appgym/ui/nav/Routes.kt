package dev.appgym.ui.nav

import kotlinx.serialization.Serializable

// Pestañas
@Serializable data object HomeRoute
@Serializable data object ProgramsRoute
@Serializable data object LibraryRoute
@Serializable data object ProgressRoute
@Serializable data object MoreRoute

// Rutinas
@Serializable data class ProgramRoute(val id: Long)
/** id = 0 para crear. */
@Serializable data class ProgramEditRoute(val id: Long = 0)
@Serializable data class DayRoute(val id: Long)
@Serializable data class PlanExerciseRoute(val id: Long)

// Ejercicios
/** Selección múltiple: añade al día o al entreno indicado y vuelve atrás. */
@Serializable data class ExercisePickerRoute(val dayId: Long = 0, val workoutId: Long = 0)
@Serializable data class ExerciseRoute(val id: Long)
@Serializable data class ExerciseEditRoute(val id: Long = 0)
/** entry = `planKey` o `workoutKey` de la fila desde la que se abre, para poder cambiarla solo ahí. */
@Serializable data class IllustrationRoute(val exerciseId: Long, val entry: String? = null)

// Entreno
/** dayId = 0: sin rutina preseleccionada. dateMillis = 0: ahora. */
@Serializable data class StartWorkoutRoute(val dayId: Long = 0, val dateMillis: Long = 0)
@Serializable data class WorkoutRoute(val id: Long)
@Serializable data class WorkoutExerciseRoute(val workoutId: Long, val entryId: Long)
@Serializable data class WorkoutResultsRoute(val id: Long)

// Progreso
@Serializable data object HistoryRoute
@Serializable data object StatisticsRoute
@Serializable data class ExerciseStatsRoute(val exerciseId: Long)
/** Reparto muscular de un programa o de un día. */
@Serializable data class MuscleAnalysisRoute(val programId: Long = 0, val dayId: Long = 0)

// Cuerpo
@Serializable data object MeasuresRoute
/** type = nombre de MeasureType. */
@Serializable data class MeasureRoute(val type: String)
/** addAt = fecha con la que se añade una foto nada más abrir; show = id de la foto que se abre. */
@Serializable data class PhotosRoute(val addAt: Long = 0, val show: Long = 0)
@Serializable data object GoalsRoute
@Serializable data object NotesRoute
@Serializable data class NoteRoute(val id: Long = 0)

// Herramientas
@Serializable data object StopwatchRoute
@Serializable data object IntervalTimerRoute
@Serializable data object CalculatorsRoute

// Resumen semanal
/** start = epochDay del primer día de la semana. */
@Serializable data class WeekRoute(val start: Long)
@Serializable data object WeeksRoute
@Serializable data object SurveyRoute

// Ajustes
@Serializable data object SettingsRoute
@Serializable data object BackupRoute
/** Copias en Google Drive: conectar, restaurar. Se puede abrir desde cualquier sitio. */
@Serializable data object DriveRoute
@Serializable data object UpdateRoute
/** Pasos y peso de Health Connect. */
@Serializable data object HealthRoute
/** ai = true: directo al resumen para un chat de IA. */
@Serializable data class ExportRoute(val ai: Boolean = false)
