package com.example.campusmate.data.model.llm

import com.example.campusmate.domain.llm.LlmProviderPresets

data class LlmProviderConfig(
    val enabled: Boolean = false,
    val scheduleParseEnabled: Boolean = true,
    val taskParseEnabled: Boolean = true,
    val planGenerateEnabled: Boolean = true,
    val dashboardAdviceEnabled: Boolean = true,
    val fileAnalysisEnabled: Boolean = true,
    val teacherLookupEnabled: Boolean = false,
    val multimodalCapability: LlmMultimodalCapability = LlmMultimodalCapability.IMAGE_INPUT,
    val scheduleParseMode: LlmScheduleParseMode = LlmScheduleParseMode.LLM_FIRST_FALLBACK_LOCAL,
    val providerPresetId: String = LlmProviderPresets.ID_DEEPSEEK,
    val providerType: LlmProviderType = LlmProviderType.OPENAI_COMPATIBLE,
    val displayName: String = LlmProviderPresets.DISPLAY_NAME_DEEPSEEK,
    val baseUrl: String = LlmProviderPresets.DEFAULT_BASE_URL,
    val model: String = LlmProviderPresets.DEFAULT_MODEL,
    val authHeaderType: LlmAuthHeaderType = LlmAuthHeaderType.BEARER_AUTHORIZATION,
    val temperature: Float = 0.2f,
    val timeoutMillis: Int = 30_000,
    val maxOutputTokens: Int = 2048
)

enum class LlmScheduleParseMode {
    LLM_FIRST_FALLBACK_LOCAL,
    LOCAL_ONLY
}
