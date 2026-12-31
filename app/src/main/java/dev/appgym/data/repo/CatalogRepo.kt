package dev.appgym.data.repo

import android.content.Context
import dev.appgym.data.db.AppDatabase
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Tracks
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Force
import dev.appgym.domain.Level
import dev.appgym.domain.Mechanic
import dev.appgym.domain.Muscle
import dev.appgym.domain.enumOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Vuelca el catálogo de `assets` en la base de datos y lo mantiene al día entre versiones de la app. */
class CatalogRepo(private val context: Context, private val db: AppDatabase) {
    private val prefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)

    suspend fun sync() = withContext(Dispatchers.IO) {
        val current = db.exercises().catalog().associateBy { it.catalogKey }
        val stamp = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        if (current.isNotEmpty() && prefs.getLong("stamp", 0) == stamp) return@withContext

        val spanish = json.decodeFromString<Map<String, String>>(read("instructions_es.json"))
        val items = json.decodeFromString<List<CatalogItem>>(read("exercises.json"))
        val english = items.associate { it.key to it.instructions }
        val fresh = items.map { it.copy(instructions = spanish[it.key] ?: it.instructions).toEntity() }
        val (known, new) = fresh.partition { it.catalogKey in current }
        db.exercises().insertAll(new)
        db.exercises().updateAll(known.mapNotNull { f ->
            val old = current.getValue(f.catalogKey)
            refreshed(old, f, english[f.catalogKey]).takeIf { it != old }
        })
        prefs.edit().putLong("stamp", stamp).apply()
    }

    private fun read(asset: String) = context.assets.open(asset).bufferedReader().use { it.readText() }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** [old] al día con el catálogo, conservando lo que haya cambiado el usuario. [english]: las instrucciones sin traducir. */
internal fun refreshed(old: Exercise, fresh: Exercise, english: String?): Exercise = when {
    !old.isEdited -> fresh.copy(
        id = old.id, alias = old.alias, tracks = old.tracks, isFavorite = old.isFavorite, isArchived = old.isArchived,
        note = old.note, photoPath = old.photoPath, importKey = old.importKey,
        weightStepKg = old.weightStepKg, stallMutedAt = old.stallMutedAt, barKg = old.barKg,
        unilateral = old.unilateral,
    )
    old.instructions == english -> old.copy(instructions = fresh.instructions)
    else -> old
}

@Serializable
private data class CatalogItem(
    val key: String,
    val name: String,
    val nameEn: String,
    val muscle: String,
    val secondary: List<String> = emptyList(),
    val equipment: String? = null,
    val category: String? = null,
    val mechanic: String? = null,
    val force: String? = null,
    val level: String? = null,
    val instructions: String = "",
    val gymupId: Int? = null,
) {
    fun toEntity(): Exercise {
        val cat = enumOrNull<Category>(category) ?: Category.STRENGTH
        val gear = enumOrNull<Equipment>(equipment) ?: Equipment.OTHER
        val push = enumOrNull<Force>(force)
        return Exercise(
            catalogKey = key,
            name = name,
            nameEn = nameEn,
            muscle = enumOrNull<Muscle>(muscle) ?: Muscle.ABDOMINALS,
            secondary = secondary.mapNotNull { enumOrNull<Muscle>(it) },
            equipment = gear,
            category = cat,
            mechanic = enumOrNull<Mechanic>(mechanic),
            force = push,
            level = enumOrNull<Level>(level),
            instructions = instructions,
            tracks = when {
                cat == Category.CARDIO -> Tracks(weight = false, reps = false, time = true, distance = true)
                cat == Category.STRETCHING -> Tracks(weight = false, reps = false, time = true)
                push == Force.STATIC && gear == Equipment.BODY_ONLY -> Tracks(weight = false, reps = false, time = true)
                gear == Equipment.BODY_ONLY -> Tracks(weight = false, reps = true)
                else -> Tracks()
            },
            gymupId = gymupId,
        )
    }
}
