package com.example.campusmate.domain.ai.study

import com.example.campusmate.data.model.StudyFlashcard
import kotlin.math.max
import kotlin.math.roundToInt

enum class FlashcardRating(val quality: Int) {
    AGAIN(1),
    HARD(3),
    GOOD(4),
    EASY(5)
}

/** Deterministic SM-2 spaced repetition scheduler for local study flashcards. */
object FlashcardReviewScheduler {
    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    private const val AGAIN_RETRY_MILLIS = 10L * 60L * 1000L
    private const val MIN_EASE_FACTOR = 1.3f

    fun review(
        card: StudyFlashcard,
        rating: FlashcardRating,
        nowMillis: Long
    ): StudyFlashcard {
        val q = rating.quality
        val newEase = max(
            MIN_EASE_FACTOR,
            card.easeFactor + (0.1f - (5 - q) * (0.08f + (5 - q) * 0.02f))
        )
        if (rating == FlashcardRating.AGAIN) {
            return card.copy(
                repetitions = 0,
                intervalDays = 0,
                easeFactor = newEase,
                lastReviewedAt = nowMillis,
                nextReviewAt = nowMillis + AGAIN_RETRY_MILLIS
            )
        }

        val nextRepetitions = card.repetitions + 1
        val nextIntervalDays = when {
            nextRepetitions == 1 -> if (rating == FlashcardRating.EASY) 3 else 1
            nextRepetitions == 2 -> when (rating) {
                FlashcardRating.HARD -> 3
                FlashcardRating.EASY -> 8
                else -> 6
            }
            else -> {
                val base = (card.intervalDays.coerceAtLeast(1) * newEase).roundToInt()
                when (rating) {
                    FlashcardRating.HARD -> max(card.intervalDays + 1, (base * 0.8f).roundToInt())
                    FlashcardRating.EASY -> max(card.intervalDays + 2, (base * 1.3f).roundToInt())
                    else -> max(card.intervalDays + 1, base)
                }
            }
        }
        return card.copy(
            repetitions = nextRepetitions,
            intervalDays = nextIntervalDays,
            easeFactor = newEase,
            lastReviewedAt = nowMillis,
            nextReviewAt = nowMillis + nextIntervalDays * DAY_MILLIS
        )
    }

    /** Computes a concise human-readable preview of the next review interval for a given rating. */
    fun previewIntervalLabel(
        card: StudyFlashcard,
        rating: FlashcardRating,
        nowMillis: Long = 0L
    ): String {
        val simulated = review(card, rating, nowMillis)
        return if (rating == FlashcardRating.AGAIN || simulated.intervalDays <= 0) {
            "10分钟"
        } else {
            "${simulated.intervalDays}天"
        }
    }
}
