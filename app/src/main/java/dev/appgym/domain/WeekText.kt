package dev.appgym.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Los textos del resumen semanal. Los titulares van en dos líneas. */

private val words = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez")

private fun word(n: Int) = words.getOrNull(n) ?: n.toString()

/** "un día", "cuatro días", "una serie", "64 series". */
private fun count(n: Int, one: String, many: String, feminine: Boolean = false) = when (n) {
    1 -> (if (feminine) "una " else "un ") + one
    else -> "${word(n)} $many"
}

private fun days(n: Int) = count(n, "día", "días")
private fun series(n: Int) = count(n, "serie", "series", feminine = true)
private fun weeks(n: Int) = count(n, "semana", "semanas", feminine = true)

private fun String.capital() = replaceFirstChar { it.titlecase(Fmt.locale) }

private fun format(date: LocalDate, pattern: String) = DateTimeFormatter.ofPattern(pattern, Fmt.locale).format(date)

/** "Del 14 al 20 de diciembre". */
fun weekRangeLong(start: LocalDate): String {
    val end = start.plusDays(6)
    val from = if (start.month == end.month) "${start.dayOfMonth}" else format(start, "d 'de' MMMM")
    return "Del $from al ${format(end, "d 'de' MMMM")}"
}

/** "14–20 dic". */
fun weekRangeShort(start: LocalDate): String {
    val end = start.plusDays(6)
    val from = if (start.month == end.month) "${start.dayOfMonth}" else format(start, "d MMM")
    return "$from–${format(end, "d MMM")}"
}

fun coverTitle(kind: WeekKind): String = when (kind) {
    WeekKind.FIRST -> "Primera\nsemana"
    WeekKind.SECOND -> "Segunda\nsemana"
    WeekKind.BACK -> "De\nvuelta"
    WeekKind.STRONG -> "Semana\nfuerte"
    WeekKind.USUAL -> "En tu\nlínea"
    WeekKind.SOFT -> "Semana\nfloja"
}

/** El titular en una línea, para la notificación y la franja de Inicio. */
fun headline(kind: WeekKind): String = coverTitle(kind).replace('\n', ' ')

fun coverReason(s: WeekSummary): String {
    val series = s.current.series.toInt()
    val done = "${days(s.days)} y ${series(series)}".capital()
    val average = s.average
    val usual = average?.let { "Sueles hacer ${word(it.days.roundToInt())} y ${word(it.series.roundToInt())}." }
    return when (s.kind) {
        WeekKind.FIRST -> "$done. Con un par de semanas más podrás comparar."
        WeekKind.SECOND -> "$done. Con una semana más podrás comparar."
        WeekKind.BACK -> if (s.returnedThisWeek) {
            val gap = s.breakDays!!
            "${days(s.days).capital()} tras ${weeks(gap / 7)} de parón. Esta semana no se compara con las de antes."
        } else {
            "$done desde que has vuelto. Todavía no se compara con las de antes."
        }
        WeekKind.STRONG -> "$done. $usual"
        WeekKind.USUAL -> {
            val close = s.current.days in (average!!.days * 0.85)..(average.days * 1.15) &&
                s.current.series in (average.series * 0.85)..(average.series * 1.15)
            if (close) "$done, lo que haces normalmente." else "$done. $usual"
        }
        WeekKind.SOFT -> {
            val less = s.current.days < average!!.days - 1e-9 || s.current.series < average.series - 1e-9
            "$done${if (less) ", menos que tu media" else ""}. Una semana suelta no cambia nada."
        }
    }
}

// --- Tu semana ---

