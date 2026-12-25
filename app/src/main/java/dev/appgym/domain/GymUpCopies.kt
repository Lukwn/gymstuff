package dev.appgym.domain

import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId

/** Orden de las copias de GymUp usando solo sus metadatos, sin descargarlas. */
object GymUpCopies {
    class Info(val name: String, val modified: Long)

    private val DATE = Regex("""(?<!\d)(\d{4})\.(\d{2})\.(\d{2})-(\d{2})\.(\d{2})\.(\d{2})(?!\d)""")

    /** Fecha "yyyy.MM.dd-HH.mm.ss" que GymUp pone en el nombre; null si no la hay o no es válida. */
    fun nameDate(name: String, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val match = DATE.find(name) ?: return null
        val (year, month, day, hour, minute, second) = match.destructured
        return try {
            LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt(), second.toInt())
                .atZone(zone).toInstant().toEpochMilli()
        } catch (e: DateTimeException) {
            null
        }
    }

    /** La más reciente primero: por la fecha del nombre o, si no la tiene, la de modificación. */
    fun <T> newestFirst(copies: List<T>, info: (T) -> Info, zone: ZoneId = ZoneId.systemDefault()): List<T> =
        copies.map { copy -> info(copy).let { Triple(copy, nameDate(it.name, zone) ?: it.modified, it.name) } }
            .sortedWith(compareByDescending<Triple<T, Long, String>> { it.second }.thenByDescending { it.third })
            .map { it.first }
}
