package com.example.campusmate.domain.ai.teacher

import com.example.campusmate.domain.llm.LlmJsonPayloadExtractor
import org.json.JSONArray
import org.json.JSONObject

class LlmTeacherContactValidator {
    data class ValidationResult(
        val candidates: List<TeacherContactCandidate>,
        val warnings: List<String>
    )

    fun parseAndValidate(
        rawText: String,
        input: TeacherContactSearchInput,
        evidence: List<TeacherPublicEvidence>
    ): ValidationResult {
        val payload = LlmJsonPayloadExtractor.extractObject(rawText)
            ?: return ValidationResult(emptyList(), listOf("模型未返回可解析的 JSON 对象"))
        val root = runCatching { JSONObject(payload) }.getOrNull()
            ?: return ValidationResult(emptyList(), listOf("模型返回的 JSON 格式无效"))
        if (root.optInt("schemaVersion", -1) != SCHEMA_VERSION) {
            return ValidationResult(emptyList(), listOf("模型返回的 schemaVersion 无效"))
        }
        val items = root.optJSONArray("candidates")
            ?: return ValidationResult(emptyList(), listOf("模型未返回 candidates 数组"))
        val evidenceByRef = evidence.associateBy(TeacherPublicEvidence::evidenceRef)
        val warnings = mutableListOf<String>()
        val candidates = mutableListOf<TeacherContactCandidate>()
        val dedupe = mutableSetOf<String>()

        for (index in 0 until minOf(items.length(), MAX_SCANNED_CANDIDATES)) {
            val item = items.optJSONObject(index) ?: continue
            val teacherName = normalizedText(item.optString("teacherName"), MAX_NAME_CHARS)
            if (!sameTeacher(teacherName, input.teacherName)) {
                warnings += "第 ${index + 1} 个候选的教师姓名与查询不一致，已忽略"
                continue
            }
            val suppliedRefs = readStrings(item.optJSONArray("evidenceRefs"), MAX_SCANNED_REFS)
            val evidenceRefs = suppliedRefs.filter(evidenceByRef::containsKey).distinct().take(MAX_EVIDENCE_REFS)
            if (evidenceRefs.size < suppliedRefs.distinct().size) {
                warnings += "第 ${index + 1} 个候选包含未知证据引用，已移除"
            }
            if (evidenceRefs.isEmpty()) {
                warnings += "第 ${index + 1} 个候选没有可核验的证据，已忽略"
                continue
            }
            val referencedEvidence = evidenceRefs.mapNotNull(evidenceByRef::get)
                .filter { containsTeacherName(it.evidenceText, input.teacherName) }
            if (referencedEvidence.isEmpty()) {
                warnings += "第 ${index + 1} 个候选的引用中没有目标教师姓名，已忽略"
                continue
            }
            val normalizedUrl = TeacherEvidencePolicy.normalizeHttpUrl(item.optString("url"))
            val matchedEvidence = referencedEvidence.firstOrNull { it.url == normalizedUrl }
            if (normalizedUrl == null || matchedEvidence == null) {
                warnings += "第 ${index + 1} 个候选的 URL 不在其引用结果中，已忽略"
                continue
            }
            val evidenceText = referencedEvidence.joinToString("\n") { it.evidenceText }
            val email = verifiedEmail(item.optNullableString("email"), evidenceText).also { verified ->
                if (item.optNullableString("email") != null && verified == null) {
                    warnings += "第 ${index + 1} 个候选的邮箱缺少原文证据，已移除"
                }
            }
            val phone = verifiedPhone(item.optNullableString("phone"), evidenceText).also { verified ->
                if (item.optNullableString("phone") != null && verified == null) {
                    warnings += "第 ${index + 1} 个候选的电话缺少原文证据，已移除"
                }
            }
            val dedupeKey = "${teacherName.lowercase()}\u0000$normalizedUrl\u0000${email.orEmpty().lowercase()}\u0000${phone.orEmpty()}"
            if (!dedupe.add(dedupeKey)) continue
            candidates += TeacherContactCandidate(
                teacherName = teacherName,
                organization = optionalText(item, "organization", MAX_ORGANIZATION_CHARS),
                department = optionalText(item, "department", MAX_DEPARTMENT_CHARS),
                role = optionalText(item, "role", MAX_ROLE_CHARS),
                bio = optionalText(item, "bio", MAX_BIO_CHARS),
                url = matchedEvidence.url,
                email = email,
                phone = phone,
                evidenceRefs = referencedEvidence.map(TeacherPublicEvidence::evidenceRef)
            )
            if (candidates.size == MAX_CANDIDATES) break
        }
        if (items.length() > MAX_CANDIDATES) warnings += "模型返回候选过多，仅保留前 $MAX_CANDIDATES 个有效候选"
        if (candidates.isEmpty()) warnings += "没有通过本地证据校验的联系人候选"
        val modelWarnings = readStrings(root.optJSONArray("warnings"), MAX_MODEL_WARNINGS)
            .map { normalizedText(it, MAX_WARNING_CHARS) }
            .filter(String::isNotBlank)
        return ValidationResult(
            candidates = candidates,
            warnings = (modelWarnings + warnings).distinct().take(MAX_COMBINED_WARNINGS)
        )
    }