fun weekTitle(s: WeekSummary): String {
    val average = s.average ?: return "Lo que\nhas hecho"
    if (s.metric == WeekMetric.DAYS) {
        val diff = s.days - average.days.roundToInt()
        val more = when {
            diff > 0 -> "${word(diff)} más"
            diff < 0 -> "${word(-diff)} menos"
            else -> "como siempre"
        }
        return "${days(s.days).capital()},\n$more"
    }
    val value = s.metric.of(s.current)
    val usual = if (s.metric == WeekMetric.MINUTES) average.timeSec / 60 else s.metric.of(average)
    val trend = when {
        value > usual * 1.05 -> 1
        value < usual * 0.95 -> -1
        else -> 0
    }
    return when (s.metric) {
        WeekMetric.HEAVY -> listOf("Menos series\npesadas", "Las series\npesadas de siempre", "Más series\npesadas")
        WeekMetric.SERIES ->
            listOf("Menos series\nque de costumbre", "Las series\nde siempre", "Más series\nque de costumbre")
        else -> listOf("Menos tiempo\nen marcha", "El tiempo\nde siempre", "Más tiempo\nen marcha")
    }[trend + 1]
}

/** La cifra de una barra. */
fun metricValue(metric: WeekMetric, figures: WeekFigures): String = Fmt.num(metric.of(figures), 0)

/** "Tu media: 3,3 días"; null sin comparar. */
fun weekAverageText(s: WeekSummary): String? {
    val average = s.average ?: return null
    val value = when (s.metric) {
        WeekMetric.DAYS -> Fmt.num(average.days, 1)
        WeekMetric.MINUTES -> Fmt.num(average.timeSec / 60, 0)
        else -> Fmt.num(s.metric.of(average), 0)
    }
    return "Tu media: $value ${s.metric.unit}"
}

data class WeekRow(val label: String, val value: String, val average: String?)

private fun time(sec: Double) = if (sec < 60) "0 min" else Fmt.duration(sec.roundToLong() / 60 * 60)

/** Las tres filas bajo las barras. */
fun weekRows(s: WeekSummary, unit: WeightUnit): List<WeekRow> {
    fun row(label: String, text: (WeekFigures) -> String) = WeekRow(label, text(s.current), s.average?.let(text))
    val days = row("Días") { Fmt.num(it.days, 1) }
    val sets = row("Series") { Fmt.num(it.series, 0) }
    val volume = row("Volumen") { Fmt.volume(it.volumeKg, unit) }
    val time = row("Tiempo") { time(it.timeSec) }
    val cardio = row("Cardio") { time(it.cardioSec) }
    return when (s.goal) {
        UserGoal.STRENGTH -> listOf(days, sets, volume)
        UserGoal.HYPERTROPHY -> listOf(days, volume, time)
        UserGoal.WEIGHT_LOSS -> listOf(sets, cardio, time)
        UserGoal.HEALTH, null -> listOf(days, cardio, sets)
    }
}

fun weekNote(s: WeekSummary): String? =
    if (s.metric == WeekMetric.HEAVY) "Pesadas: al 80 % de tu 1RM o más." else null

const val SHARE_HEADER = "Para compartir"
const val ADVICE_HEADER = "Para la semana que viene"
const val AVERAGE_CAPTION = "media"

/** Los dos rótulos bajo las barras; el primero es null sin comparar. */
fun weekBarsCaption(s: WeekSummary): Pair<String?, String> =
    s.previous.size.takeIf { it > 0 }?.let { "Las $it semanas de antes" } to "Esta, en ${s.metric.unit}"

// --- Historias según el objetivo ---

fun storyLabel(story: WeekStory, goal: UserGoal?): String = when (story) {
    WeekStory.COVER -> "Portada"
    WeekStory.WEEK -> "Tu semana"
    WeekStory.LEAD -> when (goal) {
        UserGoal.STRENGTH -> "Básicos"
        UserGoal.HYPERTROPHY -> "Músculos"
        UserGoal.WEIGHT_LOSS -> "Peso"
        UserGoal.HEALTH, null -> "Regularidad"
    }
    WeekStory.SECOND -> when (goal) {
        UserGoal.STRENGTH -> "Marcas"
        UserGoal.HYPERTROPHY -> "Olvidados"
        UserGoal.WEIGHT_LOSS -> "Fuerza"
        UserGoal.HEALTH, null -> "Variedad"
    }
    WeekStory.STEPS -> "Pasos"
    WeekStory.ADVICE -> "Consejo"
    WeekStory.SHARE -> "Compartir"
}

