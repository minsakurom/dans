package com.nexo.phone

import java.time.LocalDate

data class WeeklyActivitySummary(
    val latestSevenDaySteps: Long,
    val previousSevenDaySteps: Long,
    val latestDaysWithRecords: Int,
    val previousDaysWithRecords: Int,
)

/** Missing dates are left out of recorded-day counts and are never turned into measured zeroes. */
fun compareWeeklySteps(dailySteps: Map<LocalDate, Long>, today: LocalDate): WeeklyActivitySummary {
    fun daysAgo(from: Long, to: Long) = generateSequence(today.minusDays(from)) { it.plusDays(1) }
        .take((from - to + 1).toInt())
        .toList()
    val recent = daysAgo(6, 0)
    val previous = daysAgo(13, 7)
    return WeeklyActivitySummary(
        latestSevenDaySteps = recent.sumOf { dailySteps[it] ?: 0L },
        previousSevenDaySteps = previous.sumOf { dailySteps[it] ?: 0L },
        latestDaysWithRecords = recent.count(dailySteps::containsKey),
        previousDaysWithRecords = previous.count(dailySteps::containsKey),
    )
}
