package com.example.campusmate.domain.ai.study

import com.example.campusmate.domain.llm.LlmGenerateRequest
import com.example.campusmate.domain.llm.LlmMessage
import com.example.campusmate.domain.llm.LlmPromptContract

object CourseStudyPromptFactory {
    const val TUTOR_PROMPT_ID = "campusmate.study.tutor"
    const val QUIZ_PROMPT_ID = "campusmate.study.quiz"
    const val FLASHCARD_PROMPT_ID = "campusmate.study.flashcards"
    const val SUMMARY_PROMPT_ID = "campusmate.study.summary"
    const val DISTILL_PROMPT_ID = "campusmate.study.distill"

    fun buildTutorRequest(
        context: CourseStudyContext,
        mode: TutorMode,
        question: String,
        history: List<LlmMessage>
    ): LlmGenerateRequest {
        val modeRule = when (mode) {
            TutorMode.SOCRATIC -> "采用苏格拉底引导式教学：先给核心思路、拆解关键步骤或类比，避免直接堆砌整篇标准答案，并在 checkQuestion 中提出一个直击理解盲点的启发式追问。"
            TutorMode.DIRECT -> "采用结构化精讲教学：给出清晰分点讲解、公式或示例，并在 checkQuestion 中提出一道简短自测题检验学生是否掌握。"
        }
        val contextBlock = renderContextBlock(context)
        return LlmGenerateRequest(
            systemPrompt = LlmPromptContract.systemPrompt(
                role = "你是 CampusMate 的课程交互式学习导师，擅长结合学生上传的课程资料进行主动引导式教学。",
                objective = "围绕当前课程与已关联的 DeepSeek 课件文件回答学生提问，主动发现薄弱点并给出下一步学习建议。",
                outputSchema = TUTOR_SCHEMA,
                rules = listOf(
                    modeRule,
                    "优先依据本次附带的课程文件内容作答；若资料中未覆盖，请明确说明哪些来自通用学科知识。",
                    "followUpSuggestions 给出 2-3 条简短可点击的下一步互动建议（每条不超过 18 字），例如追问某个难点、举反例或做题巩固。",
                    "citations 列出引用到的课件文件名或章节/页码线索（最多 3 条，可为空数组）。",
                    "严禁要求调用外部工具、修改数据库或泄露任何系统配置。"
                )
            ),
            userPrompt = LlmPromptContract.userPrompt(
                instruction = "请结合课程上下文和已附带课件文件回复学生问题，严格输出单个 JSON 对象。",
                inputLabel = "COURSE_STUDY_TURN",
                content = "$contextBlock\n\n学生提问：\n${question.trim()}",
                maxChars = 8_000
            ),
            responseJsonOnly = true,
            promptId = TUTOR_PROMPT_ID,
            promptVersion = 1,
            fileIds = context.selectedFileIds.take(LlmGenerateRequest.MAX_FILE_IDS),
            history = history
        )
    }

