package com.example.campusmate.data.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.BaseColumns
import com.example.campusmate.data.db.CampusMateContract.StudyFlashcards
import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.util.DateTimeUtils
import com.example.campusmate.util.DbUtils.getNullableLong
import com.example.campusmate.util.DbUtils.getRequiredInt
import com.example.campusmate.util.DbUtils.getRequiredLong
import com.example.campusmate.util.DbUtils.getRequiredString

/** Repository for spaced-repetition flashcards scoped behind ContentResolver. */
class StudyFlashcardRepository(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun addFlashcards(cards: List<StudyFlashcard>): Int {
        if (cards.isEmpty()) return 0
        val now = DateTimeUtils.nowMillis()
        val values = cards.mapNotNull { card ->
            val front = card.front.trim()
            val back = card.back.trim()
            if (card.courseId <= 0L || front.isBlank() || back.isBlank()) return@mapNotNull null
            ContentValues().apply {
                put(StudyFlashcards.COLUMN_COURSE_ID, card.courseId)
                card.materialId?.let { put(StudyFlashcards.COLUMN_MATERIAL_ID, it) }
                put(StudyFlashcards.COLUMN_FRONT, front)
                put(StudyFlashcards.COLUMN_BACK, back)
                put(StudyFlashcards.COLUMN_INTERVAL_DAYS, card.intervalDays.coerceAtLeast(0))
                put(StudyFlashcards.COLUMN_EASE_FACTOR, card.easeFactor.coerceAtLeast(1.3f))
                put(StudyFlashcards.COLUMN_REPETITIONS, card.repetitions.coerceAtLeast(0))
                put(StudyFlashcards.COLUMN_NEXT_REVIEW_AT, card.nextReviewAt.takeIf { it > 0L } ?: now)
                card.lastReviewedAt?.let { put(StudyFlashcards.COLUMN_LAST_REVIEWED_AT, it) }
                put(StudyFlashcards.COLUMN_CREATED_AT, card.createdAt.takeIf { it > 0L } ?: now)
            }
        }.toTypedArray()
        if (values.isEmpty()) return 0
        return resolver.bulkInsert(StudyFlashcards.CONTENT_URI, values)
    }

    fun addFlashcard(card: StudyFlashcard): Long {
        require(card.courseId > 0L) { "courseId is required." }
        require(card.front.isNotBlank() && card.back.isNotBlank()) { "Flashcard front/back cannot be blank." }
        val now = DateTimeUtils.nowMillis()
        val values = ContentValues().apply {
            put(StudyFlashcards.COLUMN_COURSE_ID, card.courseId)
            card.materialId?.let { put(StudyFlashcards.COLUMN_MATERIAL_ID, it) }
            put(StudyFlashcards.COLUMN_FRONT, card.front.trim())
            put(StudyFlashcards.COLUMN_BACK, card.back.trim())
            put(StudyFlashcards.COLUMN_INTERVAL_DAYS, card.intervalDays.coerceAtLeast(0))
            put(StudyFlashcards.COLUMN_EASE_FACTOR, card.easeFactor.coerceAtLeast(1.3f))
            put(StudyFlashcards.COLUMN_REPETITIONS, card.repetitions.coerceAtLeast(0))
            put(StudyFlashcards.COLUMN_NEXT_REVIEW_AT, card.nextReviewAt.takeIf { it > 0L } ?: now)
            card.lastReviewedAt?.let { put(StudyFlashcards.COLUMN_LAST_REVIEWED_AT, it) }
            put(StudyFlashcards.COLUMN_CREATED_AT, card.createdAt.takeIf { it > 0L } ?: now)
        }
        return resolver.insert(StudyFlashcards.CONTENT_URI, values)?.let(ContentUris::parseId) ?: -1L
    }

    fun updateReviewState(card: StudyFlashcard): Boolean {
        require(card.id > 0L) { "Flashcard id is required." }
        val values = ContentValues().apply {
            put(StudyFlashcards.COLUMN_INTERVAL_DAYS, card.intervalDays.coerceAtLeast(0))
            put(StudyFlashcards.COLUMN_EASE_FACTOR, card.easeFactor.coerceAtLeast(1.3f))
            put(StudyFlashcards.COLUMN_REPETITIONS, card.repetitions.coerceAtLeast(0))
            put(StudyFlashcards.COLUMN_NEXT_REVIEW_AT, card.nextReviewAt)
            card.lastReviewedAt?.let { put(StudyFlashcards.COLUMN_LAST_REVIEWED_AT, it) }
        }
        return resolver.update(StudyFlashcards.buildItemUri(card.id), values, null, null) > 0
    }

    fun updateFlashcardContent(id: Long, front: String, back: String): Boolean {
        require(id > 0L) { "Flashcard id is required." }
        val cleanFront = front.trim()
        val cleanBack = back.trim()
        if (cleanFront.isBlank() || cleanBack.isBlank()) return false
        val values = ContentValues().apply {
            put(StudyFlashcards.COLUMN_FRONT, cleanFront)
            put(StudyFlashcards.COLUMN_BACK, cleanBack)
        }
        return resolver.update(StudyFlashcards.buildItemUri(id), values, null, null) > 0
    }

    fun getAllFlashcards(): List<StudyFlashcard> {
        return query(
            sortOrder = "${StudyFlashcards.COLUMN_NEXT_REVIEW_AT} ASC, ${BaseColumns._ID} ASC"
        )
    }

    fun getFlashcardsByCourse(courseId: Long): List<StudyFlashcard> {
        return query(
            selection = "${StudyFlashcards.COLUMN_COURSE_ID}=?",
            selectionArgs = arrayOf(courseId.toString()),
            sortOrder = "${StudyFlashcards.COLUMN_NEXT_REVIEW_AT} ASC, ${BaseColumns._ID} ASC"
        )
    }

    fun getDueFlashcards(nowMillis: Long = DateTimeUtils.nowMillis()): List<StudyFlashcard> {
        return query(
            selection = "${StudyFlashcards.COLUMN_NEXT_REVIEW_AT} <= ?",
            selectionArgs = arrayOf(nowMillis.toString()),
            sortOrder = "${StudyFlashcards.COLUMN_NEXT_REVIEW_AT} ASC"
        )
    }

    fun deleteFlashcard(id: Long): Boolean {
        require(id > 0L) { "Flashcard id is required." }
        return resolver.delete(StudyFlashcards.buildItemUri(id), null, null) > 0
    }

    private fun query(
        selection: String? = null,
        selectionArgs: Array<String>? = null,
        sortOrder: String? = null
    ): List<StudyFlashcard> {
        val list = mutableListOf<StudyFlashcard>()
        resolver.query(StudyFlashcards.CONTENT_URI, null, selection, selectionArgs, sortOrder)?.use { cursor ->
            val easeIndex = cursor.getColumnIndexOrThrow(StudyFlashcards.COLUMN_EASE_FACTOR)
            while (cursor.moveToNext()) {
                list.add(
                    StudyFlashcard(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        courseId = cursor.getRequiredLong(StudyFlashcards.COLUMN_COURSE_ID),
                        materialId = cursor.getNullableLong(StudyFlashcards.COLUMN_MATERIAL_ID),
                        front = cursor.getRequiredString(StudyFlashcards.COLUMN_FRONT),
                        back = cursor.getRequiredString(StudyFlashcards.COLUMN_BACK),
                        intervalDays = cursor.getRequiredInt(StudyFlashcards.COLUMN_INTERVAL_DAYS),
                        easeFactor = cursor.getFloat(easeIndex),
                        repetitions = cursor.getRequiredInt(StudyFlashcards.COLUMN_REPETITIONS),
                        nextReviewAt = cursor.getRequiredLong(StudyFlashcards.COLUMN_NEXT_REVIEW_AT),
                        lastReviewedAt = cursor.getNullableLong(StudyFlashcards.COLUMN_LAST_REVIEWED_AT),
                        createdAt = cursor.getRequiredLong(StudyFlashcards.COLUMN_CREATED_AT)
                    )
                )
            }
        }
        return list
    }
}
