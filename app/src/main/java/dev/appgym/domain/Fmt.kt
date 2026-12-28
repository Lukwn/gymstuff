package dev.appgym.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class WeightUnit(val label: String, val perKg: Double) { KG("kg", 1.0), LB("lb", 2.2046226218) }

/** Formato y lectura de valores. Todo lo guardado está en kg, m, cm y s. */
object Fmt {
    val locale: Locale = Locale.forLanguageTag("es-ES")
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** 60 → "60", 62.5 → "62,5", 27.21552 → "27,22". */
    fun num(v: Double, decimals: Int = 2): String {
        val p = generateSequence(1.0) { it * 10 }.elementAt(decimals)
        val r = round(v * p) / p
        if (abs(r - round(r)) < 1e-9) return String.format(locale, "%.0f", r)
        return String.format(locale, "%.${decimals}f", r).trimEnd('0')
    }

    /** Miles con punto, sin decimales: 12.450. */
    fun big(v: Double): String = String.format(locale, "%,.0f", v)

    /** Admite coma o punto decimal. */
    fun parse(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    fun weight(kg: Double, unit: WeightUnit, withUnit: Boolean = true): String =
        num(kg * unit.perKg) + if (withUnit) " ${unit.label}" else ""

    fun volume(kg: Double, unit: WeightUnit): String = "${big(kg * unit.perKg)} ${unit.label}"

    fun oneRepMax(kg: Double, unit: WeightUnit): String = num(kg * unit.perKg, 1) + " " + unit.label

    /** "+2,5 kg", "−1 rep", "+1:30". */
    fun diff(d: SetDiff, unit: WeightUnit): String {
        val sign = if (d.amount < 0) "−" else "+"
        val v = abs(d.amount)
        return sign + when (d.metric) {
            Metric.WEIGHT -> weight(v, unit)
            Metric.REPS -> num(v) + if (v == 1.0) " rep" else " reps"
            Metric.TIME -> if (v < 60) "${num(v, 0)} s" else clock(round(v).toLong())
            Metric.DISTANCE -> distance(v)
            Metric.ONE_REP_MAX, Metric.VOLUME -> num(v)
        }
    }

    fun toKg(value: Double, unit: WeightUnit): Double = value / unit.perKg

    /** 95 → "1:35", 3725 → "1:02:05". */
    fun clock(totalSec: Long): String {
        val s = abs(totalSec)
        val sign = if (totalSec < 0) "-" else ""
        val h = s / 3600
        return if (h > 0) "$sign%d:%02d:%02d".format(h, s % 3600 / 60, s % 60) else "$sign%d:%02d".format(s / 60, s % 60)
    }

    /** 4500 → "1 h 15 min". */
    fun duration(totalSec: Long): String {
        val min = totalSec / 60
        return when {
            min < 1 -> "$totalSec s"
            min < 60 -> "$min min"
            min % 60 == 0L -> "${min / 60} h"
            else -> "${min / 60} h ${min % 60} min"
        }
    }

    fun distance(m: Double): String = if (m >= 1000) "${num(m / 1000)} km" else "${num(m, 0)} m"

    fun localDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun date(millis: Long, pattern: String): String =
        DateTimeFormatter.ofPattern(pattern, locale).format(Instant.ofEpochMilli(millis).atZone(zone))

    /** "vie, 25 dic"; añade el año si no es el actual. */
    fun day(millis: Long): String {
        val pattern = if (localDate(millis).year == LocalDate.now().year) "EEE, d MMM" else "EEE, d MMM yyyy"
        return date(millis, pattern)
    }

    fun time(millis: Long): String = date(millis, "HH:mm")

    /** Resumen de una serie: "60 kg × 10", "12 reps", "5:00 · 1,2 km". */
    fun set(s: SetValues, unit: WeightUnit): String {
        val parts = buildList {
            val w = s.weightKg
            val r = s.reps
            when {
                w != null && r != null -> add("${weight(w, unit)} × ${num(r)}")
                w != null -> add(weight(w, unit))
                r != null -> add("${num(r)} reps")
            }
            s.timeSec?.let { add(clock(it.toLong())) }
            s.distanceM?.let { add(distance(it)) }
        }
        return parts.joinToString(" · ").ifEmpty { "—" }
    }

    /** Una serie o un grupo: "40 kg × 9 + 40 kg × 9". */
    fun group(sets: List<SetValues>, unit: WeightUnit): String = sets.joinToString(" + ") { set(it, unit) }

    /** Las series de un ejercicio, con los grupos unidos. */
    fun sets(sets: List<SetValues>, unit: WeightUnit): String = sets.bySeries().joinToString("   ") { series -> series.joinToString(" + ") { set(it, unit).replace(' ', '\u00A0') } }
}
