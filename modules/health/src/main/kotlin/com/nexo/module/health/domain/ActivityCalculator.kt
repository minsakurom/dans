package com.nexo.module.health.domain

import kotlin.math.roundToInt

/** Cálculos puros de actividad diaria y consolidación de resúmenes sin doble conteo. */
object ActivityCalculator {

    private const val STEPS_PER_ACTIVE_MINUTE = 100.0

    fun estimateDistanceMeters(steps: Int, strideMeters: Double): Double {
        if (steps <= 0 || strideMeters <= 0.0 || strideMeters.isNaN()) {
            return 0.0
        }
        return steps * strideMeters
    }

    fun estimateActiveMinutes(steps: Int): Int {
        if (steps <= 0) {
            return 0
        }
        return (steps / STEPS_PER_ACTIVE_MINUTE).roundToInt()
    }

    fun mergeDailySummary(
        existing: DailyHealthSummary?,
        activity: ActivitySnapshot,
        latestHr: HeartRateSample?,
    ): DailyHealthSummary {
        val resolvedDateKey = activity.dateKey.ifBlank { existing?.dateKey.orEmpty() }
        val sameDayExisting = existing?.takeIf {
            activity.dateKey.isBlank() || it.dateKey == activity.dateKey
        }

        val (mergedSteps, mergedStepsOrigin) = pickMonotonicWithOrigin(
            existingValue = sameDayExisting?.steps,
            existingOrigin = sameDayExisting?.stepsOrigin ?: DataOrigin.UNAVAILABLE,
            incomingValue = activity.steps,
            incomingOrigin = activity.stepsOrigin,
        )

        val (mergedDistance, mergedDistanceOrigin) = pickMonotonicWithOrigin(
            existingValue = sameDayExisting?.distanceMeters,
            existingOrigin = sameDayExisting?.distanceOrigin ?: DataOrigin.UNAVAILABLE,
            incomingValue = activity.distanceMeters,
            incomingOrigin = activity.distanceOrigin,
        )

        val mergedActiveMinutes = maxNullableInt(
            sameDayExisting?.activeMinutes,
            activity.activeMinutes,
        )

        val useIncomingHr = latestHr != null && (
            sameDayExisting?.lastHeartRateTimestampMillis == null ||
                latestHr.timestampMillis >= sameDayExisting.lastHeartRateTimestampMillis
            )

        val mergedHrBpm = if (useIncomingHr) latestHr?.bpm else sameDayExisting?.lastHeartRateBpm
        val mergedHrTimestamp = if (useIncomingHr) {
            latestHr?.timestampMillis
        } else {
            sameDayExisting?.lastHeartRateTimestampMillis
        }

        return DailyHealthSummary(
            dateKey = resolvedDateKey,
            steps = mergedSteps,
            stepsOrigin = mergedStepsOrigin,
            distanceMeters = mergedDistance,
            distanceOrigin = mergedDistanceOrigin,
            activeMinutes = mergedActiveMinutes,
            lastHeartRateBpm = mergedHrBpm,
            lastHeartRateTimestampMillis = mergedHrTimestamp,
        )
    }

    private fun <T : Comparable<T>> pickMonotonicWithOrigin(
        existingValue: T?,
        existingOrigin: DataOrigin,
        incomingValue: T?,
        incomingOrigin: DataOrigin,
    ): Pair<T?, DataOrigin> {
        if (existingValue == null && incomingValue == null) {
            return null to DataOrigin.UNAVAILABLE
        }
        if (existingValue == null) {
            return incomingValue to incomingOrigin
        }
        if (incomingValue == null) {
            return existingValue to existingOrigin
        }
        val comparison = incomingValue.compareTo(existingValue)
        return when {
            comparison > 0 -> incomingValue to incomingOrigin
            comparison == 0 && incomingOrigin != DataOrigin.UNAVAILABLE -> incomingValue to incomingOrigin
            else -> existingValue to existingOrigin
        }
    }

    private fun maxNullableInt(a: Int?, b: Int?): Int? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }
}
