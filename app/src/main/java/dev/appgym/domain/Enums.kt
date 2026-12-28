package dev.appgym.domain

enum class Muscle(val label: String) {
    CHEST("Pecho"),
    LATS("Dorsales"),
    MIDDLE_BACK("Espalda media"),
    LOWER_BACK("Lumbares"),
    TRAPS("Trapecio"),
    SHOULDERS("Hombros"),
    BICEPS("Bíceps"),
    TRICEPS("Tríceps"),
    FOREARMS("Antebrazos"),
    ABDOMINALS("Abdominales"),
    QUADRICEPS("Cuádriceps"),
    HAMSTRINGS("Isquios"),
    GLUTES("Glúteos"),
    CALVES("Gemelos"),
    ADDUCTORS("Aductores"),
    ABDUCTORS("Abductores"),
    NECK("Cuello"),
}

enum class Equipment(val label: String) {
    BARBELL("Barra"),
    DUMBBELL("Mancuernas"),
    MACHINE("Máquina"),
    CABLE("Polea"),
    BODY_ONLY("Peso corporal"),
    KETTLEBELLS("Kettlebell"),
    E_Z_CURL_BAR("Barra Z"),
    BANDS("Bandas"),
    MEDICINE_BALL("Balón medicinal"),
    EXERCISE_BALL("Fitball"),
    FOAM_ROLL("Rodillo"),
    OTHER("Otro"),
}

enum class Category(val label: String) {
    STRENGTH("Fuerza"),
    CARDIO("Cardio"),
    STRETCHING("Estiramiento"),
    PLYOMETRICS("Pliometría"),
    POWERLIFTING("Powerlifting"),
    OLYMPIC_WEIGHTLIFTING("Halterofilia"),
    STRONGMAN("Strongman"),
}

enum class Mechanic(val label: String) { COMPOUND("Compuesto"), ISOLATION("Aislamiento") }

enum class Force(val label: String) { PUSH("Empuje"), PULL("Tirón"), STATIC("Estático") }

enum class Level(val label: String) { BEGINNER("Principiante"), INTERMEDIATE("Intermedio"), EXPERT("Avanzado") }

/** Cuerpo de la figura que enseña los músculos. */
enum class Physique(val label: String) { MAN("Hombre"), WOMAN("Mujer") }

/** Lo que busca quien entrena: decide qué enseña el resumen semanal. */
enum class UserGoal(val label: String) {
    STRENGTH("Fuerza"),
    HYPERTROPHY("Hipertrofia"),
    WEIGHT_LOSS("Bajar de peso"),
    HEALTH("Salud"),
}

enum class ProgramGoal(val label: String) {
    STRENGTH("Fuerza"),
    HYPERTROPHY("Volumen"),
    FAT_LOSS("Definición"),
    GENERAL("Forma física"),
}

/** Esfuerzo percibido de una serie. [WARMUP] no cuenta para volumen ni récords. */
enum class Effort(val value: Int, val label: String) {
    WARMUP(1, "Calent."),
    LOW(2, "Bajo"),
    MEDIUM(3, "Medio"),
    HIGH(4, "Alto"),
    MAX(5, "Máximo");

    companion object {
        fun of(value: Int?) = entries.firstOrNull { it.value == value }
    }
}

enum class WorkoutStatus { PLANNED, ACTIVE, DONE }

enum class MeasureType(val label: String, val unit: MeasureUnit) {
    BODY_WEIGHT("Peso corporal", MeasureUnit.WEIGHT),
    BODY_FAT("Grasa corporal", MeasureUnit.PERCENT),
    HEIGHT("Altura", MeasureUnit.LENGTH),
    NECK("Cuello", MeasureUnit.LENGTH),
    SHOULDERS("Hombros", MeasureUnit.LENGTH),
    CHEST("Pecho relajado", MeasureUnit.LENGTH),
    CHEST_FLEXED("Pecho en tensión", MeasureUnit.LENGTH),
    WAIST("Cintura", MeasureUnit.LENGTH),
    HIPS("Cadera", MeasureUnit.LENGTH),
    BICEPS_L("Bíceps izq. relajado", MeasureUnit.LENGTH),
    BICEPS_R("Bíceps der. relajado", MeasureUnit.LENGTH),
    BICEPS_L_FLEXED("Bíceps izq. en tensión", MeasureUnit.LENGTH),
    BICEPS_R_FLEXED("Bíceps der. en tensión", MeasureUnit.LENGTH),
    FOREARM_L("Antebrazo izq.", MeasureUnit.LENGTH),
    FOREARM_R("Antebrazo der.", MeasureUnit.LENGTH),
    THIGH_L("Muslo izq.", MeasureUnit.LENGTH),
    THIGH_R("Muslo der.", MeasureUnit.LENGTH),
    CALF_L("Gemelo izq.", MeasureUnit.LENGTH),
    CALF_R("Gemelo der.", MeasureUnit.LENGTH),
}

/** Se guarda siempre en kg, cm o %. */
enum class MeasureUnit { WEIGHT, LENGTH, PERCENT }

enum class GoalType(val label: String) {
    MAX_WEIGHT("Peso máximo"),
    ONE_REP_MAX("1RM estimado"),
    MAX_REPS("Repeticiones máximas"),
    MEASURE("Medida corporal"),
}

inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? = enumValues<T>().firstOrNull { it.name == name }
