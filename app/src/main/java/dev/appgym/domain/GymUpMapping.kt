package dev.appgym.domain

import kotlin.math.roundToInt

/** Correspondencias con los códigos numéricos de una copia de GymUp. Pesos en kg, tiempos en minutos, distancias en m. */
object GymUpMapping {
    private val muscles = listOf(
        Muscle.NECK, Muscle.TRAPS, Muscle.SHOULDERS, Muscle.CHEST, Muscle.LATS, Muscle.BICEPS, Muscle.TRICEPS,
        Muscle.FOREARMS, Muscle.ABDOMINALS, Muscle.MIDDLE_BACK, Muscle.LOWER_BACK, Muscle.GLUTES, Muscle.ABDUCTORS,
        Muscle.QUADRICEPS, Muscle.ADDUCTORS, Muscle.HAMSTRINGS, Muscle.CALVES,
    )

    private val measures = listOf(
        MeasureType.BODY_WEIGHT, MeasureType.HEIGHT, MeasureType.BODY_FAT, MeasureType.CHEST, MeasureType.WAIST,
        MeasureType.SHOULDERS, MeasureType.BICEPS_L, MeasureType.BICEPS_R, MeasureType.THIGH_L, MeasureType.THIGH_R,
        MeasureType.FOREARM_L, MeasureType.FOREARM_R, MeasureType.CALF_L, MeasureType.CALF_R, MeasureType.NECK,
        MeasureType.CHEST_FLEXED, MeasureType.BICEPS_L_FLEXED, MeasureType.BICEPS_R_FLEXED, MeasureType.HIPS,
    )

    /** Ejercicios de fábrica que existen en nuestro catálogo sin su identificador. */
    val catalogKeys: Map<Int, String> = mapOf(103 to "Burpees", 151 to "Butterfly")

    /** Nombres para los ejercicios de fábrica que no tienen equivalente en nuestro catálogo. */
    private val names = mapOf(
        18 to "Zancada estática",
        102 to "Natación: braza",
        103 to "Burpees",
        272 to "Estiramiento del bailarín",
        277 to "Zancada inversa cruzada",
        311 to "Natación: crol",
        472 to "Encogimientos en multipower",
        541 to "Natación: espalda",
    )

    fun muscle(id: Int?): Muscle? = id?.let { muscles.getOrNull(it - 1) }

    /** Lista de ids separados por comas o punto y coma: "9;12". */
    fun muscles(ids: String?): List<Muscle> =
        ids.orEmpty().split(',', ';').mapNotNull { muscle(it.trim().toIntOrNull()) }.distinct()

    fun equipment(id: Int?): Equipment = when (id) {
        1 -> Equipment.BODY_ONLY
        2 -> Equipment.BARBELL
        3 -> Equipment.DUMBBELL
        4 -> Equipment.KETTLEBELLS
        5 -> Equipment.MACHINE
        6 -> Equipment.CABLE
        7 -> Equipment.BANDS
        9 -> Equipment.EXERCISE_BALL
        else -> Equipment.OTHER
    }

    fun category(id: Int?): Category = when (id) {
        2 -> Category.CARDIO
        3 -> Category.STRETCHING
        4 -> Category.PLYOMETRICS
        5 -> Category.POWERLIFTING
        6 -> Category.OLYMPIC_WEIGHTLIFTING
        else -> Category.STRENGTH
    }

    fun mechanic(id: Int?): Mechanic? = when (id) {
        1 -> Mechanic.COMPOUND
        2 -> Mechanic.ISOLATION
        else -> null
    }

    fun force(id: Int?): Force? = when (id) {
        1 -> Force.PUSH
        2 -> Force.PULL
        3 -> Force.STATIC
        else -> null
    }

    fun level(id: Int?): Level? = id?.let { Level.entries.getOrNull(it - 1) }

    fun measure(id: Int?): MeasureType? = id?.let { measures.getOrNull(it - 1) }

    fun goalType(id: Int?): GoalType? = when (id) {
        1 -> GoalType.MAX_WEIGHT
        2 -> GoalType.ONE_REP_MAX
        3 -> GoalType.MEASURE
        4 -> GoalType.MAX_REPS
        else -> null
    }

    fun exerciseName(id: Int, muscle: Muscle): String = names[id] ?: "Ejercicio de ${muscle.label.lowercase()} ($id)"

    fun effort(value: Int?): Int? = value?.takeIf { Effort.of(it) != null }

    /** Peso total = peso apuntado × koef1 + koef2 (la "fórmula" de cada serie). */
    fun weightKg(weight: Double?, koef1: Double?, koef2: Double?): Double? =
        weight?.let { it * (koef1 ?: 1.0) + (koef2 ?: 0.0) }?.takeIf { it.isFinite() && it >= 0 }

    /** GymUp guarda minutos (con decimales). */
    fun timeSec(minutes: Double?): Int? =
        minutes?.takeIf { it.isFinite() && it > 0 }?.let { (it * 60).roundToInt() }?.takeIf { it > 0 }

    /** Al editar una serie, GymUp escribe 1 repetición aunque el ejercicio no las mida. */
    fun reps(reps: Double?, measured: Boolean): Double? =
        reps?.takeIf { it.isFinite() && it >= 0 && (measured || it != 1.0) }

    /** Descanso en segundos; sin valor o no positivo = el de Ajustes. */
    fun rest(seconds: Long?): Int? = seconds?.takeIf { it in 1..3600 }?.toInt()

    /**
     * Número de grupo de cada serie a partir de su bindTime: cada tramo seguido de dos o más iguales es un grupo.
     * GymUp repite el mismo valor en tramos separados, que son grupos distintos.
     */
    fun setGroups(binds: List<Long?>): List<Int?> {
        val groups = MutableList<Int?>(binds.size) { null }
        var number = 0
        var from = 0
        while (from < binds.size) {
            var to = from + 1
            while (to < binds.size && binds[to] == binds[from]) to++
            if (to - from > 1 && (binds[from] ?: 0) > 0) {
                number++
                for (i in from until to) groups[i] = number
            }
            from = to
        }
        return groups
    }

    /** Nunca devuelve ACTIVE. */
    fun status(finishedAt: Long, startedAt: Long, plannedFrom: Long?, now: Long): WorkoutStatus = when {
        finishedAt > 0 -> WorkoutStatus.DONE
        startedAt > now || (plannedFrom != null && plannedFrom > 0) -> WorkoutStatus.PLANNED
        else -> WorkoutStatus.DONE
    }

    /**
     * Ordena las filas de un día o entreno. Las cabeceras de superserie desaparecen y sus hijos quedan contiguos
     * con el mismo número de grupo.
     */
    fun <T> flatten(
        rows: List<T>,
        id: (T) -> Long,
        parentId: (T) -> Long?,
        isHeader: (T) -> Boolean,
        order: (T) -> Long,
    ): List<Pair<T, Int?>> {
        val sorted = rows.sortedWith(compareBy(order, id))
        val headers = sorted.filter(isHeader).map(id).toSet()
        val children = sorted.filter { !isHeader(it) && parentId(it) in headers }.groupBy { parentId(it) }
        var group = 0
        return sorted.flatMap { row ->
            when {
                isHeader(row) -> {
                    val members = children[id(row)].orEmpty()
                    val number = if (members.size > 1) ++group else null
                    members.map { it to number }
                }
                parentId(row) in headers -> emptyList()
                else -> listOf(row to null)
            }
        }
    }
}
