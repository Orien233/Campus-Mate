package com.example.campusmate

import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.domain.ai.study.CourseStudyValidator
import com.example.campusmate.domain.ai.study.FlashcardRating
import com.example.campusmate.domain.ai.study.FlashcardReviewScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseStudyValidatorAndSchedulerTest {
    @Test
    fun tutorValidatorParsesAnswerCheckQuestionAndFollowUps() {
        val raw = """
            {
              "answer": "先回顾一下拉格朗日中值定理的两个前提条件。",
              "checkQuestion": "如果函数在闭区间端点不连续，定理还成立吗？",
              "followUpSuggestions": ["举一个反例", "出3道选择题检验"],
              "citations": ["高数第三章.pdf"]
            }
        """.trimIndent()
        val parsed = CourseStudyValidator.parseTutorReply(raw)
        assertNotNull(parsed)
        assertEquals("先回顾一下拉格朗日中值定理的两个前提条件。", parsed!!.answer)
        assertTrue(parsed.checkQuestion!!.contains("不连续"))
        assertEquals(2, parsed.followUpSuggestions.size)
        assertEquals(listOf("高数第三章.pdf"), parsed.citations)
    }

    @Test
    fun quizValidatorAcceptsOnlyValidFourOptionQuestions() {
        val raw = """
            {
              "questions": [
                {
                  "topic": "栈与队列",
                  "question": "栈的典型存取原则是？",
                  "options": ["FIFO", "LIFO", "随机访问", "优先级"],
                  "correctIndex": 1,
                  "explanation": "栈是后进先出（LIFO）。"
                },
                {
                  "topic": "无效题",
                  "question": "选项不足",
                  "options": ["A", "B"],
                  "correctIndex": 0,
                  "explanation": "应被过滤"
                }
              ]
            }
        """.trimIndent()
        val questions = CourseStudyValidator.parseQuizQuestions(raw)
        assertEquals(1, questions.size)
        assertEquals("栈与队列", questions[0].topic)
        assertEquals(1, questions[0].correctIndex)
    }

    @Test
    fun flashcardValidatorDeduplicatesAndBounds() {
        val raw = """
            {
              "flashcards": [
                {"front": "什么是死锁？", "back": "两个或多个进程因互相等待资源而永久阻塞。"},
                {"front": "什么是死锁？", "back": "重复条目应被过滤"},
                {"front": "", "back": "空正面应被过滤"}
              ]
            }
        """.trimIndent()
        val cards = CourseStudyValidator.parseFlashcards(raw)
        assertEquals(1, cards.size)
        assertEquals("什么是死锁？", cards[0].front)
    }

    @Test
    fun sm2SchedulerUpdatesIntervalAndEaseDeterministically() {
        val now = 1_000_000_000L
        val card = StudyFlashcard(id = 1L, courseId = 1L, front = "Q", back = "A", nextReviewAt = now)

        val good1 = FlashcardReviewScheduler.review(card, FlashcardRating.GOOD, now)
        assertEquals(1, good1.repetitions)
        assertEquals(1, good1.intervalDays)
        assertTrue(good1.nextReviewAt > now)

        val good2 = FlashcardReviewScheduler.review(good1, FlashcardRating.GOOD, now)
        assertEquals(2, good2.repetitions)
        assertEquals(6, good2.intervalDays)

        val again = FlashcardReviewScheduler.review(good2, FlashcardRating.AGAIN, now)
        assertEquals(0, again.repetitions)
        assertEquals(0, again.intervalDays)
        assertEquals(now + 10L * 60L * 1000L, again.nextReviewAt)
    }
}
