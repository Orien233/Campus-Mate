package com.example.campusmate

import com.example.campusmate.data.model.StudyPlan
import com.example.campusmate.data.model.StudyTask
import com.example.campusmate.domain.ai.command.AiPlanSnapshot
import com.example.campusmate.domain.ai.command.AiRecordChange
import com.example.campusmate.domain.ai.command.AiRecordCommandContext
import com.example.campusmate.domain.ai.command.AiRecordCommandPromptFactory
import com.example.campusmate.domain.ai.command.AiRecordCommandValidator
import com.example.campusmate.domain.ai.command.AiRecordOperation
import com.example.campusmate.domain.ai.command.AiRecordType
import com.example.campusmate.domain.ai.command.AiTaskSnapshot
import com.example.campusmate.domain.calendar.CalendarExportIntentFactory
import com.example.campusmate.domain.llm.LlmInlineData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareOrganizeCalendarTest {

    @Test
    fun calendarPayloadComputesPlanStartAndEndMillis() {
        val plan = StudyPlan(
            id = 1L,
            title = "操作系统期中复习",
            planDate = "2026-11-12",
            plannedMinutes = 90,
            startTime = "19:00",
            endTime = "20:30"
        )
        val payload = CalendarExportIntentFactory.fromPlan(plan)
        assertNotNull(payload)
        assertEquals("操作系统期中复习", payload?.title)
        assertEquals(90L * 60L * 1000L, payload!!.endMillis - payload.beginMillis)
    }

    @Test
    fun calendarPayloadHandlesTaskDeadlineAndSkipsDeletes() {
        val due = 1_794_500_000_000L
        val task = StudyTask(id = 2L, title = "提交实验报告", dueAt = due)
        val taskPayload = CalendarExportIntentFactory.fromTask(task)
        assertNotNull(taskPayload)
        assertEquals("[DDL] 提交实验报告", taskPayload?.title)
        assertEquals(due, taskPayload?.beginMillis)

        val deleteChange = AiRecordChange(
            changeId = "c1",
            recordType = AiRecordType.PLAN,
            operation = AiRecordOperation.DELETE,
            targetRef = "plan:3",
            expectedUpdatedAt = 1L,
            evidenceQuote = "删除计划",
            before = AiPlanSnapshot(3L, "旧计划", "2026-11-12", 30, "10:00", "10:30", 0, 0, 0, 0, 1L),
            after = null
        )
        val createChange = AiRecordChange(
            changeId = "c2",
            recordType = AiRecordType.TASK,
            operation = AiRecordOperation.CREATE,
            targetRef = null,
            expectedUpdatedAt = null,
            evidenceQuote = "周五交作业",
            before = null,
            after = AiTaskSnapshot(0L, null, "算法作业", "第3章", 0, 1, due, null, 0, 0L)
        )
        val exported = CalendarExportIntentFactory.fromAppliedChanges(listOf(deleteChange, createChange))
        assertEquals(1, exported.size)
        assertEquals("[DDL] 算法作业", exported.single().title)
        assertNull(CalendarExportIntentFactory.fromPlan(StudyPlan(title = "坏日期", planDate = "not-a-date")))
    }

    @Test
    fun imageAssistedRecordCommandAllowsScreenshotEvidenceWhileKeepingGuards() {
        val context = AiRecordCommandContext(
            generatedAt = 1_794_500_000_000L,
            courses = emptyList(),
            tasks = listOf(
                AiTaskSnapshot(7L, null, "计算机网络作业", null, 0, 1, null, null, 0, 100L)
            ),
            plans = emptyList()
        )
        val inlineImage = LlmInlineData("image/png", byteArrayOf(1, 2, 3, 4))
        val request = AiRecordCommandPromptFactory.buildRequest("", context, inlineImage)
        assertEquals(1, request.inlineData.size)

        val rawJson = """
            {
              "schemaVersion": 1,
              "changes": [
                {
                  "recordType": "task",
                  "operation": "update",
                  "targetRef": "task:7",
                  "evidenceQuote": "截图中通知：计网作业截止改为 2026-11-20 23:59",
                  "fields": { "dueAt": "2026-11-20 23:59" }
                },
                {
                  "recordType": "task",
                  "operation": "delete",
                  "targetRef": "task:7",
                  "evidenceQuote": "截图中说只是改期",
                  "fields": {}
                }
              ]
            }
        """.trimIndent()

        val validator = AiRecordCommandValidator()
        val imageResult = validator.parseAndValidate(rawJson, "", context, hasInlineImage = true)
        assertEquals(1, imageResult.changes.size)
        assertEquals(AiRecordOperation.UPDATE, imageResult.changes.single().operation)
        assertTrue(imageResult.warnings.any { it.contains("删除") })

        // Text-only mode still strictly rejects evidence not in originalInput
        val textOnlyResult = validator.parseAndValidate(rawJson, "完全无关的文字", context, hasInlineImage = false)
        assertTrue(textOnlyResult.changes.isEmpty())
    }
}
