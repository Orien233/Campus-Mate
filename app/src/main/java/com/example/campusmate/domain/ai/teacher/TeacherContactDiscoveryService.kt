package com.example.campusmate.domain.ai.teacher

import com.example.campusmate.data.model.llm.LlmProviderConfig
import com.example.campusmate.domain.llm.LlmClient
import com.example.campusmate.domain.llm.LlmClientFactory
import com.example.campusmate.domain.llm.LlmGenerateResult
import com.example.campusmate.domain.llm.LlmSettingsSource
import java.util.concurrent.CancellationException

class TeacherContactDiscoveryService(
    private val settingsSource: LlmSettingsSource,
    private val searchSource: TeacherPublicSearchSource = BingRssTeacherPublicSearchSource(),
    private val clientFactory: (LlmProviderConfig) -> LlmClient = LlmClientFactory::create,
    private val validator: LlmTeacherContactValidator = LlmTeacherContactValidator()
) {
    fun unavailableReason(): TeacherContactError? {
        val config = settingsSource.getConfig()
        return when {
            !config.enabled || !config.teacherLookupEnabled -> TeacherContactError.DISABLED
            !settingsSource.hasApiKey() -> TeacherContactError.NO_API_KEY
            else -> null
        }
    }

    fun generate(
        input: TeacherContactSearchInput,
        checkCancelled: () -> Unit = ::checkThreadInterrupted
    ): TeacherContactResult {
        checkCancelled()
        val normalized = normalizeInput(input)
            ?: return failure(TeacherContactError.INVALID_INPUT, "课程名和教师名不能为空，且输入不能过长")
        val config = settingsSource.getConfig()
        if (!config.enabled || !config.teacherLookupEnabled) {
            return failure(TeacherContactError.DISABLED, "教师公开信息搜索未启用")
        }
        val apiKey = settingsSource.getApiKey()?.takeIf(String::isNotBlank)
            ?: return failure(TeacherContactError.NO_API_KEY, "请先配置 AI API Key")

        val searchResponse = try {
            checkCancelled()
            searchSource.search(normalized).also { checkCancelled() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (_: Exception) {
            checkCancelled()
            return failure(TeacherContactError.SEARCH_FAILED, "教师公开信息搜索失败")
        }
        val evidence = sanitizeEvidence(searchResponse.results)
        if (evidence.isEmpty()) {
            return failure(
                TeacherContactError.NO_RESULTS,
                "未找到可供核验的教师公开信息",
                searchResponse.warnings
            )
        }

        return try {
            // A search may take seconds: honor revoked consent or changed credentials
            // before sending any public evidence to the model service.
            val currentConfig = settingsSource.getConfig()
            if (!currentConfig.enabled || !currentConfig.teacherLookupEnabled) {
                return failure(TeacherContactError.DISABLED, "教师公开信息搜索未启用")
            }
            if (settingsSource.getApiKey()?.takeIf(String::isNotBlank) != apiKey) {
                return failure(TeacherContactError.NO_API_KEY, "AI API Key 已变更，请重新查询")
            }
            val request = LlmTeacherContactPromptFactory.buildRequest(normalized, evidence)
            val client = clientFactory(currentConfig)
            checkCancelled()
            val result = client.generate(request, currentConfig, apiKey)
            checkCancelled()
            when (result) {
                is LlmGenerateResult.Failure -> failure(
                    TeacherContactError.REQUEST_FAILED,
                    "AI 联系人候选整理请求失败",
                    searchResponse.warnings
                )
                is LlmGenerateResult.Success -> {
                    val validation = validator.parseAndValidate(result.text, normalized, evidence)
                    val warnings = (searchResponse.warnings + validation.warnings).distinct().take(MAX_WARNINGS)
                    if (validation.candidates.isEmpty()) {
                        failure(
                            TeacherContactError.INVALID_RESPONSE,
                            "AI 返回内容无法通过公开证据校验",
                            warnings
                        )
                    } else {
                        TeacherContactResult.Success(
                            TeacherContactEnvelope(
                                candidates = validation.candidates,
                                evidence = evidence,
                                warnings = warnings,
                                providerName = result.providerName.trim().take(MAX_PROVENANCE_CHARS)
                                    .ifBlank { currentConfig.displayName.trim().take(MAX_PROVENANCE_CHARS) },
                                model = result.model.trim().take(MAX_PROVENANCE_CHARS)
                                    .ifBlank { currentConfig.model.trim().take(MAX_PROVENANCE_CHARS) },
                                promptTag = request.promptTag
                            )
                        )
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (_: Exception) {
            checkCancelled()
            failure(TeacherContactError.REQUEST_FAILED, "AI 联系人候选整理请求失败", searchResponse.warnings)
        }
    }

    fun discover(
        input: TeacherContactSearchInput,
        checkCancelled: () -> Unit = ::checkThreadInterrupted
    ): TeacherContactResult = generate(input, checkCancelled)

    private fun normalizeInput(input: TeacherContactSearchInput): TeacherContactSearchInput? {
        val course = input.courseName.trim().takeIf { it.isNotBlank() && it.length <= MAX_COURSE_CHARS }
            ?: return null
        val teacher = input.teacherName.trim().takeIf { it.isNotBlank() && it.length <= MAX_TEACHER_CHARS }
            ?: return null
        val organization = input.organizationHint?.trim()?.takeIf(String::isNotBlank)
        if (organization != null && organization.length > MAX_ORGANIZATION_CHARS) return null
        return TeacherContactSearchInput(course, teacher, organization)
    }

    private fun sanitizeEvidence(values: List<TeacherPublicEvidence>): List<TeacherPublicEvidence> {
        val seenRefs = mutableSetOf<String>()
        return values.asSequence().mapNotNull { value ->
            val url = TeacherEvidencePolicy.normalizeHttpUrl(value.url) ?: return@mapNotNull null
            val expectedRef = TeacherEvidencePolicy.evidenceRefForUrl(url) ?: return@mapNotNull null
            if (value.evidenceRef != expectedRef || !seenRefs.add(expectedRef)) return@mapNotNull null
            val title = value.title.trim().replace(WHITESPACE, " ").take(MAX_TITLE_CHARS)
            if (title.isBlank()) return@mapNotNull null
            TeacherPublicEvidence(
                evidenceRef = expectedRef,
                title = title,
                url = url,
                snippet = value.snippet.trim().replace(WHITESPACE, " ").take(MAX_SNIPPET_CHARS)
            )
        }.take(BingRssTeacherPublicSearchSource.MAX_RESULTS).toList()
    }

    private fun failure(
        error: TeacherContactError,
        message: String,
        warnings: List<String> = emptyList()
    ) = TeacherContactResult.Failure(error, message, warnings.distinct().take(MAX_WARNINGS))

    companion object {
        private fun checkThreadInterrupted() {
            if (Thread.currentThread().isInterrupted) {
                throw CancellationException("Teacher contact lookup interrupted")
            }
        }

        private const val MAX_COURSE_CHARS = 120
        private const val MAX_TEACHER_CHARS = 80
        private const val MAX_ORGANIZATION_CHARS = 160
        private const val MAX_TITLE_CHARS = 240
        private const val MAX_SNIPPET_CHARS = 800
        private const val MAX_WARNINGS = 20
        private const val MAX_PROVENANCE_CHARS = 80
        private val WHITESPACE = Regex("""\s+""")
    }
}
