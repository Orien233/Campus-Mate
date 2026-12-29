package com.example.campusmate.domain.llm

import com.example.campusmate.data.model.llm.LlmProviderConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

object OpenAiCompatibleRequestBuilder {
    private const val MAX_HISTORY_MESSAGES = 12

    fun build(request: LlmGenerateRequest, config: LlmProviderConfig): LlmHttpRequest {
        return LlmHttpRequest(
            url = buildUrl(config.baseUrl),
            body = buildBody(request, config)
        )
    }

    fun buildUrl(baseUrl: String): String {
        return baseUrl.trim().trimEnd('/') + "/chat/completions"
    }

    fun buildBody(request: LlmGenerateRequest, config: LlmProviderConfig): String {
        val effectiveCapability = LlmProviderPresets.resolveCapability(
            config.model,
            config.multimodalCapability
        )
        LlmInlineDataPolicy.requireValid(request.inlineData, effectiveCapability)
        val userContent: Any = if (request.inlineData.isEmpty() && request.fileIds.isEmpty()) {
            request.userPrompt
        } else {
            JSONArray().apply {
                request.fileIds.forEach { fileId ->
                    put(
                        JSONObject()
                            .put("type", "file")
                            .put("file_id", fileId.trim())
                    )
                }
                put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", request.userPrompt)
                )
                request.inlineData.forEach { item ->
                    put(item.toDeepSeekImageContentPart())
                }
            }
        }
        val messages = JSONArray()
            .put(
                JSONObject()
                    .put("role", "system")
                    .put("content", LlmJsonPrompt.buildSystemPrompt(request))
            )
            .apply {
                request.history
                    .filter { (it.role == "user" || it.role == "assistant") && it.content.isNotBlank() }
                    .takeLast(MAX_HISTORY_MESSAGES)
                    .forEach { msg ->
                        put(
                            JSONObject()
                                .put("role", msg.role)
                                .put("content", msg.content.trim())
                        )
                    }
            }
            .put(
                JSONObject()
                    .put("role", "user")
                    .put("content", userContent)
            )

        return JSONObject().apply {
            put("model", config.model.trim())
            put("messages", messages)
            if (LlmProviderPresets.supportsTemperature(config.model)) {
                put("temperature", config.temperature.toDouble())
            }
            put("max_tokens", config.maxOutputTokens)
            put("stream", false)
        }.toString()
    }

    private fun LlmInlineData.toDeepSeekImageContentPart(): JSONObject {
        val normalizedMimeType = mimeType.trim().lowercase()
        require(normalizedMimeType.startsWith("image/")) {
            "DeepSeek Chat Completions only supports inline image_url content parts."
        }
        val encoded = Base64.getEncoder().encodeToString(bytes)
        return JSONObject()
            .put("type", "image_url")
            .put(
                "image_url",
                JSONObject()
                    .put("url", "data:$normalizedMimeType;base64,$encoded")
            )
    }
}
