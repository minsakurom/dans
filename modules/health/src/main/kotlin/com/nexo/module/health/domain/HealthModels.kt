package com.nexo.module.health.domain

/** Nivel de actualidad de un dato de salud mostrado en la interfaz. */
enum class DataFreshness {
    LIVE,
    RECENT,
    HISTORICAL,
    UNAVAILABLE,
}

/** Origen técnico del dato para diferenciar lecturas de sensor frente a estimaciones. */
enum class DataOrigin {
    SENSOR,
    ESTIMATED,
    UNAVAILABLE,
}

/** Medición puntual de frecuencia cardíaca validada. */
data class HeartRateSample(
    val bpm: Int,
    val timestampMillis: Long,
    val origin: DataOrigin = DataOrigin.SENSOR,
)

/** Estado actual de la vista de frecuencia cardíaca. */
data class HeartRateSnapshot(
    val bpm: Int? = null,
    val timestampMillis: Long? = null,
    val freshness: DataFreshness = DataFreshness.UNAVAILABLE,
    val origin: DataOrigin = DataOrigin.UNAVAILABLE,
    val sensorSupported: Boolean = false,
    val permissionGranted: Boolean = false,
    val isMeasuring: Boolean = false,
)

/** Resumen de actividad diaria actual o más reciente. */
data class ActivitySnapshot(
    val steps: Int? = null,
    val stepsOrigin: DataOrigin = DataOrigin.UNAVAILABLE,
    val distanceMeters: Double? = null,
    val distanceOrigin: DataOrigin = DataOrigin.UNAVAILABLE,
    val activeMinutes: Int? = null,
    val activeMinutesOrigin: DataOrigin = DataOrigin.UNAVAILABLE,
    val freshness: DataFreshness = DataFreshness.UNAVAILABLE,
    val dateKey: String = "",
    val lastUpdatedMillis: Long? = null,
)

/** Resumen persistido por día (clave ISO `yyyy-MM-dd`). */
data class DailyHealthSummary(
    val dateKey: String,
    val steps: Int? = null,
    val stepsOrigin: DataOrigin = DataOrigin.UNAVAILABLE,
    val distanceMeters: Double? = null,
    val distanceOrigin: DataOrigin = DataOrigin.UNAVAILABLE,
    val activeMinutes: Int? = null,
    val lastHeartRateBpm: Int? = null,
    val lastHeartRateTimestampMillis: Long? = null,
)

data class HealthReminderConfig(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60,
)

data class HealthModulePreferences(
    val passiveTrackingEnabled: Boolean = true,
    val reminder: HealthReminderConfig = HealthReminderConfig(),
    val strideLengthMeters: Double = 0.72,
)

enum class HealthServicesStatus {
    AVAILABLE,
    PARTIAL,
    PERMISSION_REQUIRED,
    UNAVAILABLE,
    MODULE_DISABLED,
}

enum class InsightCategory {
    TREND,
    COMPARISON,
    MOVEMENT,
    REMINDER,
    NOTICE,
}

/** Observación descriptiva no médica generada localmente. */
data class HealthInsight(
    val id: String,
    val title: String,
    val message: String,
    val category: InsightCategory,
)
