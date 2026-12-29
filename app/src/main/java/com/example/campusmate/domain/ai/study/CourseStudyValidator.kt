package com.example.campusmate.domain.ai.study

import com.example.campusmate.data.model.AiMemory
import com.example.campusmate.domain.llm.LlmJsonPayloadExtractor
import org.json.JSONArray
import org.json.JSONObject

object CourseStudyValidator {
    private const val MAX_ANSWER_CHARS = 2400
    private const val MAX_CHECK_QUESTION_CHARS = 240
    private const val MAX_SUGGESTION_CHARS = 36
    private const val MAX_CITATION_CHARS = 80
    private const val MAX_QUIZ_QUESTIONS = 8
    private const val MAX_FLASHCARDS = 12

    fun parseTutorReply(rawText: String): CourseTutorReply? {
        val json = extractObject(rawText) ?: return fallbackPlainReply(rawText)
        val answer = json.optString("answer", "").trim().take(MAX_ANSWER_CHARS)
        if (answer.isBlank()) return fallbackPlainReply(rawText)
        val checkQuestion = json.optString("checkQuestion", "")
            .trim()
            .take(MAX_CHECK_QUESTION_CHARS)
            .takeIf { it.isNotEmpty() }
        val followUps = readStringList(json.optJSONArray("followUpSuggestions"), 3, MAX_SUGGESTION_CHARS)
        val citations = readStringList(json.optJSONArray("citations"), 3, MAX_CITATION_CHARS)
        return CourseTutorReply(
            answer = answer,
            checkQuestion = checkQuestion,
            followUpSuggestions = followUps,
            citations = citations
        )
    }

    fun parseQuizQuestions(rawText: String): List<CourseQuizQuestion> {
        val json = extractObject(rawText) ?: return emptyList()
        val array = json.optJSONArray("questions") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(array.length(), MAX_QUIZ_QUESTIONS)) {
                val item = array.optJSONObject(i) ?: continue
                val question = item.optString("question", "").trim().take(400)
                val optionsArray = item.optJSONArray("options") ?: continue
                val options = buildList {
                    for (j in 0 until optionsArray.length()) {
                        val text = optionsArray.optString(j, "").trim().take(200)
                        if (text.isNotEmpty()) add(text)
                    }
                }
                val correctIndex = item.optInt("correctIndex", -1)
                val explanation = item.optString("explanation", "").trim().take(500)
                val topic = item.optString("topic", "").trim().take(40).ifBlank { "核心知识点" }
                if (question.isNotBlank() && options.size == 4 && correctIndex in 0..3) {
                    add(
                        CourseQuizQuestion(
                            topic = topic,
                            question = question,
                            options = options,
                            correctIndex = correctIndex,
                            explanation = explanation.ifBlank { "请结合课件重点核对解析。" }
                        )
                    )
                }
            }
        }
    }

    fun parseFlashcards(rawText: String): List<CourseFlashcardDraft> {
        val json = extractObject(rawText) ?: return emptyList()
        val array = json.optJSONArray("flashcards") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(array.length(), MAX_FLASHCARDS)) {
                val item = array.optJSONObject(i) ?: continue
                val front = item.optString("front", "").trim().take(160)
                val back = item.optString("back", "").trim().take(360)
                if (front.isNotBlank() && back.isNotBlank()) {
                    add(CourseFlashcardDraft(front = front, back = back))
                }
            }
        }.distinctBy { it.front.lowercase() }
    }

    fun parseMaterialSummary(rawText: String): CourseMaterialSummary? {
        val json = extractObject(rawText) ?: return null
        val overview = json.optString("overview", "").trim().take(400)
        if (overview.isBlank()) return null
        val keyConcepts = readStringList(json.optJSONArray("keyConcepts"), 6, 120)
        val examFocus = readStringList(json.optJSONArray("examFocus"), 5, 120)
        return CourseMaterialSummary(
            overview = overview,
            keyConcepts = keyConcepts,
            examFocus = examFocus
        )
    }

    fun parseSessionTakeaways(rawText: String): List<CourseSessionTakeaway> {
        val json = extractObject(rawText) ?: return emptyList()
        val array = json.optJSONArray("takeaways") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(array.length(), 4)) {
                val item = array.optJSONObject(i) ?: continue
                val content = item.optString("content", "").trim().take(AiMemory.MAX_CONTENT_LENGTH)
                if (content.isBlank()) continue
                val category = when (item.optString("category", "").trim().lowercase()) {
                    "goal" -> AiMemory.CATEGORY_GOAL
                    "habit" -> AiMemory.CATEGORY_HABIT
                    else -> AiMemory.CATEGORY_OTHER
                }
                add(CourseSessionTakeaway(category = category, content = content))
            }
        }.distinctBy { it.content.lowercase() }
    }

    private fun extractObject(rawText: String): JSONObject? {
        val extracted = LlmJsonPayloadExtractor.extract(rawText) ?: return null
        return runCatching { JSONObject(extracted) }.getOrNull()
    }

    private fun fallbackPlainReply(rawText: String): CourseTutorReply? {
        val trimmed = rawText.trim().take(MAX_ANSWER_CHARS)
        if (trimmed.isBlank() || trimmed.startsWith("{")) return null
        return CourseTutorReply(answer = trimmed)
    }

    private fun readStringList(array: JSONArray?, limit: Int, maxChars: Int): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                if (size >= limit) break
                val text = array.optString(i, "").trim().take(maxChars)
                if (text.isNotEmpty() && text !in this) add(text)
            }
        }
    }
}