private val Muscle.part: String
    get() = when (this) {
        Muscle.CHEST -> "pecho"
        Muscle.LATS, Muscle.MIDDLE_BACK, Muscle.LOWER_BACK, Muscle.TRAPS -> "espalda"
        Muscle.SHOULDERS -> "hombros"
        Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS -> "brazos"
        Muscle.ABDOMINALS -> "abdomen"
        Muscle.NECK -> "cuello"
        else -> "piernas"
    }

private fun weightTitle(change: WeightChange) = when (change) {
    WeightChange.SAME -> "Tu peso\nse mantiene"
    WeightChange.DOWN -> "Tu peso baja\npoco a poco"
    WeightChange.DOWN_FAST -> "Tu peso\nha bajado"
    WeightChange.UP -> "Tu peso\nha subido"
}

/** El titular de la primera historia del objetivo. En salud va detrás de la cifra de días. */
fun leadTitle(s: WeekSummary): String = when (s.goal) {
    UserGoal.STRENGTH -> s.lifts.firstOrNull()?.name.orEmpty()
    UserGoal.HYPERTROPHY -> {
        val parts = s.muscles.filter { it.sets > 0 }.map { it.muscle.part }.distinct().take(2)
        "${parts.joinToString(" y ").capital()},\nlo más trabajado"
    }
    UserGoal.WEIGHT_LOSS -> s.weight?.let { weightTitle(it.change) }.orEmpty()
    UserGoal.HEALTH, null -> if (s.days == 1) "día esta\nsemana" else "días esta\nsemana"
}

/** El 1RM y el peso corporal, sin unidad y con un decimal. */
fun bigWeight(kg: Double, unit: WeightUnit): String = Fmt.num(kg * unit.perKg, 1)

/** Para quien empieza, qué es el número. */
fun oneRepMaxHint(level: Level?): String? =
    if (level == Level.BEGINNER) "1RM estimado: lo máximo que podrías levantar una vez." else null

/** La frase de la primera historia del objetivo. */
fun leadText(s: WeekSummary, unit: WeightUnit): String = when (s.goal) {
    UserGoal.STRENGTH -> s.lifts.firstOrNull()?.let { lift ->
        val diff = ((lift.oneRepMaxKg - lift.averageKg) * unit.perKg * 10).roundToInt() / 10.0
        val amount = "${Fmt.num(abs(diff), 1)} ${unit.label}"
        val against = when {
            diff > 0 -> "$amount más que tu media de 1RM estimado"
            diff < 0 -> "$amount menos que tu media de 1RM estimado"
            else -> "Igual que tu media de 1RM estimado"
        }
        // Sin saltos dentro de la serie.
        "$against, con ${Fmt.set(lift.best, unit).replace(' ', '\u00A0')}."
    }.orEmpty()
    UserGoal.HYPERTROPHY -> if (s.compared) "Series y,\nen gris, tu media" else "Series"
    UserGoal.WEIGHT_LOSS -> s.weight?.let { w ->
        val average = "La media de esta semana, con ${count(w.count, "pesada", "pesadas", feminine = true)}."
        val rest = when (w.change) {
            WeightChange.DOWN_FAST -> "Va rápido; parte suele ser agua. Ir más despacio ayuda a conservar la fuerza."
            WeightChange.UP -> "El agua y la comida mueven el peso de un día a otro."
            else -> "Cada cuadrado es una semana; los puntos son días sueltos y suben y bajan por agua y comida."
        }
        "$average $rest"
    }.orEmpty()
    UserGoal.HEALTH, null -> {
        val goal = s.weeklyDays
        when {
            goal == null -> "Cada cuadrado es un día de entreno."
            s.streak >= 2 -> "Te propusiste ${word(goal)}. Llevas ${weeks(s.streak)} seguidas llegando."
            s.streak == 1 -> "Te propusiste ${word(goal)} y has llegado."
            else -> "Te propusiste ${word(goal)}."
        }
    }
}

