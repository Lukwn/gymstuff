package dev.appgym.domain

/**
 * Cómo se busca cada músculo, material y medida, en español y en inglés a la vez. Aparte de la etiqueta, que depende
 * del idioma de la app.
 */
val Muscle.search: SearchText get() = muscles[ordinal]
val Equipment.search: SearchText get() = equipments[ordinal]
val MeasureType.search: SearchText get() = measureTypes[ordinal]

private val muscles = Muscle.entries.map { SearchText(terms(it)) }
private val equipments = Equipment.entries.map { SearchText(terms(it)) }
private val measureTypes = MeasureType.entries.map { SearchText(terms(it)) }

// En plural cuando el singular está contenido en él.
private fun terms(muscle: Muscle): String = when (muscle) {
    Muscle.CHEST -> "pecho pectorales chest pecs"
    Muscle.LATS -> "dorsales espalda lats latissimus back"
    Muscle.MIDDLE_BACK -> "espalda media middle back"
    Muscle.LOWER_BACK -> "lumbares espalda baja lower back"
    Muscle.TRAPS -> "trapecios traps trapezius"
    Muscle.SHOULDERS -> "hombros deltoides shoulders delts deltoids"
    Muscle.BICEPS -> "bíceps"
    Muscle.TRICEPS -> "tríceps"
    Muscle.FOREARMS -> "antebrazos forearms"
    Muscle.ABDOMINALS -> "abdominales abdomen abs core"
    Muscle.QUADRICEPS -> "cuádriceps quadriceps quads"
    Muscle.HAMSTRINGS -> "isquios isquiotibiales femorales hamstrings"
    Muscle.GLUTES -> "glúteos glutes"
    Muscle.CALVES -> "gemelos pantorrillas calves calf"
    Muscle.ADDUCTORS -> "aductores adductors"
    Muscle.ABDUCTORS -> "abductores abductors"
    Muscle.NECK -> "cuello neck"
}

private fun terms(equipment: Equipment): String = when (equipment) {
    Equipment.BARBELL -> "barras barbells"
    Equipment.DUMBBELL -> "mancuernas dumbbells"
    Equipment.MACHINE -> "máquinas machines"
    Equipment.CABLE -> "poleas cables pulleys"
    Equipment.BODY_ONLY -> "peso corporal body weight"
    Equipment.KETTLEBELLS -> "kettlebells pesas rusas"
    Equipment.E_Z_CURL_BAR -> "barra z ez bar"
    Equipment.BANDS -> "bandas elásticas gomas bands"
    Equipment.MEDICINE_BALL -> "balón medicinal medicine balls"
    Equipment.EXERCISE_BALL -> "fitball pelota exercise balls swiss"
    Equipment.FOAM_ROLL -> "rodillo foam rollers"
    Equipment.OTHER -> "otro other"
}

private fun terms(measure: MeasureType): String = when (measure) {
    MeasureType.BODY_WEIGHT -> "peso corporal body weight"
    MeasureType.BODY_FAT -> "grasa corporal body fat"
    MeasureType.HEIGHT -> "altura height"
    MeasureType.NECK -> "cuello neck"
    MeasureType.SHOULDERS -> "hombros shoulders"
    MeasureType.CHEST -> "pecho relajado chest relaxed"
    MeasureType.CHEST_FLEXED -> "pecho en tensión chest flexed"
    MeasureType.WAIST -> "cintura waist"
    MeasureType.HIPS -> "cadera hips"
    MeasureType.BICEPS_L -> "bíceps izquierdo relajado left biceps arm relaxed"
    MeasureType.BICEPS_R -> "bíceps derecho relajado right biceps arm relaxed"
    MeasureType.BICEPS_L_FLEXED -> "bíceps izquierdo en tensión left biceps arm flexed"
    MeasureType.BICEPS_R_FLEXED -> "bíceps derecho en tensión right biceps arm flexed"
    MeasureType.FOREARM_L -> "antebrazo izquierdo left forearm"
    MeasureType.FOREARM_R -> "antebrazo derecho right forearm"
    MeasureType.THIGH_L -> "muslo izquierdo left thigh"
    MeasureType.THIGH_R -> "muslo derecho right thigh"
    MeasureType.CALF_L -> "gemelo izquierdo left calf"
    MeasureType.CALF_R -> "gemelo derecho right calf"
}
