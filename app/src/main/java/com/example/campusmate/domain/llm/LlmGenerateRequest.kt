package com.example.campusmate.domain.llm

data class LlmGenerateRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val responseJsonOnly: Boolean = true,
    val promptId: String = DEFAULT_PROMPT_ID,
    val promptVersion: Int = 1,
    val inlineData: List<LlmInlineData> = emptyList(),
    val fileIds: List<String> = emptyList(),
    val history: List<LlmMessage> = emptyList()
) {
    init {
        require(promptId.matches(PROMPT_ID_PATTERN)) {
            "promptId must be 1-80 characters, start with a lowercase letter or digit, and use only dots, underscores, or hyphens"
        }
        require(promptVersion > 0) { "promptVersion must be positive" }
        require(fileIds.size <= MAX_FILE_IDS) { "At most $MAX_FILE_IDS DeepSeek file_ids per request" }
        fileIds.forEach { id ->
            require(id.isNotBlank() && FILE_ID_PATTERN.matches(id.trim())) {
                "Invalid DeepSeek file_id"
            }
        }
    }

    val promptTag: String
        get() = "$promptId@v$promptVersion"

    companion object {
        const val MAX_FILE_IDS = 5
        private const val DEFAULT_PROMPT_ID = "campusmate.generic"
        private val PROMPT_ID_PATTERN = Regex("""[a-z0-9][a-z0-9._-]{0,79}""")
        private val FILE_ID_PATTERN = Regex("""[A-Za-z0-9._-]{4,128}""")
    }
}
