package com.example.campusmate

import com.example.campusmate.data.model.Course
import com.example.campusmate.domain.schedule.SemesterWeekCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemesterWeekCalculatorTest {
    @Test
    fun calculatesAcademicWeekAndHandlesNullOrBeforeStart() {
        assertNull(SemesterWeekCalculator.weekForDate("2026-09-10", null))
        assertNull(SemesterWeekCalculator.weekForDate("2026-08-31", "2026-09-01"))
        assertEquals(1, SemesterWeekCalculator.weekForDate("2026-09-01", "2026-09-01"))
        assertEquals(1, SemesterWeekCalculator.weekForDate("2026-09-07", "2026-09-01"))
        assertEquals(2, SemesterWeekCalculator.weekForDate("2026-09-08", "2026-09-01"))
        assertEquals(3, SemesterWeekCalculator.weekForDate("2026-09-15", "2026-09-01"))
    }

    @Test
    fun filtersCoursesByWeekRangeAndOddEvenParity() {
        val oddCourse = Course(
            id = 1L,
            name = "实验课",
            weekday = 2,
            startSection = 1,
            endSection = 2,
            startWeek = 1,
            endWeek = 16,
            weekType = Course.WEEK_TYPE_ODD
        )
        val evenCourse = oddCourse.copy(id = 2L, name = "讨论课", weekType = Course.WEEK_TYPE_EVEN)

        assertTrue(SemesterWeekCalculator.isCourseActiveOnWeek(oddCourse, 1))
        assertFalse(SemesterWeekCalculator.isCourseActiveOnWeek(oddCourse, 2))
        assertTrue(SemesterWeekCalculator.isCourseActiveOnWeek(evenCourse, 2))
        assertFalse(SemesterWeekCalculator.isCourseActiveOnWeek(evenCourse, 17))
    }
}
