package dev.appgym.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToLong

/** [steps] null = no hay datos de ese día, que no es lo mismo que 0. */
data class DaySteps(val date: LocalDate, val steps: Long?)

/** Los 7 días que acaban en [today], del más antiguo al más reciente, aunque falten en [data]. */
fun lastWeek(today: LocalDate, data: Map<LocalDate, Long>): List<DaySteps> =
    (6L downTo 0L).map { today.minusDays(it) }.map { DaySteps(it, data[it]) }

/** Lo que cuenta el propio móvil: el sufijo del paquete sintético cambia con cada dispositivo. */
fun isPhoneOrigin(packageName: String): Boolean =
    packageName == "android" || packageName.startsWith("com.android.healthconnect.phone.")

/** [average] es de los días completos con datos: hoy está a medias y no cuenta. */
data class StepsSummary(val average: Long?, val best: DaySteps?, val total: Long)

fun summarize(days: List<DaySteps>, today: LocalDate): StepsSummary {
    val data = days.filter { it.steps != null }
    val complete = data.filter { it.date < today }.mapNotNull { it.steps }
    return StepsSummary(
        average = if (complete.isEmpty()) null else complete.average().roundToLong(),
        best = data.maxByOrNull { it.steps!! },
        total = data.sumOf { it.steps!! },
    )
}

/** [packageName] identifica el origen; [origin] es su nombre para enseñarlo. */
data class WeightEntry(val id: String, val kg: Double, val time: Long, val packageName: String, val origin: String)

/**
 * Google Fit escribe cada peso dos veces: a su hora y a las 00:00 locales del mismo día. Se quita la copia de las 00:00
 * solo si existe la otra.
 */
fun withoutMidnightCopies(entries: List<WeightEntry>, zone: ZoneId): List<WeightEntry> {
    fun at(e: WeightEntry) = Instant.ofEpochMilli(e.time).atZone(zone)
    fun midnight(e: WeightEntry) = at(e).toLocalTime() == LocalTime.MIDNIGHT
    fun key(e: WeightEntry) = e.packageName to at(e).toLocalDate()
    val timed = entries.filterNot(::midnight).groupBy(::key)
    return entries.filterNot { e -> midnight(e) && timed[key(e)].orEmpty().any { abs(it.kg - e.kg) <= 0.01 + 1e-9 } }
}
