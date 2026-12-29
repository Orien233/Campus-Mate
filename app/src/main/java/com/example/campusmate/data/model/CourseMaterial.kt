package com.example.campusmate.data.model

/** Metadata for a user-uploaded course file hosted via DeepSeek Files API. */
data class CourseMaterial(
    val id: Long = 0L,
    val courseId: Long,
    val title: String,
    val mimeType: String,
    val fileSizeBytes: Long = 0L,
    val deepSeekFileId: String,
    val parsePurpose: String,
    val summary: String? = null,
    val createdAt: Long = 0L
)
