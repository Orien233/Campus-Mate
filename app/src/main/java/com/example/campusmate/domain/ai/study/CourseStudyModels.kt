package com.example.campusmate.domain.ai.study

import com.example.campusmate.domain.llm.LlmMessage

enum class TutorMode {
    SOCRATIC,
    DIRECT
}

data class CourseStudyContext(
    val courseId: Long,
    val courseName: String,
    val selectedMaterialTitles: List<String>,
    val selectedFileIds: List<String>,
    val upcomingTaskTitles: List<String> = emptyList(),
    val memoryHints: List<String> = emptyList()
)

data class CourseTutorReply(
    val answer: String,
    val checkQuestion: String? = null,
    val followUpSuggestions: List<String> = emptyList(),
    val citations: List<String> = emptyList()
)

data class CourseQuizQuestion(
    val topic: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class CourseFlashcardDraft(
    val front: String,
    val back: String
)

data class CourseMaterialSummary(
    val overview: String,
    val keyConcepts: List<String> = emptyList(),
    val examFocus: List<String> = emptyList()
) {
    fun formatForDisplay(): String = buildString {
        append(overview)
        if (keyConcepts.isNotEmpty()) {
            append("\n\n核心概念：")
            keyConcepts.forEach { append("\n• ").append(it) }
        }
        if (examFocus.isNotEmpty()) {
            append("\n\n高频考点 / 易错点：")
            examFocus.forEach { append("\n• ").append(it) }
        }
    }.trim()
}

data class CourseSessionTakeaway(
    val category: Int,
    val content: String
)

data class CourseStudyChatTurn(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val checkQuestion: String? = null,
    val followUpSuggestions: List<String> = emptyList(),
    val citations: List<String> = emptyList()
) {
    fun toLlmMessage(): LlmMessage {
        val role = if (isUser) "user" else "assistant"
        val content = buildString {
            append(text)
            if (!isUser && !checkQuestion.isNullOrBlank()) {
                append("\n自测追问：")
                append(checkQuestion)
            }
        }
        return LlmMessage(role = role, content = content)
    }
}

sealed interface CourseStudyResult<out T> {
    data class Success<T>(
        val data: T,
        val model: String
    ) : CourseStudyResult<T>

    data class Failure(
        val message: String
    ) : CourseStudyResult<Nothing>
}
