package com.example.campusmate.domain.ai.teacher

import com.example.campusmate.data.model.StudyBuddy

/** Names and organizations alone are not enough to identify a teacher. */
object TeacherContactDuplicatePolicy {
    fun matches(candidate: StudyBuddy, existing: StudyBuddy): Boolean {
        if (!candidate.nickname.trim().equals(existing.nickname.trim(), ignoreCase = true)) return false
        val sameEmail = !candidate.email.isNullOrBlank() &&
            candidate.email.trim().equals(existing.email?.trim(), ignoreCase = true)
        val sameUrl = !candidate.url.isNullOrBlank() && candidate.url.trim() == existing.url?.trim()
        val sameOrganization = candidate.school.orEmpty().trim()
            .equals(existing.school.orEmpty().trim(), ignoreCase = true)
        val sameDepartment = candidate.major.orEmpty().trim()
            .equals(existing.major.orEmpty().trim(), ignoreCase = true)
        return sameEmail || (sameUrl && sameOrganization && sameDepartment)
    }
}
