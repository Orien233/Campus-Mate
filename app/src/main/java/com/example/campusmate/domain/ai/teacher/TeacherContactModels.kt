package com.example.campusmate.domain.ai.teacher

data class TeacherContactSearchInput(
    val courseName: String,
    val teacherName: String,
    val organizationHint: String? = null
)

data class TeacherPublicEvidence(
    val evidenceRef: String,
    val title: String,
    val url: String,
    val snippet: String
) {
    val evidenceText: String
        get() = "$title\n$snippet"
}

data class TeacherPublicSearchResponse(
    val results: List<TeacherPublicEvidence>,
    val warnings: List<String> = emptyList()
)

data class TeacherContactCandidate(
    val teacherName: String,
    val organization: String?,
    val department: String?,
    val role: String?,
    val bio: String?,
    val url: String,
    val email: String?,
    val phone: String?,
    val evidenceRefs: List<String>
)

data class TeacherContactEnvelope(
    val candidates: List<TeacherContactCandidate>,
    val evidence: List<TeacherPublicEvidence>,
    val warnings: List<String>,
    val providerName: String,
    val model: String,
    val promptTag: String
)

enum class TeacherContactError {
    INVALID_INPUT,
    DISABLED,
    NO_API_KEY,
    SEARCH_FAILED,
    NO_RESULTS,
    REQUEST_FAILED,
    INVALID_RESPONSE
}

sealed class TeacherContactResult {
    data class Success(val envelope: TeacherContactEnvelope) : TeacherContactResult()

    data class Failure(
        val error: TeacherContactError,
        val message: String,
        val warnings: List<String> = emptyList()
    ) : TeacherContactResult()
}
