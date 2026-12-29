package com.example.campusmate.domain.schedule

import com.example.campusmate.data.model.Course
import com.example.campusmate.util.DateTimeUtils
import kotlin.math.floor

/** Deterministic academic-week calculator from an optional semester week-1 start date. */
object SemesterWeekCalculator {
    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun weekForDate(targetDate: String, semesterStartDate: String?): Int? {
        if (semesterStartDate.isNullOrBlank()) return null
        val startMs = DateTimeUtils.parseDateMillis(semesterStartDate) ?: return null
        val targetMs = DateTimeUtils.parseDateMillis(targetDate) ?: return null
        if (targetMs < startMs) return null
        val diffDays = floor((targetMs - startMs).toDouble() / DAY_MILLIS.toDouble()).toInt()
        return (diffDays / 7) + 1
    }

    fun isCourseActiveOnWeek(course: Course, week: Int): Boolean {
        if (week < course.startWeek || week > course.endWeek) return false
        return when (course.weekType) {
            Course.WEEK_TYPE_ODD -> week % 2 == 1
            Course.WEEK_TYPE_EVEN -> week % 2 == 0
            else -> true
        }
    }

    fun filterActiveCoursesForDate(
        courses: List<Course>,
        targetDate: String,
        semesterStartDate: String?
    ): Pair<List<Course>, Int?> {
        val weekday = DateTimeUtils.weekdayForDate(targetDate)
        val sameDay = courses.filter { !it.isDeleted && it.weekday == weekday }
        val week = weekForDate(targetDate, semesterStartDate) ?: return sameDay to null
        return sameDay.filter { isCourseActiveOnWeek(it, week) } to week
    }
}
