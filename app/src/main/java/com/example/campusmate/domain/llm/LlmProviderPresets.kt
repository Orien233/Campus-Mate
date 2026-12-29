package com.example.campusmate.domain.llm

import com.example.campusmate.data.model.llm.LlmAuthHeaderType
import com.example.campusmate.data.model.llm.LlmMultimodalCapability
import com.example.campusmate.data.model.llm.LlmProviderPreset
import com.example.campusmate.data.model.llm.LlmProviderType

data class DeepSeekModelSpec(
    val id: String,
    val capability: LlmMultimodalCapability,
    val supportsTemperature: Boolean = true,
    val summary: String
)

object LlmProviderPresets {
    const val ID_DEEPSEEK = "deepseek"
    const val DISPLAY_NAME_DEEPSEEK = "DeepSeek"
    const val DEFAULT_BASE_URL = "https://api.deepseek.com"
    const val MODEL_FLASH = "deepseek-flash"
    const val MODEL_V4_PRO = "deepseek-v4-pro"
    const val MODEL_CHAT = "deepseek-chat"
    const val MODEL_REASONER = "deepseek-reasoner"
    const val DEFAULT_MODEL = MODEL_FLASH

    val models: List<DeepSeekModelSpec> = listOf(
        DeepSeekModelSpec(
            id = MODEL_FLASH,
            capability = LlmMultimodalCapability.IMAGE_INPUT,
            supportsTemperature = true,
            summary = "推荐：支持纯文本与图片（JPEG/PNG/WebP/GIF），不支持内联 PDF"
        ),
        DeepSeekModelSpec(
            id = MODEL_V4_PRO,
            capability = LlmMultimodalCapability.TEXT_ONLY,
            supportsTemperature = true,
            summary = "进阶推理模型：仅支持纯文本，不支持图片或 PDF"
        ),
        DeepSeekModelSpec(
            id = MODEL_CHAT,
            capability = LlmMultimodalCapability.TEXT_ONLY,
            supportsTemperature = true,
            summary = "兼容对话别名：默认按纯文本管理；需要识图请选 deepseek-flash"
        ),
        DeepSeekModelSpec(
            id = MODEL_REASONER,
            capability = LlmMultimodalCapability.TEXT_ONLY,
            supportsTemperature = false,
            summary = "兼容推理别名：仅支持纯文本，接口忽略 temperature"
        )
    )

    val deepSeek: LlmProviderPreset = LlmProviderPreset(
        id = ID_DEEPSEEK,
        displayName = DISPLAY_NAME_DEEPSEEK,
        providerType = LlmProviderType.OPENAI_COMPATIBLE,
        baseUrl = DEFAULT_BASE_URL,
        defaultModel = DEFAULT_MODEL,
        authHeaderType = LlmAuthHeaderType.BEARER_AUTHORIZATION,
        notes = "DeepSeek OpenAI-Compatible Chat Completions API（Authorization: Bearer）"
    )

    val all: List<LlmProviderPreset> = listOf(deepSeek)

    val default: LlmProviderPreset = deepSeek

    fun findById(id: String): LlmProviderPreset? = all.firstOrNull { it.id == id }

    fun findModel(modelId: String): DeepSeekModelSpec? {
        val normalized = modelId.trim()
        return models.firstOrNull { it.id.equals(normalized, ignoreCase = true) }
    }

    fun resolveCapability(
        modelId: String,
        declaredCapability: LlmMultimodalCapability = LlmMultimodalCapability.TEXT_ONLY
    ): LlmMultimodalCapability {
        return findModel(modelId)?.capability ?: declaredCapability
    }

    fun supportsTemperature(modelId: String): Boolean {
        return findModel(modelId)?.supportsTemperature ?: true
    }
}
