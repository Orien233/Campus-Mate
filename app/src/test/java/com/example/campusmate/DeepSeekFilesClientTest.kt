package com.example.campusmate

import com.example.campusmate.data.model.llm.LlmProviderConfig
import com.example.campusmate.domain.llm.DeepSeekFilePolicy
import com.example.campusmate.domain.llm.DeepSeekFilePurpose
import com.example.campusmate.domain.llm.DeepSeekFilesClient
import com.example.campusmate.domain.llm.LlmGenerateRequest
import com.example.campusmate.domain.llm.LlmMessage
import com.example.campusmate.domain.llm.OpenAiCompatibleRequestBuilder
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekFilesClientTest {
    @Test
    fun documentFilesRequireRecognitionPurposeAndNeverUserData() {
        val pdfPurposes = DeepSeekFilePolicy.allowedPurposes("application/pdf", "lecture1.pdf")
        assertTrue(DeepSeekFilePurpose.RICH_LAYOUT_RECOGNITION in pdfPurposes)
        assertTrue(DeepSeekFilePurpose.TEXT_RECOGNITION in pdfPurposes)
        assertFalse(DeepSeekFilePurpose.USER_DATA in pdfPurposes)

        val txtPurposes = DeepSeekFilePolicy.allowedPurposes("text/plain", "notes.txt")
        assertEquals(listOf(DeepSeekFilePurpose.USER_DATA), txtPurposes)
    }

    @Test
    fun multipartBodyPlacesPurposeStrictlyBeforeFile() {
        val body = DeepSeekFilesClient.buildMultipartBody(
            boundary = "test-boundary",
            purpose = DeepSeekFilePurpose.RICH_LAYOUT_RECOGNITION,
            filename = "chapter1.pdf",
            mimeType = "application/pdf",
            bytes = byteArrayOf(1, 2, 3)
        ).toString(Charsets.UTF_8)

        val purposeIdx = body.indexOf("name=\"purpose\"")
        val fileIdx = body.indexOf("name=\"file\"")
        assertTrue(purposeIdx in 0 until fileIdx)
        assertTrue(body.contains("rich_layout_recognition"))
        assertTrue(body.contains("filename=\"chapter1.pdf\""))
    }

    @Test
    fun parseFileIdExtractsIdCleanly() {
        assertEquals(
            "file-api-abc123",
            DeepSeekFilesClient.parseFileId("""{"id":"file-api-abc123","object":"file"}""")
        )
    }

    @Test
    fun requestBuilderIncludesFileIdsAndMultiTurnHistory() {
        val body = OpenAiCompatibleRequestBuilder.buildBody(
            request = LlmGenerateRequest(
                systemPrompt = "sys",
                userPrompt = "Explain theorem 2",
                fileIds = listOf("file-api-111", "file-api-222"),
                history = listOf(
                    LlmMessage("user", "What is theorem 1?"),
                    LlmMessage("assistant", "Theorem 1 states...")
                )
            ),
            config = LlmProviderConfig(model = "deepseek-flash")
        )
        val json = JSONObject(body)
        val messages = json.getJSONArray("messages")
        assertEquals(4, messages.length())
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))

        val content = messages.getJSONObject(3).getJSONArray("content")
        assertEquals("file", content.getJSONObject(0).getString("type"))
        assertEquals("file-api-111", content.getJSONObject(0).getString("file_id"))
        assertEquals("file", content.getJSONObject(1).getString("type"))
        assertEquals("file-api-222", content.getJSONObject(1).getString("file_id"))
        assertEquals("text", content.getJSONObject(2).getString("type"))
    }
}