private fun laggingTitle(m: MuscleCount): String {
    val ratio = m.sets / m.average!!
    val how = when {
        m.sets == 0.0 -> "sin series"
        ratio in 0.4..0.6 -> "a la mitad"
        else -> "por debajo"
    }
    return "${m.muscle.label},\n$how"
}

/** El titular de la segunda historia del objetivo. */
fun secondTitle(s: WeekSummary): String = when (s.goal) {
    UserGoal.STRENGTH ->
        if (s.marks.size == 1) "Una marca\nnueva" else "${word(s.marks.size).capital()} marcas\nnuevas"
    UserGoal.HYPERTROPHY -> s.lagging.firstOrNull()?.let(::laggingTitle).orEmpty()
    UserGoal.WEIGHT_LOSS -> s.strength?.let {
        when {
            it > 1.02 -> "Tu fuerza\nsube"
            it >= 0.97 -> "Tu fuerza\nse mantiene"
            else -> "Algo menos\nde fuerza"
        }
    }.orEmpty()
    UserGoal.HEALTH, null -> when (s.types) {
        5 -> "De todo"
        4 -> "Casi de todo"
        else -> "Lo que\nhas tocado"
    }
}

/** La frase al pie de la segunda historia; null si no hace falta. */
fun secondText(s: WeekSummary): String? = when (s.goal) {
    UserGoal.STRENGTH -> null
    UserGoal.HYPERTROPHY -> {
        val others = s.lagging.drop(1)
        val first = s.lagging.firstOrNull()
        when {
            others.isNotEmpty() ->
                "También por debajo: ${others.joinToString(", ") { it.muscle.label.lowercase(Fmt.locale) }}."
            s.muscles.all { it == first || it.sets >= (it.average ?: 0.0) } -> "El resto, en tu media o por encima."
            else -> null
        }
    }
    UserGoal.WEIGHT_LOSS ->
        if (s.weight?.change == WeightChange.DOWN || s.weight?.change == WeightChange.DOWN_FAST) {
            "1RM estimado. Mantenerlo mientras bajas de peso es buena señal."
        } else {
            "1RM estimado, frente a tu media."
        }
    UserGoal.HEALTH, null -> {
        val types = if (s.types == VarietyKind.entries.size) "Los cinco tipos de trabajo."
        else "${word(s.types).capital()} de los cinco tipos de trabajo."
        val last = s.lastWeekTypes
        when (last) {
            null -> types
            s.types -> "${types.dropLast(1)}, como la semana pasada."
            1 -> "$types La semana pasada fue uno."
            else -> "$types La semana pasada fueron ${word(last)}."
        }
    }
}

fun varietyValue(v: Variety): String = when {
    v.kind == VarietyKind.CARDIO -> time(v.cardioSec.toDouble())
    v.series == 1 -> "1 serie"
    else -> "${v.series} series"
}

/** Las series de un músculo y las de siempre. */
const val SETS_NOW = "series"
const val SETS_USUAL = "sueles hacer"

fun moreMarks(n: Int): String = if (n == 1) "Y una más." else "Y ${word(n)} más."

/** El 1RM de un básico y la media, al peso: sin decimales. */
fun liftValue(kg: Double, unit: WeightUnit): String = "${Fmt.num(kg * unit.perKg, 0)} ${unit.label}"

fun liftAverage(kg: Double, unit: WeightUnit): String = "Tu media: ${liftValue(kg, unit)}"

