package com.nexo.phone

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class WeeklyActivitySummaryTest {
    @Test fun comparesTwoSevenDayPeriodsAndReportsCoverage() {
        val today = LocalDate.of(2026, 12, 16)
        val records = mapOf(today to 100L, today.minusDays(1) to 200L, today.minusDays(7) to 50L)

        val result = compareWeeklySteps(records, today)

        assertEquals(300L, result.latestSevenDaySteps)
        assertEquals(50L, result.previousSevenDaySteps)
        assertEquals(2, result.latestDaysWithRecords)
        assertEquals(1, result.previousDaysWithRecords)
    }
}
