package com.example.campusmate.data.model

/** A spaced-repetition flashcard bound to a course (and optionally a material). */
data class StudyFlashcard(
    val id: Long = 0L,
    val courseId: Long,
    val materialId: Long? = null,
    val front: String,
    val back: String,
    val intervalDays: Int = 0,
    val easeFactor: Float = 2.5f,
    val repetitions: Int = 0,
    val nextReviewAt: Long = 0L,
    val lastReviewedAt: Long? = null,
    val createdAt: Long = 0L
)