    private fun sameTeacher(candidate: String, requested: String): Boolean {
        fun key(value: String) = value.lowercase().replace(WHITESPACE, "")
        return candidate.isNotBlank() && key(candidate) == key(requested)
    }

    private fun verifiedEmail(value: String?, evidenceText: String): String? {
        val email = value?.trim()?.takeIf { it.length <= MAX_EMAIL_CHARS && EMAIL_PATTERN.matches(it) }
            ?: return null
        return email.takeIf { EMAIL_PATTERN.findAll(evidenceText).any { match -> match.value.equals(it, true) } }
    }

    private fun verifiedPhone(value: String?, evidenceText: String): String? {
        val phone = value?.trim()?.takeIf { it.length <= MAX_PHONE_CHARS && PHONE_PATTERN.matches(it) }
            ?: return null
        val digits = phone.filter(Char::isDigit)
        if (digits.length !in MIN_PHONE_DIGITS..MAX_PHONE_DIGITS) return null
        // A phone must be one complete, verbatim token; never join digits across
        // prose, lines or separate search results, or accept a suffix of another number.
        return phone.takeIf { PHONE_EVIDENCE_PATTERN.findAll(evidenceText).any { match -> match.value == it } }
    }

    private fun containsTeacherName(text: String, name: String): Boolean {
        val normalized = name.trim().replace(WHITESPACE, " ")
        val normalizedEvidence = text.replace(WHITESPACE, " ")
        // Latin names need token boundaries (Ann must not match Joanne).
        val pattern = Regex("(?<![A-Za-z0-9])${Regex.escape(normalized)}(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
        return normalized.isNotBlank() && pattern.containsMatchIn(normalizedEvidence)
    }

    private fun optionalText(item: JSONObject, field: String, maxChars: Int): String? {
        return item.optNullableString(field)?.let { normalizedText(it, maxChars) }?.takeIf(String::isNotBlank)
    }

    private fun JSONObject.optNullableString(field: String): String? {
        if (!has(field) || isNull(field)) return null
        return (opt(field) as? String)?.trim()?.takeIf(String::isNotBlank)
    }

    private fun readStrings(array: JSONArray?, limit: Int): List<String> {
        if (array == null) return emptyList()
        return (0 until minOf(array.length(), limit))
            .mapNotNull { index -> (array.opt(index) as? String)?.trim()?.takeIf(String::isNotBlank) }
    }

    private fun normalizedText(value: String, maxChars: Int): String {
        return value.trim().replace(WHITESPACE, " ").take(maxChars)
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private const val MAX_CANDIDATES = 5
        private const val MAX_SCANNED_CANDIDATES = 20
        private const val MAX_EVIDENCE_REFS = 6
        private const val MAX_SCANNED_REFS = 24
        private const val MAX_MODEL_WARNINGS = 8
        private const val MAX_COMBINED_WARNINGS = 20
        private const val MAX_WARNING_CHARS = 200
        private const val MAX_NAME_CHARS = 80
        private const val MAX_ORGANIZATION_CHARS = 160
        private const val MAX_DEPARTMENT_CHARS = 160
        private const val MAX_ROLE_CHARS = 120
        private const val MAX_BIO_CHARS = 600
        private const val MAX_EMAIL_CHARS = 254
        private const val MAX_PHONE_CHARS = 60
        private const val MIN_PHONE_DIGITS = 5
        private const val MAX_PHONE_DIGITS = 20
        private val WHITESPACE = Regex("""\s+""")
        private val EMAIL_PATTERN = Regex("""[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}(?![A-Z0-9_+-])""", RegexOption.IGNORE_CASE)
        private val PHONE_PATTERN = Regex("""^\+?[0-9()\-\t .]+$""")
        private val PHONE_EVIDENCE_PATTERN = Regex("""\+?[0-9(][0-9()\-\t .]*[0-9)]""")
    }
}
