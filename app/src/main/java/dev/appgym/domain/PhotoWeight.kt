package dev.appgym.domain

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val MAX_DAYS = 7L

/** El más cercano en días de calendario y, a igualdad, en hora; null si queda a más de una semana. */
fun <T> closestByDate(items: List<T>, millis: Long, zone: ZoneId = ZoneId.systemDefault(), time: (T) -> Long): T? {
    fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val target = date(millis)
    fun days(item: T) = abs(ChronoUnit.DAYS.between(target, date(time(item))))
    return items.minWithOrNull(compareBy<T> { days(it) }.thenBy { abs(time(it) - millis) })?.takeIf { days(it) <= MAX_DAYS }
}
