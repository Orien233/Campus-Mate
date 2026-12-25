package com.example.campusmate.domain.ai.teacher

import com.example.campusmate.domain.llm.LlmGenerateRequest
import com.example.campusmate.domain.llm.LlmPromptContract
import org.json.JSONArray
import org.json.JSONObject

object LlmTeacherContactPromptFactory {
    fun buildRequest(
        input: TeacherContactSearchInput,
        evidence: List<TeacherPublicEvidence>
    ): LlmGenerateRequest {
        require(input.courseName.isNotBlank() && input.teacherName.isNotBlank())
        require(evidence.isNotEmpty() && evidence.size <= BingRssTeacherPublicSearchSource.MAX_RESULTS)
        val inputJson = JSONObject()
            .put("courseName", input.courseName.trim())
            .put("teacherName", input.teacherName.trim())
            .put("organizationHint", input.organizationHint?.trim()?.takeIf(String::isNotBlank))
            .put("publicSearchResults", JSONArray(evidence.map(::evidenceJson)))
        return LlmGenerateRequest(
            systemPrompt = LlmPromptContract.systemPrompt(
                role = "你是 CampusMate 的教师公开联系人候选整理助手。",
                objective = "仅根据给定公开搜索结果整理可能属于目标教师的联系人候选，供本地校验和用户人工确认。",
                outputSchema = OUTPUT_SCHEMA,
                rules = RULES
            ),
            userPrompt = LlmPromptContract.userPrompt(
                instruction = "根据目标课程、教师、可选单位提示和 PUBLIC_SEARCH_RESULTS，输出最多 5 个候选。",
                inputLabel = "TEACHER_PUBLIC_SEARCH_INPUT",
                content = inputJson.toString(),
                maxChars = MAX_PROMPT_CHARS
            ),
            responseJsonOnly = true,
            promptId = PROMPT_ID,
            promptVersion = PROMPT_VERSION
        )
    }

    private fun evidenceJson(value: TeacherPublicEvidence) = JSONObject()
        .put("evidenceRef", value.evidenceRef)
        .put("title", value.title)
        .put("url", value.url)
        .put("snippet", value.snippet)

    private val RULES = listOf(
        "只能使用 PUBLIC_SEARCH_RESULTS 中提供的信息，不得联网、猜测或补全缺失资料。",
        "每个候选必须引用至少一个输入中存在的 evidenceRef；不得编造引用。",
        "候选 URL 对应结果的 title 或 snippet 必须明确出现目标教师姓名；联系方式只能从同样包含该姓名的引用中提取，不能拼接不同人的信息。",
        "url 必须逐字选自被引用搜索结果的 url，且必须是 http 或 https；有同等证据时优先 https。",
        "email 和 phone 仅在被引用结果的 title 或 snippet 中逐字出现时输出，否则使用 JSON null。",
        "不得将分散数字拼接为电话，不得从较长邮箱或电话号码截取片段，不得输出私人住址、私人社交账号等无关资料。",
        "teacherName 应与目标教师一致；organization、department、role、bio 不确定时使用 JSON null。",
        "同名、单位不确定或结果相互冲突时保留多个候选并写 warnings，不要断言身份已确认。"
    )

    private val OUTPUT_SCHEMA = """
        {
          "schemaVersion": 1,
          "candidates": [{
            "teacherName": "教师姓名",
            "organization": "单位或 null",
            "department": "院系或 null",
            "role": "职务/职称或 null",
            "bio": "简短公开简介或 null",
            "url": "被引用结果中的 http/https URL",
            "email": "公开邮箱或 null",
            "phone": "公开电话或 null",
            "evidenceRefs": ["teacher-search:..."]
          }],
          "warnings": ["身份或证据不确定性"]
        }
    """.trimIndent()

    const val PROMPT_ID = "campusmate.teacher.contact"
    const val PROMPT_VERSION = 1
    const val PROMPT_TAG = "campusmate.teacher.contact@v1"
    private const val MAX_PROMPT_CHARS = 32_000
}
