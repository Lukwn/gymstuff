package dev.appgym.data.repo

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dev.appgym.domain.DaySteps
import dev.appgym.domain.WeightEntry
import dev.appgym.domain.isPhoneOrigin
import dev.appgym.domain.lastWeek
import dev.appgym.domain.withoutMidnightCopies
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class HealthStatus { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

data class StepsWeek(val days: List<DaySteps>, val origins: List<String>)

/** Lo que enseña Inicio. null = sin permiso o sin dato. */
data class HealthGlance(val steps: List<DaySteps>?, val weight: WeightEntry?)

/** Lectura de Health Connect. No guarda nada en disco ni escribe allí. */
class HealthRepo(private val context: Context) {
    /** Solo se puede crear si [status] es AVAILABLE. */
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    private val _glance = MutableStateFlow<HealthGlance?>(null)
    /** El último vistazo, solo en memoria para que Inicio no dé saltos al volver. */
    val glance = _glance.asStateFlow()
    private val glancing = Mutex()

    /** Nunca pide permisos; si una lectura falla se queda lo anterior. */
    suspend fun refreshGlance() = glancing.withLock {
        if (status() != HealthStatus.AVAILABLE) {
            _glance.value = null
            return@withLock
        }
        val permissions = keeping(null) { granted() } ?: return@withLock
        if (STEPS !in permissions && WEIGHT !in permissions) {
            _glance.value = null
            return@withLock
        }
        val old = _glance.value
        _glance.value = HealthGlance(
            if (STEPS in permissions) keeping(old?.steps) { steps().days } else null,
            if (WEIGHT in permissions) keeping(old?.weight) { latestWeight(HISTORY in permissions) } else null,
        )
    }

    private suspend fun <T> keeping(old: T, read: suspend () -> T): T = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("HealthRepo", "No se pudo leer para Inicio", e)
        old
    }

    fun status(): HealthStatus = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthStatus.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NEEDS_UPDATE
        else -> HealthStatus.UNAVAILABLE
    }

    suspend fun granted(): Set<String> = client.permissionController.getGrantedPermissions()

    /** Si esta versión de Health Connect deja pedir los datos de hace más de 30 días. */
    fun historyAvailable(): Boolean =
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    /** Los últimos 7 días, hoy incluido. Sin filtro de origen, para que entren los pasos del móvil sin duplicarse. */
    suspend fun steps(): StepsWeek {
        val today = LocalDate.now()
        // Por periodos solo admite hora local. El final es mañana para que el último tramo sea el día entero.
        val groups = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(today.minusDays(6).atStartOfDay(), today.plusDays(1).atStartOfDay()),
                timeRangeSlicer = Period.ofDays(1),
            )
        )
        val data = groups.mapNotNull { group ->
            group.result[StepsRecord.COUNT_TOTAL]?.let { group.startTime.toLocalDate() to it }
        }.toMap()
        val origins = groups.flatMap { it.result.dataOrigins }.map { it.packageName }.distinct()
        return StepsWeek(lastWeek(today, data), origins.map(::originName).distinct().sorted())
    }

    /** Del más reciente al más antiguo. */
    suspend fun weights(history: Boolean): List<WeightEntry> {
        val range = weightRange(history)
        val names = mutableMapOf<String, String>()
        val entries = mutableListOf<WeightEntry>()
        var token: String? = null
        do {
            val page = client.readRecords(
                ReadRecordsRequest(WeightRecord::class, range, ascendingOrder = false, pageToken = token)
            )
            page.records.forEach { entries += entry(it, names) }
            token = page.pageToken
        } while (!token.isNullOrEmpty())
        return withoutMidnightCopies(entries, ZoneId.systemDefault())
    }

    /** Una sola página corta: basta para el último y su posible copia de las 00:00. */
    private suspend fun latestWeight(history: Boolean): WeightEntry? {
        val page = client.readRecords(
            ReadRecordsRequest(WeightRecord::class, weightRange(history), ascendingOrder = false, pageSize = 5)
        )
        val names = mutableMapOf<String, String>()
        return withoutMidnightCopies(page.records.map { entry(it, names) }, ZoneId.systemDefault()).firstOrNull()
    }

    /** Sin [history], solo 30 días: pedir más da error. */
    private fun weightRange(history: Boolean): TimeRangeFilter {
        val now = Instant.now()
        return if (history) TimeRangeFilter.before(now)
        else TimeRangeFilter.between(now - Duration.ofDays(30).minusMinutes(5), now)
    }

    private fun entry(record: WeightRecord, names: MutableMap<String, String>): WeightEntry {
        val origin = record.metadata.dataOrigin.packageName
        return WeightEntry(
            record.metadata.id,
            record.weight.inKilograms,
            record.time.toEpochMilli(),
            origin,
            names.getOrPut(origin) { originName(origin) },
        )
    }

    private fun originName(packageName: String): String {
        if (isPhoneOrigin(packageName)) return "Este móvil"
        val manager = context.packageManager
        return try {
            manager.getApplicationInfo(packageName, 0).loadLabel(manager).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    companion object {
        val STEPS = HealthPermission.getReadPermission(StepsRecord::class)
        val WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)
        const val HISTORY = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
    }
}
