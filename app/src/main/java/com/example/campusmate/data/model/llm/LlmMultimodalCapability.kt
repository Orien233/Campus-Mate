package com.example.campusmate.data.model.llm

/** Modality capability for DeepSeek Chat Completions requests. */
enum class LlmMultimodalCapability {
    TEXT_ONLY,
    IMAGE_INPUT;

    fun supportsMimeType(mimeType: String): Boolean {
        val normalized = mimeType.trim().lowercase()
        return normalized.startsWith("image/") && this == IMAGE_INPUT
    }
}
