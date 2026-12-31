package dev.appgym.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import dev.appgym.domain.Muscle
import dev.appgym.domain.enumOrNull

class Converters {
    @TypeConverter
    fun muscles(value: List<Muscle>): String = value.joinToString(",") { it.name }

    @TypeConverter
    fun muscles(value: String): List<Muscle> = value.split(',').mapNotNull { enumOrNull<Muscle>(it) }
}

@Database(
    entities = [
        Exercise::class, Program::class, ProgramDay::class, PlanExercise::class,
        Workout::class, WorkoutExercise::class, WorkoutSet::class,
        BodyMeasure::class, BodyPhoto::class, Goal::class, Note::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7),
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun programs(): ProgramDao
    abstract fun workouts(): WorkoutDao
    abstract fun body(): BodyDao

    companion object {
        const val VERSION = 7
        const val NAME = "appgym.db"

        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}