fun markValue(mark: Mark, unit: WeightUnit): String = Fmt.set(mark.set, unit)

fun markBefore(mark: Mark, unit: WeightUnit): String = "Antes, ${Fmt.set(mark.previous, unit)}"

// --- Pasos ---

fun stepsTitle(s: WeekSteps): String {
    val usual = s.usual ?: return "Lo que\nhas andado"
    return when {
        s.average > usual * 1.05 -> "Más pasos\nque de costumbre"
        s.average < usual * 0.95 -> "Menos pasos\nque de costumbre"
        else -> "Los pasos\nde siempre"
    }
}

/** La media de antes, el día que más y con cuántos días se ha contado, si faltan. */
fun stepsText(s: WeekSteps): String {
    val data = s.days.filter { it.steps != null }
    val best = data.maxBy { it.steps!! }
    return listOfNotNull(
        s.usual?.let { "Tu media de las ${s.weeks} semanas de antes es de ${Fmt.big(it.toDouble())} al día." },
        "El ${format(best.date, "EEEE")} fue el día que más: ${Fmt.big(best.steps!!.toDouble())}.",
        "Con datos de ${data.size} días.".takeIf { data.size < s.days.size },
    ).joinToString(" ")
}

// --- Consejo ---

data class AdviceText(val title: String, val phrase: String, val detail: String)

private const val REPS_CEILING = 12

fun adviceText(tip: WeekTip, unit: WeightUnit): AdviceText = when (tip) {
    is WeekTip.EaseBack -> AdviceText(
        "Poco\na poco",
        "Llevabas ${tip.breakDays} días sin entrenar.",
        "Repite los días de esta semana y sube cuando lo notes fácil.",
    )
    WeekTip.FirstSteps -> AdviceText(
        "Repite\nsemana",
        "Ya tienes un punto de partida.",
        "Con los mismos ejercicios podrás ver cómo avanzas.",
    )
    is WeekTip.Return -> AdviceText(
        "Vuelve\na lo tuyo",
        "Sueles hacer ${days(tip.usualDays)}.",
        "No hace falta recuperar lo que faltó: basta con tus entrenos de siempre.",
    )
    is WeekTip.Stalled -> {
        val weight = tip.weightKg * unit.perKg
        val next = if (tip.reps < REPS_CEILING) {
            "${Fmt.num(weight)} ${unit.label} × ${tip.reps + 1} la próxima vez, una repetición más que la última."
        } else {
            val step = if (unit == WeightUnit.KG) 2.5 else 5.0
            "${Fmt.num(weight + step)} ${unit.label} × ${tip.reps} la próxima vez, " +
                "un poco más de peso con las mismas repeticiones."
        }
        val held = "Lleva tres semanas en ${Fmt.oneRepMax(tip.oneRepMaxKg, unit)} de 1RM estimado."
        AdviceText(tip.name, held, "Prueba con $next")
    }
    is WeekTip.MoreHeavy -> AdviceText(
        "Más series\npesadas",
        "Series pesadas: ${tip.heavy}, sueles hacer ${Fmt.num(tip.average, 0)}.",
        "Empieza por tus básicos, con el 80 % de tu 1RM o más.",
    )
    is WeekTip.Lagging -> AdviceText(
        "Más\n${tip.muscle.label.lowercase(Fmt.locale)}",
        "${tip.muscle.label}: ${Fmt.num(tip.sets, 1)} ${if (tip.sets == 1.0) "serie" else "series"}, " +
            "sueles hacer ${Fmt.num(tip.average, 0)}.",
        "Reparte unas ${tip.extra} series más entre tus días de siempre.",
    )
    is WeekTip.EaseOff -> AdviceText(
        "Afloja\nun poco",
        "Has hecho ${tip.series} series, sueles hacer ${Fmt.num(tip.average, 0)}.",
        "Vuelve a tus series de siempre y deja que el cuerpo asimile.",
    )
    WeekTip.KeepStrength -> AdviceText(
        "Cuida\nla fuerza",
        "Has movido algo menos que tu media.",
        "Intenta mantener el peso de la barra, aunque hagas menos series.",
    )
    is WeekTip.Missing -> AdviceText(
        "Algo de\n" + if (tip.kind == VarietyKind.CORE) "core" else tip.kind.label.lowercase(Fmt.locale),
        "No ha salido en ningún entreno de la semana.",
        when (tip.kind) {
            VarietyKind.CORE -> "Dos series de plancha al acabar cualquier día son suficientes para empezar."
            VarietyKind.LEGS -> "Dos series de sentadillas cualquier día son suficientes para empezar."
            VarietyKind.PUSH -> "Dos series de flexiones cualquier día son suficientes para empezar."
            VarietyKind.PULL -> "Dos series de remo cualquier día son suficientes para empezar."
            VarietyKind.CARDIO -> "Diez minutos al acabar cualquier día son suficientes para empezar."
        },
    )
    is WeekTip.KeepGoing -> AdviceText(
        "Sigue\nasí",
        "${days(tip.days).capital()} y todo en su sitio.",
        "No hace falta cambiar nada: repite lo que estás haciendo.",
    )
    is WeekTip.Again -> AdviceText(
        "Repite\nsemana",
        if (tip.strengthHeld) "${days(tip.days).capital()} y la fuerza en su sitio."
        else "${days(tip.days).capital()} esta semana.",
        "No hace falta añadir nada. Si una semana salen menos días, también vale.",
    )
}

