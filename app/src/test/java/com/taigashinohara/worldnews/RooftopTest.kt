package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.ui.Rooftop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RooftopTest {
    @Test
    fun fourCitiesRotateAcrossCalendarBoundaries() {
        for (start in listOf(LocalDate.of(2024, 2, 28), LocalDate.of(2026, 12, 30))) {
            val days = (0L..4L).map { Rooftop.on(start.plusDays(it)) }
            assertEquals(Rooftop.entries.toSet(), days.take(4).toSet())
            assertEquals(days.first(), days.last())
        }
    }
}
