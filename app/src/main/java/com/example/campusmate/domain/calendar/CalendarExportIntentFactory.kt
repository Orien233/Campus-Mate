package com.example.campusmate.domain.calendar

import android.content.Intent
import android.provider.CalendarContract
import com.example.campusmate.data.model.StudyPlan
import com.example.campusmate.data.model.StudyTask
import com.example.campusmate.domain.ai.command.AiPlanSnapshot
import com.example.campusmate.domain.ai.command.AiRecordChange
import com.example.campusmate.domain.ai.command.AiRecordOperation
import com.example.campusmate.domain.ai.command.AiTaskSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Pure event payload computed before creating a zero-permission system calendar insert Intent. */
data class CalendarEventPayload(
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val location: String? = null,
    val description: String? = null
)

/**
 * Zero-permission system calendar export helper using CalendarContract.Events.CONTENT_URI
 * with Intent.ACTION_INSERT (opens the user's system calendar editor prefilled; no calendar permission needed).
 */
object CalendarExportIntentFactory {
    private const val MINUTE_MILLIS = 60L * 1000L
    private const val DEFAULT_TASK_EVENT_MINUTES = 30
    private val TIME_PATTERN = Regex("""^(\d{1,2}):(\d{2})$""")

    fun fromPlan(plan: StudyPlan): CalendarEventPayload? {
        return buildPlanPayload(
            title = plan.title,
            planDate = plan.planDate,
            startTime = plan.startTime,
            endTime = plan.endTime,
            plannedMinutes = plan.plannedMinutes
        )
    }

    fun fromPlanSnapshot(plan: AiPlanSnapshot): CalendarEventPayload? {
        return buildPlanPayload(
            title = plan.title,
            planDate = plan.planDate,
            startTime = plan.startTime,
            endTime = plan.endTime,
            plannedMinutes = plan.plannedMinutes
        )
    }

    fun fromTask(task: StudyTask): CalendarEventPayload? {
        val dueAt = task.dueAt ?: return null
        return CalendarEventPayload(
            title = "[DDL] ${task.title}",
            beginMillis = dueAt,
            endMillis = dueAt + DEFAULT_TASK_EVENT_MINUTES * MINUTE_MILLIS,
            description = task.description
        )
    }

    fun fromTaskSnapshot(task: AiTaskSnapshot): CalendarEventPayload? {
        val dueAt = task.dueAt ?: return null
        return CalendarEventPayload(
            title = "[DDL] ${task.title}",
            beginMillis = dueAt,
            endMillis = dueAt + DEFAULT_TASK_EVENT_MINUTES * MINUTE_MILLIS,
            description = task.description
        )
    }

    fun fromAppliedChanges(changes: List<AiRecordChange>): List<CalendarEventPayload> {
        return changes.mapNotNull { change ->
            if (change.operation == AiRecordOperation.DELETE) return@mapNotNull null
            when (val snapshot = change.after) {
                is AiPlanSnapshot -> fromPlanSnapshot(snapshot)
                is AiTaskSnapshot -> fromTaskSnapshot(snapshot)
                else -> null
            }
        }
    }

    fun buildInsertIntent(payload: CalendarEventPayload): Intent {
        return Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, payload.title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, payload.beginMillis)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, payload.endMillis)
            .apply {
                payload.location?.takeIf { it.isNotBlank() }?.let {
                    putExtra(CalendarContract.Events.EVENT_LOCATION, it)
                }
                payload.description?.takeIf { it.isNotBlank() }?.let {
                    putExtra(CalendarContract.Events.DESCRIPTION, it)
                }
            }
    }

    private fun buildPlanPayload(
        title: String,
        planDate: String,
        startTime: String?,
        endTime: String?,
        plannedMinutes: Int
    ): CalendarEventPayload? {
        val parsedDate = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(planDate.trim())
        }.getOrNull() ?: return null

        val cal = Calendar.getInstance().apply {
            time = parsedDate
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startHm = parseHourMinute(startTime) ?: (9 to 0)
        cal.set(Calendar.HOUR_OF_DAY, startHm.first)
        cal.set(Calendar.MINUTE, startHm.second)
        val beginMillis = cal.timeInMillis

        val endHm = parseHourMinute(endTime)
        val endMillis = if (endHm != null) {
            val endCal = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, endHm.first)
                set(Calendar.MINUTE, endHm.second)
            }
            if (endCal.timeInMillis > beginMillis) {
                endCal.timeInMillis
            } else {
                beginMillis + plannedMinutes.coerceAtLeast(15) * MINUTE_MILLIS
            }
        } else {
            beginMillis + plannedMinutes.coerceAtLeast(15) * MINUTE_MILLIS
        }

        return CalendarEventPayload(
            title = title.trim(),
            beginMillis = beginMillis,
            endMillis = endMillis,
            description = "CampusMate 学习计划（预计 ${plannedMinutes.coerceAtLeast(1)} 分钟）"
        )
    }

    private fun parseHourMinute(value: String?): Pair<Int, Int>? {
        val match = TIME_PATTERN.matchEntire(value?.trim().orEmpty()) ?: return null
        val hour = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return hour to minute
    }
}
