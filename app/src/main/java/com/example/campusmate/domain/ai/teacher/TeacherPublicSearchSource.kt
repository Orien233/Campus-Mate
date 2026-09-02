package com.example.campusmate.domain.ai.teacher

fun interface TeacherPublicSearchSource {
    fun search(input: TeacherContactSearchInput): TeacherPublicSearchResponse
}
