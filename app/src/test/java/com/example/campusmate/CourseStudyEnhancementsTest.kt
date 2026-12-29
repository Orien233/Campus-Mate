package com.example.campusmate

import com.example.campusmate.data.model.AiMemory
import com.example.campusmate.data.model.Course
import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceAction
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceEngine
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceInput
import com.example.campusmate.domain.ai.study.CourseStudyValidator
import com.example.campusmate.domain.ai.study.FlashcardRating
import com.example.campusmate.domain.ai.study.FlashcardReviewScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseStudyEnhancementsTest {

    @Test
    fun parsesMaterialSummaryAndFormatsDisplayText() {
        val json = """
            {
              "overview": "本章系统介绍动态规划的最优子结构与无后效性。",
              "keyConcepts": ["状态转移方程", "记忆化搜索", "0-1 背包空间优化"],
              "examFocus": ["边界初始化易错", "二维压缩一维时的逆序遍历"]
            }
        """.trimIndent()
        val summary = CourseStudyValidator.parseMaterialSummary(json)
        assertNotNull(summary)
        assertEquals(3, summary!!.keyConcepts.size)
        assertEquals(2, summary.examFocus.size)
        val formatted = summary.formatForDisplay()
        assertTrue(formatted.contains("核心概念："))
        assertTrue(formatted.contains("高频考点 / 易错点："))
    }

    @Test
    fun parsesSessionDistillTakeawaysAndMapsCategories() {
        val json = """
            {
              "takeaways": [
                { "category": "goal", "content": "《算法设计》背包逆序遍历条件需要专项练习。" },
                { "category": "habit", "content": "先写出暴力递推再做状态压缩更稳妥。" },
                { "category": "unknown", "content": "注意空集边界值 dp[0]=0。" }
              ]
            }
        """.trimIndent()
        val list = CourseStudyValidator.parseSessionTakeaways(json)
        assertEquals(3, list.size)
        assertEquals(AiMemory.CATEGORY_GOAL, list[0].category)
        assertEquals(AiMemory.CATEGORY_HABIT, list[1].category)
        assertEquals(AiMemory.CATEGORY_OTHER, list[2].category)
    }

    @Test
    fun previewIntervalLabelsMatchSm2Progression() {
        val newCard = StudyFlashcard(id = 1L, courseId = 1L, front = "Q", back = "A")
        assertEquals("10分钟", FlashcardReviewScheduler.previewIntervalLabel(newCard, FlashcardRating.AGAIN))
        assertEquals("1天", FlashcardReviewScheduler.previewIntervalLabel(newCard, FlashcardRating.HARD))
        assertEquals("1天", FlashcardReviewScheduler.previewIntervalLabel(newCard, FlashcardRating.GOOD))
        assertEquals("3天", FlashcardReviewScheduler.previewIntervalLabel(newCard, FlashcardRating.EASY))

        val reviewedOnce = newCard.copy(repetitions = 1, intervalDays = 1)
        assertEquals("3天", FlashcardReviewScheduler.previewIntervalLabel(reviewedOnce, FlashcardRating.HARD))
        assertEquals("6天", FlashcardReviewScheduler.previewIntervalLabel(reviewedOnce, FlashcardRating.GOOD))
        assertEquals("8天", FlashcardReviewScheduler.previewIntervalLabel(reviewedOnce, FlashcardRating.EASY))
    }

    @Test
    fun proactiveGuidanceRoutesMultiCourseDueFlashcardsToAllDueHub() {
        val now = 1_794_500_000_000L
        val items = ProactiveGuidanceEngine.evaluate(
            ProactiveGuidanceInput(
                nowMillis = now,
                todayDate = "2026-11-12",
                currentMinutesOfDay = 10 * 60,
                semesterStartDate = null,
                earliestPlanTime = "08:00",
                latestPlanTime = "22:00",
                dailyGoalMinutes = 60,
                todayStudyMinutes = 0,
                courses = listOf(
                    Course(id = 1L, name = "高等数学", weekday = 1, startSection = 1, endSection = 2),
                    Course(id = 2L, name = "数据结构", weekday = 2, startSection = 3, endSection = 4)
                ),
                tasks = emptyList(),
                todayPlans = emptyList(),
                materials = emptyList(),
                dueFlashcards = listOf(
                    StudyFlashcard(id = 10L, courseId = 1L, front = "Q1", back = "A1", nextReviewAt = now - 1000L),
                    StudyFlashcard(id = 11L, courseId = 2L, front = "Q2", back = "A2", nextReviewAt = now - 2000L)
                )
            )
        )
        val flashcardGuidance = items.firstOrNull { it.action == ProactiveGuidanceAction.OPEN_FLASHCARDS }
        assertNotNull(flashcardGuidance)
        assertEquals(ProactiveGuidanceEngine.COURSE_ID_ALL_FLASHCARDS, flashcardGuidance?.targetCourseId)
        assertTrue(flashcardGuidance!!.title.contains("2 张闪卡到期"))
        assertTrue(flashcardGuidance.title.contains("2 门课"))
    }
}
