package dev.appgym.domain

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class CopyRef(val id: String, val createdAt: Long)

/** Copias de Drive que sobran: se quedan las [keep] más recientes y la última de cada mes. */
fun expiredCopies(copies: List<CopyRef>, zone: ZoneId, keep: Int = 10): List<CopyRef> {
    val sorted = copies.sortedByDescending { it.createdAt }
    val monthly = sorted.distinctBy { YearMonth.from(Instant.ofEpochMilli(it.createdAt).atZone(zone)) }
    val kept = (sorted.take(keep) + monthly).mapTo(HashSet()) { it.id }
    return sorted.filter { it.id !in kept }
}

const val DRIVE_WARN_AFTER = 3

/** [missed]: entrenos terminados desde la última copia subida, contando el que se está subiendo. */
fun shouldWarnDrive(missed: Int) = missed > DRIVE_WARN_AFTER
