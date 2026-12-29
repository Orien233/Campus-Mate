package com.example.campusmate

import com.example.campusmate.data.model.Course
import com.example.campusmate.data.model.CourseMaterial
import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.data.model.StudyPlan
import com.example.campusmate.data.model.StudyTask
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceAction
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceEngine
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceInput
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceKind
import com.example.campusmate.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveGuidanceEngineTest {
    @Test
    fun prioritizesUrgentDdlFlashcardsWarmupAndFreeSlot() {
        val today = "2026-09-08" // Tuesday, week 2 from 2026-09-01
        val now = DateTimeUtils.parseDateMillis(today)!! + 10L * 60L * 60L * 1000L
        val course = Course(
            id = 10L,
            name = "数据结构",
            weekday = DateTimeUtils.weekdayForDate(today),
            startSection = 1,
            endSection = 2,
            startWeek = 1,
            endWeek = 18
        )
        val urgentExam = StudyTask(
            id = 100L,
            courseId = 10L,
            title = "数据结构期中考试",
            type = StudyTask.TYPE_EXAM,
            priority = StudyTask.PRIORITY_HIGH,
            dueAt = now + 20L * 60L * 60L * 1000L,
            status = StudyTask.STATUS_TODO
        )
        val material = CourseMaterial(
            id = 1L,
            courseId = 10L,
            title = "图论.pdf",
            mimeType = "application/pdf",
            deepSeekFileId = "file-api-1",
            parsePurpose = "rich_layout_recognition"
        )
        val dueCard = StudyFlashcard(
            id = 1L,
            courseId = 10L,
            front = "Dijkstra 适用条件？",
            back = "非负权边图",
            nextReviewAt = now - 1_000L
        )

        val items = ProactiveGuidanceEngine.evaluate(
            ProactiveGuidanceInput(
                nowMillis = now,
                todayDate = today,
                currentMinutesOfDay = 10 * 60,
                semesterStartDate = "2026-09-01",
                earliestPlanTime = "08:00",
                latestPlanTime = "22:00",
                dailyGoalMinutes = 60,
                todayStudyMinutes = 0,
                courses = listOf(course),
                tasks = listOf(urgentExam),
                todayPlans = listOf(
                    StudyPlan(title = "已有午间计划", planDate = today, startTime = "12:00", endTime = "13:00", plannedMinutes = 60)
                ),
                materials = listOf(material),
                dueFlashcards = listOf(dueCard)
            )
        )

        assertEquals(4, items.size)
        assertEquals(ProactiveGuidanceKind.DDL_URGENT, items[0].kind)
        assertEquals(ProactiveGuidanceAction.OPEN_COURSE_QUIZ, items[0].action)
        assertEquals(ProactiveGuidanceKind.FLASHCARDS_DUE, items[1].kind)
        assertEquals(ProactiveGuidanceAction.OPEN_FLASHCARDS, items[1].action)
        assertEquals(ProactiveGuidanceKind.COURSE_MATERIAL_WARMUP, items[2].kind)
        assertTrue(items[2].badge.contains("第 2 周"))
        assertEquals(ProactiveGuidanceKind.FREE_SLOT_FOCUS, items[3].kind)
        assertTrue(items[3].title.startsWith("10:00-12:00"))
    }
}
