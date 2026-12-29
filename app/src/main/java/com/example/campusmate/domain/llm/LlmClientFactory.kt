package com.example.campusmate.domain.llm

import com.example.campusmate.data.model.llm.LlmProviderConfig

object LlmClientFactory {
    fun create(@Suppress("UNUSED_PARAMETER") config: LlmProviderConfig): LlmClient {
        return OpenAiCompatibleLlmClient()
    }
}
