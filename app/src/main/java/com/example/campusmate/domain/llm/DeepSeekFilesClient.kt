package com.example.campusmate.domain.llm

import com.example.campusmate.data.model.llm.LlmProviderConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

enum class DeepSeekFilePurpose(val apiValue: String) {
    USER_DATA("user_data"),
    TEXT_RECOGNITION("text_recognition"),
    RICH_LAYOUT_RECOGNITION("rich_layout_recognition");

    companion object {
        fun fromApiValue(value: String?): DeepSeekFilePurpose {
            return entries.firstOrNull { it.apiValue == value } ?: TEXT_RECOGNITION
        }
    }
}

sealed interface DeepSeekFileUploadResult {
    data class Success(
        val fileId: String,
        val filename: String,
        val bytes: Long,
        val purpose: DeepSeekFilePurpose
    ) : DeepSeekFileUploadResult

    data class Failure(
        val message: String,
        val recoverable: Boolean = true
    ) : DeepSeekFileUploadResult
}

object DeepSeekFilePolicy {
    const val MAX_UPLOAD_BYTES = 20 * 1024 * 1024 // 20 MiB client safety cap

    private val documentExtensions = setOf("pdf", "doc", "docx", "ppt", "pptx")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "tif", "tiff")
    private val userDataExtensions = setOf(
        "txt", "md", "markdown", "csv", "json", "html", "htm", "xml",
        "xls", "xlsx", "epub", "kt", "java", "py", "c", "cpp", "js", "ts"
    )

    private val documentMimeTypes = setOf(
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    )

    fun isSupported(mimeType: String?, filename: String): Boolean {
        val ext = extension(filename)
        val mime = mimeType?.trim()?.lowercase().orEmpty()
        return ext in documentExtensions ||
            ext in imageExtensions ||
            ext in userDataExtensions ||
            mime in documentMimeTypes ||
            mime.startsWith("image/") ||
            mime.startsWith("text/") ||
            mime == "application/json" ||
            mime == "application/xml"
    }

    fun requiresDocumentRecognition(mimeType: String?, filename: String): Boolean {
        val ext = extension(filename)
        val mime = mimeType?.trim()?.lowercase().orEmpty()
        return ext in documentExtensions || mime in documentMimeTypes
    }

    fun isImage(mimeType: String?, filename: String): Boolean {
        val ext = extension(filename)
        val mime = mimeType?.trim()?.lowercase().orEmpty()
        return ext in imageExtensions || mime.startsWith("image/")
    }

    fun allowedPurposes(mimeType: String?, filename: String): List<DeepSeekFilePurpose> {
        return when {
            requiresDocumentRecognition(mimeType, filename) -> listOf(
                DeepSeekFilePurpose.RICH_LAYOUT_RECOGNITION,
                DeepSeekFilePurpose.TEXT_RECOGNITION
            )
            isImage(mimeType, filename) -> listOf(
                DeepSeekFilePurpose.RICH_LAYOUT_RECOGNITION,
                DeepSeekFilePurpose.TEXT_RECOGNITION,
                DeepSeekFilePurpose.USER_DATA
            )
            else -> listOf(DeepSeekFilePurpose.USER_DATA)
        }
    }

    fun defaultPurpose(mimeType: String?, filename: String): DeepSeekFilePurpose {
        return allowedPurposes(mimeType, filename).first()
    }

    fun sanitizeFilename(filename: String): String {
        val base = filename.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("""["\r\n]"""), "_")
        return cleaned.ifBlank { "course-material.bin" }.take(120)
    }

    private fun extension(filename: String): String =
        filename.substringAfterLast('.', "").trim().lowercase()
}

interface DeepSeekFilesGateway {
    fun uploadFile(
        bytes: ByteArray,
        filename: String,
        mimeType: String,
        purpose: DeepSeekFilePurpose,
        config: LlmProviderConfig,
        apiKey: String
    ): DeepSeekFileUploadResult

    fun deleteFile(
        fileId: String,
        config: LlmProviderConfig,
        apiKey: String
    ): Boolean
}

