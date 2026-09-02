package com.example.campusmate.domain.ai.teacher

data class TeacherLookupCourseInput(
    val courseName: String,
    val teacherText: String?
)

object TeacherLookupLaunchPolicy {
    fun buildSeeds(
        courses: Iterable<TeacherLookupCourseInput>,
        organizationHint: String? = null
    ): List<TeacherContactSearchInput> {
        val normalizedOrganization = organizationHint?.trim()?.takeIf(String::isNotBlank)
        val seenTeachers = mutableSetOf<String>()
        return courses.asSequence().flatMap { course ->
            val courseName = course.courseName.trim()
            if (courseName.isBlank()) return@flatMap emptySequence()
            splitTeacherNames(course.teacherText).asSequence().mapNotNull { teacherName ->
                val dedupeKey = teacherName.lowercase().replace(WHITESPACE, "")
                if (!seenTeachers.add(dedupeKey)) return@mapNotNull null
                TeacherContactSearchInput(courseName, teacherName, normalizedOrganization)
            }
        }.take(MAX_SEEDS).toList()
    }

    private fun splitTeacherNames(value: String?): List<String> {
        return value.orEmpty().split(TEACHER_SEPARATOR)
            .map { it.trim().replace(WHITESPACE, " ") }
            .filter(String::isNotBlank)
    }

    const val MAX_SEEDS = 8
    private val TEACHER_SEPARATOR = Regex("""[,，、;/；&]|\s+(?:和|与)\s+""")
    private val WHITESPACE = Regex("""\s+""")
}
