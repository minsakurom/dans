package com.nexo.module.health.data

import com.nexo.core.contracts.module.ModuleScopedStorage
import com.nexo.module.health.domain.DataOrigin
import com.nexo.module.health.domain.DailyHealthSummary
import com.nexo.module.health.domain.HealthHistoryRepository
import com.nexo.module.health.domain.HealthModulePreferences
import com.nexo.module.health.domain.HealthReminderConfig
import com.nexo.module.health.domain.HeartRateSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Persistencia local de Nexo Health sobre [ModuleScopedStorage].
 *
 * Usa un formato compacto delimitado por líneas y `|` para no introducir dependencias de
 * serialización ni superar el límite de 8.192 caracteres de `ModuleScopedStorage`.
 */
class HealthLocalRepository : HealthHistoryRepository {

    private val mutex = Mutex()
    private var storage: ModuleScopedStorage? = null

    private val _history = MutableStateFlow<List<DailyHealthSummary>>(emptyList())
    override val history: StateFlow<List<DailyHealthSummary>> = _history.asStateFlow()

    private val _heartRateHistory = MutableStateFlow<List<HeartRateSample>>(emptyList())
    override val heartRateHistory: StateFlow<List<HeartRateSample>> = _heartRateHistory.asStateFlow()

    private val _preferences = MutableStateFlow(HealthModulePreferences())
    override val preferences: StateFlow<HealthModulePreferences> = _preferences.asStateFlow()

    override suspend fun bindStorage(storage: ModuleScopedStorage) {
        mutex.withLock {
            this.storage = storage
            val rawHistory = storage.getString(KEY_DAILY_HISTORY)
            val rawHr = storage.getString(KEY_HR_HISTORY)
            val rawPrefs = storage.getString(KEY_PREFS)

            _history.value = parseDailyHistory(rawHistory)
            _heartRateHistory.value = parseHrHistory(rawHr)
            _preferences.value = parsePreferences(rawPrefs)
        }
    }

    override suspend fun unbind() {
        mutex.withLock {
            storage = null
        }
    }

    override suspend fun recordHeartRate(sample: HeartRateSample) {
        if (sample.bpm <= 0) return
        mutex.withLock {
            val updated = (listOf(sample) + _heartRateHistory.value)
                .distinctBy { it.timestampMillis to it.bpm }
                .sortedByDescending { it.timestampMillis }
                .take(MAX_HR_SAMPLES)
            _heartRateHistory.value = updated
            storage?.putString(KEY_HR_HISTORY, encodeHrHistory(updated))
        }
    }

    override suspend fun upsertDailySummary(summary: DailyHealthSummary) {
        if (summary.dateKey.isBlank()) return
        mutex.withLock {
            val current = _history.value.toMutableList()
            val idx = current.indexOfFirst { it.dateKey == summary.dateKey }
            if (idx >= 0) {
                current[idx] = summary
            } else {
                current.add(summary)
            }
            val normalized = current
                .sortedByDescending { it.dateKey }
                .take(MAX_DAILY_SUMMARIES)
            _history.value = normalized
            storage?.putString(KEY_DAILY_HISTORY, encodeDailyHistory(normalized))
        }
    }

    override suspend fun updatePreferences(
        transform: (HealthModulePreferences) -> HealthModulePreferences,
    ) {
        mutex.withLock {
            val updated = transform(_preferences.value)
            _preferences.value = updated
            storage?.putString(KEY_PREFS, encodePreferences(updated))
        }
    }

    override suspend fun clearAllData() {
        mutex.withLock {
            storage?.remove(KEY_DAILY_HISTORY)
            storage?.remove(KEY_HR_HISTORY)
            storage?.remove(KEY_PREFS)
            _history.value = emptyList()
            _heartRateHistory.value = emptyList()
            _preferences.value = HealthModulePreferences()
        }
    }

    private fun encodeDailyHistory(items: List<DailyHealthSummary>): String =
        items.joinToString("\n") { s ->
            listOf(
                s.dateKey,
                s.steps?.toString().orEmpty(),
                s.stepsOrigin.name,
                s.distanceMeters?.let { "%.1f".format(java.util.Locale.US, it) }.orEmpty(),
                s.distanceOrigin.name,
                s.activeMinutes?.toString().orEmpty(),
                s.lastHeartRateBpm?.toString().orEmpty(),
                s.lastHeartRateTimestampMillis?.toString().orEmpty(),
            ).joinToString("|")
        }

    private fun parseDailyHistory(raw: String?): List<DailyHealthSummary> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split('|')
                if (parts.size < 8 || parts[0].isBlank()) return@mapNotNull null
                DailyHealthSummary(
                    dateKey = parts[0],
                    steps = parts[1].toIntOrNull(),
                    stepsOrigin = parseOrigin(parts[2]),
                    distanceMeters = parts[3].toDoubleOrNull(),
                    distanceOrigin = parseOrigin(parts[4]),
                    activeMinutes = parts[5].toIntOrNull(),
                    lastHeartRateBpm = parts[6].toIntOrNull(),
                    lastHeartRateTimestampMillis = parts[7].toLongOrNull(),
                )
            }
            .sortedByDescending { it.dateKey }
            .take(MAX_DAILY_SUMMARIES)
            .toList()
    }

    private fun encodeHrHistory(items: List<HeartRateSample>): String =
        items.joinToString("\n") { sample ->
            "${sample.bpm}|${sample.timestampMillis}|${sample.origin.name}"
        }

    private fun parseHrHistory(raw: String?): List<HeartRateSample> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split('|')
                if (parts.size < 3) return@mapNotNull null
                val bpm = parts[0].toIntOrNull() ?: return@mapNotNull null
                val ts = parts[1].toLongOrNull() ?: return@mapNotNull null
                if (bpm <= 0) return@mapNotNull null
                HeartRateSample(
                    bpm = bpm,
                    timestampMillis = ts,
                    origin = parseOrigin(parts[2]),
                )
            }
            .sortedByDescending { it.timestampMillis }
            .take(MAX_HR_SAMPLES)
            .toList()
    }

    private fun encodePreferences(prefs: HealthModulePreferences): String =
        "${prefs.passiveTrackingEnabled}|${prefs.reminder.enabled}|${prefs.reminder.intervalMinutes}|${prefs.strideLengthMeters}"

    private fun parsePreferences(raw: String?): HealthModulePreferences {
        if (raw.isNullOrBlank()) return HealthModulePreferences()
        val parts = raw.split('|')
        if (parts.size < 4) return HealthModulePreferences()
        return HealthModulePreferences(
            passiveTrackingEnabled = parts[0].toBooleanStrictOrNull() ?: true,
            reminder = HealthReminderConfig(
                enabled = parts[1].toBooleanStrictOrNull() ?: false,
                intervalMinutes = (parts[2].toIntOrNull() ?: 60).coerceIn(15, 240),
            ),
            strideLengthMeters = (parts[3].toDoubleOrNull() ?: 0.72).coerceIn(0.4, 1.2),
        )
    }

    private fun parseOrigin(raw: String): DataOrigin =
        DataOrigin.entries.firstOrNull { it.name == raw } ?: DataOrigin.UNAVAILABLE

    private companion object {
        const val KEY_DAILY_HISTORY = "daily_history"
        const val KEY_HR_HISTORY = "hr_history"
        const val KEY_PREFS = "prefs"
        const val MAX_DAILY_SUMMARIES = 14
        const val MAX_HR_SAMPLES = 20
    }
}
