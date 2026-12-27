package dev.appgym

import android.app.Application
import android.content.Context
import dev.appgym.data.db.AppDatabase
import dev.appgym.data.repo.BackupRepo
import dev.appgym.data.repo.CatalogRepo
import dev.appgym.data.repo.DriveClient
import dev.appgym.data.repo.DriveRepo
import dev.appgym.data.repo.GoogleDriveAuth
import dev.appgym.data.repo.HealthRepo
import dev.appgym.data.repo.IllustrationRepo
import dev.appgym.data.repo.SettingsRepo
import dev.appgym.data.repo.UpdateNotice
import dev.appgym.data.repo.UpdateRepo
import dev.appgym.data.repo.WeekRepo
import dev.appgym.data.repo.WorkoutRepo
import dev.appgym.timer.RestTimer
import dev.appgym.timer.WeekNotifier
import dev.appgym.timer.WorkoutNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class App : Application() {
    /** Vive lo que el proceso: para escrituras que no deben cancelarse al cerrar una pantalla. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val db by lazy { AppDatabase.open(this) }
    val settings by lazy { SettingsRepo(this, scope) }
    val illustrations by lazy { IllustrationRepo(this, scope) }
    val workouts by lazy { WorkoutRepo(db, illustrations) }
    val catalog by lazy { CatalogRepo(this, db) }
    val backup by lazy { BackupRepo(this) }
    val drive by lazy { DriveRepo(this, GoogleDriveAuth(this), DriveClient()) }
    val health by lazy { HealthRepo(this) }
    val updates by lazy { UpdateRepo(this) }
    val updateNotice by lazy { UpdateNotice(this) }

    /** kg de la serie más pesada de cada ejercicio, para los discos de las listas. */
    val maxWeights: StateFlow<Map<Long, Double>> by lazy {
        db.workouts().maxWeights().map { rows -> rows.associate { it.exerciseId to it.weightKg } }
            .stateIn(scope, SharingStarted.Lazily, emptyMap())
    }
    val restTimer by lazy { RestTimer(this) }
    val notifier by lazy { WorkoutNotifier(this) }
    val week by lazy { WeekRepo(this) }
    val weekNotifier by lazy { WeekNotifier(this) }

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        notifier.watch()
        weekNotifier.createChannel()
        weekNotifier.watch()
        illustrations.load()
        scope.launch { catalog.sync() }
    }
}

val Context.app: App get() = applicationContext as App
