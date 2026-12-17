package com.nexo.module.health.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/** Motor puro de observaciones descriptivas y no médicas sobre actividad diaria. */
object HealthInsightsEngine {

    private const val TREND_THRESHOLD_RATIO = 0.10

    fun generate(
        today: ActivitySnapshot,
        history: List<DailyHealthSummary>,
        preferences: HealthModulePreferences,
    ): List<HealthInsight> {
        val insights = mutableListOf<HealthInsight>()

        val orderedStepsHistory = history
            .filter { it.steps != null }
            .sortedBy { it.dateKey }

        buildComparisonInsight(today, orderedStepsHistory)?.let(insights::add)
        buildTrendInsight(orderedStepsHistory)?.let(insights::add)
        buildMovementInsight(today)?.let(insights::add)
        buildReminderInsight(preferences)?.let(insights::add)

        val hasActivityData = insights.any {
            it.category == InsightCategory.COMPARISON ||
                it.category == InsightCategory.TREND ||
                it.category == InsightCategory.MOVEMENT
        }
        insights += buildNoticeInsight(hasActivityData = hasActivityData)

        return insights
    }

    private fun buildComparisonInsight(
        today: ActivitySnapshot,
        orderedStepsHistory: List<DailyHealthSummary>,
    ): HealthInsight? {
        val recentWeek = orderedStepsHistory.takeLast(7)
        if (recentWeek.size < 2) {
            return null
        }

        val weeklyAverage = recentWeek.mapNotNull { it.steps }.average().roundToInt()
        val todaySteps = today.steps

        val message = if (todaySteps != null) {
            val diff = todaySteps - weeklyAverage
            when {
                diff > 0 -> "Hoy registras $todaySteps pasos, $diff pasos por encima de tu promedio reciente de $weeklyAverage pasos diarios."
                diff < 0 -> "Hoy registras $todaySteps pasos, ${abs(diff)} pasos por debajo de tu promedio reciente de $weeklyAverage pasos diarios."
                else -> "Hoy registras $todaySteps pasos, exactamente en línea con tu promedio reciente de $weeklyAverage pasos diarios."
            }
        } else {
            "Tu promedio reciente en los últimos ${recentWeek.size} días con registro es de $weeklyAverage pasos diarios."
        }

        return HealthInsight(
            id = "weekly_comparison",
            title = "Comparativa semanal",
            message = message,
            category = InsightCategory.COMPARISON,
        )
    }

    private fun buildTrendInsight(
        orderedStepsHistory: List<DailyHealthSummary>,
    ): HealthInsight? {
        if (orderedStepsHistory.size < 4) {
            return null
        }

        val recentDays = orderedStepsHistory.takeLast(3)
        val previousDays = orderedStepsHistory.dropLast(3)

        val recentAvg = recentDays.mapNotNull { it.steps }.average()
        val previousAvg = previousDays.mapNotNull { it.steps }.average()

        val (trendLabel, detail) = classifyTrend(recentAvg = recentAvg, previousAvg = previousAvg)
        val recentRounded = recentAvg.roundToInt()
        val previousRounded = previousAvg.roundToInt()

        return HealthInsight(
            id = "activity_trend",
            title = "Tendencia de actividad: $trendLabel",
            message = "En los últimos 3 días promedias $recentRounded pasos diarios frente a $previousRounded pasos en los días previos ($detail).",
            category = InsightCategory.TREND,
        )
    }

    private fun classifyTrend(recentAvg: Double, previousAvg: Double): Pair<String, String> {
        if (previousAvg <= 0.0) {
            return if (recentAvg > 0.0) {
                "en aumento" to "actividad reciente mayor que en el periodo previo"
            } else {
                "estable" to "sin variaciones significativas"
            }
        }

        val ratioChange = (recentAvg - previousAvg) / previousAvg
        return when {
            ratioChange >= TREND_THRESHOLD_RATIO -> "en aumento" to "ritmo superior al periodo previo"
            ratioChange <= -TREND_THRESHOLD_RATIO -> "a la baja" to "ritmo inferior al periodo previo"
            else -> "estable" to "ritmo similar al periodo previo"
        }
    }

    private fun buildMovementInsight(today: ActivitySnapshot): HealthInsight? {
        val steps = today.steps
        val activeMinutes = today.activeMinutes
        if (steps == null && activeMinutes == null) {
            return null
        }

        val parts = mutableListOf<String>()
        if (steps != null) {
            parts += "$steps pasos"
        }
        if (activeMinutes != null) {
            parts += "$activeMinutes minutos activos"
        }
        val distanceMeters = today.distanceMeters
        if (distanceMeters != null && distanceMeters > 0.0) {
            parts += "${distanceMeters.roundToInt()} m estimados"
        }

        val summaryText = parts.joinToString(separator = ", ")
        return HealthInsight(
            id = "movement_summary",
            title = "Resumen de movimiento",
            message = "Actividad registrada hoy: $summaryText.",
            category = InsightCategory.MOVEMENT,
        )
    }

    private fun buildReminderInsight(preferences: HealthModulePreferences): HealthInsight? {
        if (!preferences.reminder.enabled) {
            return null
        }
        val interval = preferences.reminder.intervalMinutes
        return HealthInsight(
            id = "movement_reminder",
            title = "Recordatorio activo",
            message = "Tienes activado el recordatorio de movimiento cada $interval minutos.",
            category = InsightCategory.REMINDER,
        )
    }

    private fun buildNoticeInsight(hasActivityData: Boolean): HealthInsight {
        val message = if (hasActivityData) {
            "Esta información es únicamente descriptiva y no realiza diagnósticos médicos ni predicción de enfermedades."
        } else {
            "Aún no hay suficientes datos de actividad para mostrar comparativas o tendencias. Esta información es únicamente descriptiva y no realiza diagnósticos médicos ni predicción de enfermedades."
        }
        return HealthInsight(
            id = "non_medical_notice",
            title = "Aviso informativo",
            message = message,
            category = InsightCategory.NOTICE,
        )
    }
}
