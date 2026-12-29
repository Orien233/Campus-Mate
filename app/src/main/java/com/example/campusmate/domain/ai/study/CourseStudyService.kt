package com.example.campusmate.domain.ai.study

import com.example.campusmate.data.model.llm.LlmProviderConfig
import com.example.campusmate.domain.llm.LlmClient
import com.example.campusmate.domain.llm.LlmClientFactory
import com.example.campusmate.domain.llm.LlmGenerateResult
import com.example.campusmate.domain.llm.LlmMessage
import com.example.campusmate.domain.llm.LlmSettingsSource

class CourseStudyService(
    private val settingsSource: LlmSettingsSource,
    private val clientFactory: (LlmProviderConfig) -> LlmClient = LlmClientFactory::create
) {
    fun askTutor(
        context: CourseStudyContext,
        mode: TutorMode,
        question: String,
        history: List<LlmMessage>
    ): CourseStudyResult<CourseTutorReply> {
        val (config, apiKey) = requireReady() ?: return CourseStudyResult.Failure("请先在 AI 设置中启用 DeepSeek 并配置 API Key")
        val trimmed = question.trim()
        if (trimmed.isBlank()) return CourseStudyResult.Failure("请输入你想探讨的问题")
        val request = CourseStudyPromptFactory.buildTutorRequest(context, mode, trimmed, history)
        return when (val res = clientFactory(config).generate(request, config, apiKey)) {
            is LlmGenerateResult.Failure -> CourseStudyResult.Failure(res.message)
            is LlmGenerateResult.Success -> {
                val reply = CourseStudyValidator.parseTutorReply(res.text)
                    ?: return CourseStudyResult.Failure("AI 导师返回格式无法解析，请重试")
                CourseStudyResult.Success(reply, res.model)
            }
        }
    }

    fun generateQuiz(
        context: CourseStudyContext,
        focusTopic: String? = null,
        count: Int = 4
    ): CourseStudyResult<List<CourseQuizQuestion>> {
        val (config, apiKey) = requireReady() ?: return CourseStudyResult.Failure("请先在 AI 设置中启用 DeepSeek 并配置 API Key")
        val request = CourseStudyPromptFactory.buildQuizRequest(context, focusTopic, count)
        return when (val res = clientFactory(config).generate(request, config, apiKey)) {
            is LlmGenerateResult.Failure -> CourseStudyResult.Failure(res.message)
            is LlmGenerateResult.Success -> {
                val questions = CourseStudyValidator.parseQuizQuestions(res.text)
                if (questions.isEmpty()) {
                    CourseStudyResult.Failure("未生成有效测验题，请尝试切换模型或重试")
                } else {
                    CourseStudyResult.Success(questions, res.model)
                }
            }
        }
    }

    fun generateFlashcards(
        context: CourseStudyContext,
        count: Int = 6
    ): CourseStudyResult<List<CourseFlashcardDraft>> {
        val (config, apiKey) = requireReady() ?: return CourseStudyResult.Failure("请先在 AI 设置中启用 DeepSeek 并配置 API Key")
        val request = CourseStudyPromptFactory.buildFlashcardsRequest(context, count)
        return when (val res = clientFactory(config).generate(request, config, apiKey)) {
            is LlmGenerateResult.Failure -> CourseStudyResult.Failure(res.message)
            is LlmGenerateResult.Success -> {
                val cards = CourseStudyValidator.parseFlashcards(res.text)
                if (cards.isEmpty()) {
                    CourseStudyResult.Failure("未生成有效闪卡，请重试")
                } else {
                    CourseStudyResult.Success(cards, res.model)
                }
            }
        }
    }

    fun generateMaterialSummary(
        context: CourseStudyContext
    ): CourseStudyResult<CourseMaterialSummary> {
        val (config, apiKey) = requireReady() ?: return CourseStudyResult.Failure("请先在 AI 设置中启用 DeepSeek 并配置 API Key")
        val request = CourseStudyPromptFactory.buildMaterialSummaryRequest(context)
        return when (val res = clientFactory(config).generate(request, config, apiKey)) {
            is LlmGenerateResult.Failure -> CourseStudyResult.Failure(res.message)
            is LlmGenerateResult.Success -> {
                val summary = CourseStudyValidator.parseMaterialSummary(res.text)
                    ?: return CourseStudyResult.Failure("课件摘要解析失败，请重试")
                CourseStudyResult.Success(summary, res.model)
            }
        }
    }

    fun distillSessionTakeaways(
        courseName: String,
        turns: List<CourseStudyChatTurn>
    ): CourseStudyResult<List<CourseSessionTakeaway>> {
        val (config, apiKey) = requireReady() ?: return CourseStudyResult.Failure("请先在 AI 设置中启用 DeepSeek 并配置 API Key")
        if (turns.size < 2) {
            return CourseStudyResult.Failure("请先与课程导师进行至少一轮对话再沉淀总结")
        }
        val request = CourseStudyPromptFactory.buildSessionDistillRequest(courseName, turns)
        return when (val res = clientFactory(config).generate(request, config, apiKey)) {
            is LlmGenerateResult.Failure -> CourseStudyResult.Failure(res.message)
            is LlmGenerateResult.Success -> {
                val takeaways = CourseStudyValidator.parseSessionTakeaways(res.text)
                if (takeaways.isEmpty()) {
                    CourseStudyResult.Failure("未提炼出可保存的学习总结，请继续互动后重试")
                } else {
                    CourseStudyResult.Success(takeaways, res.model)
                }
            }
        }
    }

    private fun requireReady(): Pair<LlmProviderConfig, String>? {
        val config = settingsSource.getConfig()
        val key = settingsSource.getApiKey()
        if (!config.enabled || key.isNullOrBlank()) return null
        return config to key
    }
}
