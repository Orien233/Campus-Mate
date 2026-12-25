package com.example.campusmate.data.model

/** A local contact confirmed from QR, manual entry, or public teacher lookup. */
data class StudyBuddy(
    val id: Long = 0L,
    val nickname: String,
    val school: String? = null,
    val major: String? = null,
    val grade: String? = null,
    val bio: String? = null,
    val url: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val source: Int = SOURCE_QR,
    val addedAt: Long = 0L,
    val note: String? = null
) {
    companion object {
        const val SOURCE_QR = 0
        const val SOURCE_MANUAL = 1
        const val SOURCE_AI_TEACHER = 2
    }
}
