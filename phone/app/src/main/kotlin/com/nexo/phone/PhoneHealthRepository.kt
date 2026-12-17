package com.nexo.phone

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.Period
import java.time.ZoneId

data class HeartRateReading(
    val beatsPerMinute: Int,
    val time: Instant,
    val sourcePackage: String,
    val deviceType: Int?,
)

data class PhoneHealthSummary(
    val canReadSteps: Boolean,
    val canReadDistance: Boolean,
    val canReadHeartRate: Boolean,
    val stepsToday: Long?,
    val distanceTodayMeters: Double?,
    val latestHeartRate: HeartRateReading?,
    val weeklySteps: WeeklyActivitySummary?,
)

sealed interface PhoneHealthReadResult {
    data class Available(val summary: PhoneHealthSummary) : PhoneHealthReadResult
    data object NoPermissions : PhoneHealthReadResult
    data object PermissionRevoked : PhoneHealthReadResult
    data object Failed : PhoneHealthReadResult
}

/** Local, read-only Health Connect repository. Health records never enter the watch sync protocol. */
class PhoneHealthRepository(context: Context) {
    private val appContext = context.applicationContext

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
    )

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(appContext)

    suspend fun readSummary(): PhoneHealthReadResult {
        if (sdkStatus() != HealthConnectClient.SDK_AVAILABLE) return PhoneHealthReadResult.Failed
        return try {
            val client = HealthConnectClient.getOrCreate(appContext)
            val granted = client.permissionController.getGrantedPermissions()
            val canReadSteps = HealthPermission.getReadPermission(StepsRecord::class) in granted
            val canReadDistance = HealthPermission.getReadPermission(DistanceRecord::class) in granted
            val canReadHeartRate = HealthPermission.getReadPermission(HeartRateRecord::class) in granted
            if (!canReadSteps && !canReadDistance && !canReadHeartRate) return PhoneHealthReadResult.NoPermissions

            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val today = now.atZone(zone).toLocalDate()
            val startOfDay = today.atStartOfDay(zone).toInstant()
            val metrics = buildSet {
                if (canReadSteps) add(StepsRecord.COUNT_TOTAL)
                if (canReadDistance) add(DistanceRecord.DISTANCE_TOTAL)
            }
            val aggregate = if (metrics.isNotEmpty()) {
                client.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(startOfDay, now)))
            } else null
            val history = if (canReadSteps) {
                client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(
                            today.minusDays(13).atStartOfDay(),
                            now.atZone(zone).toLocalDateTime(),
                        ),
                        timeRangeSlicer = Period.ofDays(1),
                    ),
                )
            } else emptyList()
            val dailySteps = history.associate { it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }
            val heartRecords = if (canReadHeartRate) {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = HeartRateRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(now.minusSeconds(24 * 60 * 60), now),
                        ascendingOrder = false,
                        pageSize = 1,
                    ),
                ).records
            } else emptyList()
            val latestHeartRate = heartRecords.firstOrNull()?.let { record ->
                record.samples.maxByOrNull { it.time }?.let { sample ->
                    HeartRateReading(
                        beatsPerMinute = sample.beatsPerMinute.toInt(),
                        time = sample.time,
                        sourcePackage = record.metadata.dataOrigin.packageName,
                        deviceType = record.metadata.device?.type,
                    )
                }
            }
            PhoneHealthReadResult.Available(
                PhoneHealthSummary(
                    canReadSteps = canReadSteps,
                    canReadDistance = canReadDistance,
                    canReadHeartRate = canReadHeartRate,
                    stepsToday = aggregate?.get(StepsRecord.COUNT_TOTAL),
                    distanceTodayMeters = aggregate?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters,
                    latestHeartRate = latestHeartRate,
                    weeklySteps = if (canReadSteps) compareWeeklySteps(dailySteps, today) else null,
                ),
            )
        } catch (_: SecurityException) {
            PhoneHealthReadResult.PermissionRevoked
        } catch (_: Exception) {
            PhoneHealthReadResult.Failed
        }
    }

    companion object {
        fun deviceLabel(type: Int?): String = when (type) {
            Device.TYPE_WATCH -> "reloj"
            Device.TYPE_PHONE -> "teléfono"
            else -> "sin indicar"
        }
    }
}