// --- Inicio y semanas anteriores ---

fun bannerCaption(start: LocalDate): String = "Tu resumen, ${weekRangeShort(start)}"

fun weekListDetail(days: Int, series: Int): String =
    "$days ${if (days == 1) "día" else "días"} · $series ${if (series == 1) "serie" else "series"}"

// --- Compartir ---

data class ShareFigure(val value: String, val label: String)

/** Tres cifras para la imagen. El peso corporal no sale nunca. */
fun shareFigures(s: WeekSummary, unit: WeightUnit): List<ShareFigure> {
    fun figure(n: Int, one: String, many: String) = ShareFigure(n.toString(), if (n == 1) one else many)
    val sets = s.current.series.toInt()
    val days = figure(s.days, "día", "días")
    val series = figure(sets, "serie", "series")
    val minutes = figure((s.current.timeSec / 60).roundToInt(), "minuto", "minutos")
    val volume = ShareFigure(Fmt.big(s.current.volumeKg * unit.perKg), "${unit.label} movidos")
    return when (s.goal) {
        UserGoal.HYPERTROPHY -> listOf(days, series, volume)
        UserGoal.STRENGTH -> {
            val lift = s.lifts.firstOrNull()?.let {
                ShareFigure(bigWeight(it.oneRepMaxKg, unit), "${unit.label} en ${it.name.lowercase(Fmt.locale)}")
            }
            val marks = s.marks.size.takeIf { it > 0 }?.let { figure(it, "marca", "marcas") }
            val heavy = s.current.heavy.toInt().takeIf { it > 0 }
                ?.let { figure(it, "serie pesada", "series pesadas") }
            listOfNotNull(lift, marks, heavy, days, series, volume).take(3)
        }
        UserGoal.WEIGHT_LOSS -> {
            val cardio = (s.current.cardioSec / 60).roundToInt()
            listOf(days, series, if (cardio > 0) ShareFigure(cardio.toString(), "min de cardio") else minutes)
        }
        UserGoal.HEALTH, null -> listOf(days, minutes, ShareFigure("${s.types} de 5", "tipos"))
    }
}

fun shareNote(goal: UserGoal?): String =
    if (goal == UserGoal.WEIGHT_LOSS) "Tu peso corporal nunca sale en la imagen." else "Se comparte solo esta imagen."