/** Client for DeepSeek Files API (POST /files, DELETE /files/{file_id}). */
class DeepSeekFilesClient : DeepSeekFilesGateway {
    override fun uploadFile(
        bytes: ByteArray,
        filename: String,
        mimeType: String,
        purpose: DeepSeekFilePurpose,
        config: LlmProviderConfig,
        apiKey: String
    ): DeepSeekFileUploadResult {
        LlmHttpUtils.validateHttpsEndpoint(config.baseUrl)?.let { msg ->
            return DeepSeekFileUploadResult.Failure(msg, recoverable = false)
        }
        if (bytes.isEmpty()) {
            return DeepSeekFileUploadResult.Failure("所选文件为空，无法上传", recoverable = false)
        }
        if (bytes.size > DeepSeekFilePolicy.MAX_UPLOAD_BYTES) {
            return DeepSeekFileUploadResult.Failure("文件超过 20 MiB 限制，无法上传", recoverable = false)
        }
        if (purpose !in DeepSeekFilePolicy.allowedPurposes(mimeType, filename)) {
            return DeepSeekFileUploadResult.Failure("该文件类型不支持当前解析模式", recoverable = false)
        }
        return try {
            val boundary = "----CampusMateBoundary${UUID.randomUUID().toString().replace("-", "")}"
            val safeName = DeepSeekFilePolicy.sanitizeFilename(filename)
            val safeMime = mimeType.trim().ifBlank { "application/octet-stream" }
            val payload = buildMultipartBody(boundary, purpose, safeName, safeMime, bytes)
            val url = buildFilesUrl(config.baseUrl)
            val timeoutMs = maxOf(LlmHttpUtils.timeoutMillis(config.timeoutMillis), UPLOAD_TIMEOUT_MILLIS)
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = LlmHttpUtils.timeoutMillis(config.timeoutMillis)
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            try {
                connection.outputStream.use { it.write(payload) }
                val code = connection.responseCode
                val raw = LlmHttpUtils.readResponse(connection)
                if (code !in 200..299) {
                    val failure = LlmHttpUtils.failureForHttpCode(code, raw, apiKey)
                    return DeepSeekFileUploadResult.Failure(failure.message, failure.recoverable)
                }
                val fileId = parseFileId(raw)
                if (fileId.isNullOrBlank()) {
                    DeepSeekFileUploadResult.Failure("DeepSeek 未返回有效的 file_id")
                } else {
                    DeepSeekFileUploadResult.Success(
                        fileId = fileId,
                        filename = safeName,
                        bytes = bytes.size.toLong(),
                        purpose = purpose
                    )
                }
            } finally {
                connection.disconnect()
            }
        } catch (error: Exception) {
            val failure = LlmHttpUtils.failureForException(error)
            DeepSeekFileUploadResult.Failure(failure.message, failure.recoverable)
        }
    }

    override fun deleteFile(
        fileId: String,
        config: LlmProviderConfig,
        apiKey: String
    ): Boolean {
        if (fileId.isBlank() || LlmHttpUtils.validateHttpsEndpoint(config.baseUrl) != null) return false
        return try {
            val encodedId = URLEncoder.encode(fileId.trim(), Charsets.UTF_8.name())
            val url = "${buildFilesUrl(config.baseUrl)}/$encodedId"
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = LlmHttpUtils.timeoutMillis(config.timeoutMillis)
                readTimeout = LlmHttpUtils.timeoutMillis(config.timeoutMillis)
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }
            try {
                connection.responseCode in 200..299
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val UPLOAD_TIMEOUT_MILLIS = 120_000
        private const val CRLF = "\r\n"

        fun buildFilesUrl(baseUrl: String): String {
            return baseUrl.trim().trimEnd('/') + "/files"
        }

        /** DeepSeek Files API requires the `purpose` field to appear before `file`. */
        fun buildMultipartBody(
            boundary: String,
            purpose: DeepSeekFilePurpose,
            filename: String,
            mimeType: String,
            bytes: ByteArray
        ): ByteArray {
            val out = ByteArrayOutputStream(bytes.size + 512)
            val safeName = DeepSeekFilePolicy.sanitizeFilename(filename)
            out.write("--$boundary$CRLF".toByteArray(Charsets.UTF_8))
            out.write("Content-Disposition: form-data; name=\"purpose\"$CRLF$CRLF".toByteArray(Charsets.UTF_8))
            out.write("${purpose.apiValue}$CRLF".toByteArray(Charsets.UTF_8))
            out.write("--$boundary$CRLF".toByteArray(Charsets.UTF_8))
            out.write(
                "Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"$CRLF"
                    .toByteArray(Charsets.UTF_8)
            )
            out.write("Content-Type: $mimeType$CRLF$CRLF".toByteArray(Charsets.UTF_8))
            out.write(bytes)
            out.write("$CRLF--$boundary--$CRLF".toByteArray(Charsets.UTF_8))
            return out.toByteArray()
        }

        fun parseFileId(rawJson: String): String? {
            return runCatching {
                JSONObject(rawJson).optString("id", "").trim().takeIf { it.isNotEmpty() }
            }.getOrNull()
        }
    }
}
