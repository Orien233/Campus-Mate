package com.example.campusmate

import com.example.campusmate.data.model.llm.LlmAuthHeaderType
import com.example.campusmate.data.model.llm.LlmMultimodalCapability
import com.example.campusmate.data.model.llm.LlmProviderType
import com.example.campusmate.domain.llm.LlmProviderPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmProviderPresetsTest {
    @Test
    fun onlyDeepSeekPresetIsMaintained() {
        assertEquals(1, LlmProviderPresets.all.size)
        val preset = LlmProviderPresets.default
        assertEquals(LlmProviderPresets.ID_DEEPSEEK, preset.id)
        assertEquals("https://api.deepseek.com", preset.baseUrl)
        assertEquals(LlmProviderType.OPENAI_COMPATIBLE, preset.providerType)
        assertEquals(LlmAuthHeaderType.BEARER_AUTHORIZATION, preset.authHeaderType)
        assertNull(LlmProviderPresets.findById("gemini"))
        assertNull(LlmProviderPresets.findById("openai"))
    }

    @Test
    fun deepSeekModelsMapExactModalitiesAndTemperatureSupport() {
        assertEquals(
            LlmMultimodalCapability.IMAGE_INPUT,
            LlmProviderPresets.resolveCapability("deepseek-flash", LlmMultimodalCapability.TEXT_ONLY)
        )
        assertEquals(
            LlmMultimodalCapability.TEXT_ONLY,
            LlmProviderPresets.resolveCapability("deepseek-v4-pro", LlmMultimodalCapability.IMAGE_INPUT)
        )
        assertEquals(
            LlmMultimodalCapability.TEXT_ONLY,
            LlmProviderPresets.resolveCapability("deepseek-chat", LlmMultimodalCapability.IMAGE_INPUT)
        )
        assertEquals(
            LlmMultimodalCapability.TEXT_ONLY,
            LlmProviderPresets.resolveCapability("deepseek-reasoner", LlmMultimodalCapability.IMAGE_INPUT)
        )
        assertTrue(LlmProviderPresets.supportsTemperature("deepseek-flash"))
        assertFalse(LlmProviderPresets.supportsTemperature("deepseek-reasoner"))
    }

    @Test
    fun customModelRespectsDeclaredCapability() {
        assertEquals(
            LlmMultimodalCapability.TEXT_ONLY,
            LlmProviderPresets.resolveCapability("deepseek-custom", LlmMultimodalCapability.TEXT_ONLY)
        )
        assertEquals(
            LlmMultimodalCapability.IMAGE_INPUT,
            LlmProviderPresets.resolveCapability("deepseek-custom", LlmMultimodalCapability.IMAGE_INPUT)
        )
    }
}