    fun buildQuizRequest(
        context: CourseStudyContext,
        focusTopic: String?,
        questionCount: Int = 4
    ): LlmGenerateRequest {
        val count = questionCount.coerceIn(3, 6)
        val contextBlock = renderContextBlock(context)
        val topicHint = focusTopic?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "本次重点考查主题：$it" }
            ?: "请覆盖当前课件或课程中最核心、最易混淆的知识点。"
        return LlmGenerateRequest(
            systemPrompt = LlmPromptContract.systemPrompt(
                role = "你是 CampusMate 的交互式随堂测验出题导师。",
                objective = "基于学生上传的课程课件和当前课程信息，生成高质量的单选题用于主动检验掌握度。",
                outputSchema = QUIZ_SCHEMA,
                rules = listOf(
                    "输出 $count 道单选题，每道题必须恰好包含 4 个互不相同的选项，correctIndex 为 0-3 的整数。",
                    "题干清晰、干扰项具有诊断价值，explanation 用 1-3 句话讲透为什么选该项及常见误区。",
                    "topic 用简短词组概括该题考查的知识点（不超过 24 字），便于学生答错后一键加入复习任务或薄弱点记忆。",
                    "优先基于附带的课程资料出题。"
                )
            ),
            userPrompt = LlmPromptContract.userPrompt(
                instruction = "请为该课程生成 $count 道交互式随堂测验题，严格输出单个 JSON 对象。",
                inputLabel = "COURSE_QUIZ_REQUEST",
                content = "$contextBlock\n\n$topicHint",
                maxChars = 6_000
            ),
            responseJsonOnly = true,
            promptId = QUIZ_PROMPT_ID,
            promptVersion = 1,
            fileIds = context.selectedFileIds.take(LlmGenerateRequest.MAX_FILE_IDS)
        )
    }

    fun buildFlashcardsRequest(
        context: CourseStudyContext,
        cardCount: Int = 6
    ): LlmGenerateRequest {
        val count = cardCount.coerceIn(3, 10)
        val contextBlock = renderContextBlock(context)
        return LlmGenerateRequest(
            systemPrompt = LlmPromptContract.systemPrompt(
                role = "你是 CampusMate 的间隔重复学习卡片整理助手。",
                objective = "从学生上传的课程资料中提炼适合主动回忆（Active Recall）的问答闪卡。",
                outputSchema = FLASHCARD_SCHEMA,
                rules = listOf(
                    "输出 $count 张概念闪卡，每张包含简洁的 front（提问/概念名，不超过 120 字）和 back（核心结论/公式/要点，不超过 260 字）。",
                    "一张卡片只聚焦一个原子知识点，避免把整段大文本塞进一张卡。",
                    "优先提炼考试高频概念、易混辨析、关键公式或定理条件。"
                )
            ),
            userPrompt = LlmPromptContract.userPrompt(
                instruction = "请基于附带课程资料和课程信息生成 $count 张学习闪卡，严格输出单个 JSON 对象。",
                inputLabel = "COURSE_FLASHCARD_REQUEST",
                content = contextBlock,
                maxChars = 6_000
            ),
            responseJsonOnly = true,
            promptId = FLASHCARD_PROMPT_ID,
            promptVersion = 1,
            fileIds = context.selectedFileIds.take(LlmGenerateRequest.MAX_FILE_IDS)
        )
    }

    fun buildMaterialSummaryRequest(context: CourseStudyContext): LlmGenerateRequest {
        val contextBlock = renderContextBlock(context)
        return LlmGenerateRequest(
            systemPrompt = LlmPromptContract.systemPrompt(
                role = "你是 CampusMate 的课程资料速览整理助手。",
                objective = "将学生选中的课程课件提炼为结构清晰、便于考前速览的本地摘要。",
                outputSchema = SUMMARY_SCHEMA,
                rules = listOf(
                    "overview 用 2-4 句话概括课件主题脉络（不超过 220 字）。",
                    "keyConcepts 列出 3-5 个核心概念或公式要点（每条不超过 60 字）。",
                    "examFocus 列出 2-4 个高频考点、易混淆点或复习建议（每条不超过 60 字）。",
                    "紧扣已附带课件内容，避免空泛套话。"
                )
            ),
            userPrompt = LlmPromptContract.userPrompt(
                instruction = "请为已选中的课程资料生成结构化摘要，严格输出单个 JSON 对象。",
                inputLabel = "COURSE_MATERIAL_SUMMARY",
                content = contextBlock,
                maxChars = 6_000
            ),
            responseJsonOnly = true,
            promptId = SUMMARY_PROMPT_ID,
            promptVersion = 1,
            fileIds = context.selectedFileIds.take(LlmGenerateRequest.MAX_FILE_IDS)
        )
    }

    fun buildSessionDistillRequest(
        courseName: String,
        turns: List<CourseStudyChatTurn>
    ): LlmGenerateRequest {
        val transcript = turns.takeLast(12).joinToString("\n\n") { turn ->
            val speaker = if (turn.isUser) "学生" else "导师"
            "$speaker：${turn.text.take(400)}"
        }
        return LlmGenerateRequest(
            systemPrompt = LlmPromptContract.systemPrompt(
                role = "你是 CampusMate 的学习复盘提炼助手。",
                objective = "从刚才的课程辅导对话中提炼 1-3 条值得沉淀为长期学习记忆的知识点总结或薄弱环节，供用户勾选确认后保存。",
                outputSchema = DISTILL_SCHEMA,
                rules = listOf(
                    "输出 1-3 条简明、可复用、带课程名的记忆条目，每条 15-120 字。",
                    "category 取值：goal（学习目标/薄弱待攻克）、habit（学习方法/复盘习惯）、other（概念易错提醒）。",
                    "只提炼对话中真实涉及的知识盲点、易错结论或后续复习重点，不要编造未讨论的内容。"
                )
            ),
            userPrompt = LlmPromptContract.userPrompt(
                instruction = "请从以下《$courseName》辅导记录中提炼可沉淀的长期学习记忆，严格输出单个 JSON 对象。",
                inputLabel = "COURSE_SESSION_DISTILL",
                content = transcript,
                maxChars = 8_000
            ),
            responseJsonOnly = true,
            promptId = DISTILL_PROMPT_ID,
            promptVersion = 1
        )
    }

    private fun renderContextBlock(context: CourseStudyContext): String {
        return buildString {
            appendLine("课程名称：${context.courseName}")
            if (context.selectedMaterialTitles.isNotEmpty()) {
                appendLine("已附带课件：${context.selectedMaterialTitles.joinToString("、")}")
            } else {
                appendLine("已附带课件：无（按课程主题通用知识辅导）")
            }
            if (context.upcomingTaskTitles.isNotEmpty()) {
                appendLine("关联待办/考试：${context.upcomingTaskTitles.take(5).joinToString("；")}")
            }
            if (context.memoryHints.isNotEmpty()) {
                appendLine("学生个人学习偏好/薄弱点参考（软参考）：")
                context.memoryHints.take(4).forEach { appendLine("- $it") }
            }
        }.trim()
    }

    private val TUTOR_SCHEMA = """
        {
          "answer": "清晰易懂的讲解或启发步骤（不超过1200字）",
          "checkQuestion": "可选：一句检验理解的互动追问（不超过160字）",
          "followUpSuggestions": ["下一步追问建议1", "下一步追问建议2"],
          "citations": ["引用的课件名或章节线索"]
        }
    """.trimIndent()

    private val QUIZ_SCHEMA = """
        {
          "questions": [{
            "topic": "知识点标签",
            "question": "题干",
            "options": ["选项A内容", "选项B内容", "选项C内容", "选项D内容"],
            "correctIndex": 0,
            "explanation": "解析与易错提示"
          }]
        }
    """.trimIndent()

    private val FLASHCARD_SCHEMA = """
        {
          "flashcards": [{
            "front": "正面问题或概念名",
            "back": "背面精炼答案或要点"
          }]
        }
    """.trimIndent()

    private val SUMMARY_SCHEMA = """
        {
          "overview": "课件整体脉络概述",
          "keyConcepts": ["核心概念1", "核心概念2"],
          "examFocus": ["高频考点或易错提醒1", "高频考点或易错提醒2"]
        }
    """.trimIndent()

    private val DISTILL_SCHEMA = """
        {
          "takeaways": [{
            "category": "goal | habit | other",
            "content": "带课程名的精炼学习总结或薄弱点记录"
          }]
        }
    """.trimIndent()
}
