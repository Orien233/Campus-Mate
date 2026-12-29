package com.example.campusmate.ui.buddy

import android.content.Context
import com.example.campusmate.R
import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.util.DateTimeUtils

object BuddyUiFormatter {
    fun optional(value: String?, fallback: String = "未填写"): String = value.orEmpty().ifBlank { fallback }

    fun field(context: Context, labelRes: Int, value: String?): String =
        context.getString(R.string.profile_field_value, context.getString(labelRes), optional(value))

    fun sourceLabel(context: Context, source: Int): String {
        return when (source) {
            StudyBuddy.SOURCE_AI_TEACHER -> context.getString(R.string.buddy_source_ai_teacher)
            else -> context.getString(R.string.buddy_source_manual)
        }
    }

    fun addedAtLabel(context: Context, addedAt: Long): String {
        return if (addedAt > 0L) {
            context.getString(R.string.buddy_added_at, DateTimeUtils.formatDateTime(addedAt))
        } else {
            context.getString(R.string.buddy_added_at, optional(null))
        }
    }

    fun schoolLine(school: String?, major: String?, grade: String?): String {
        return listOfNotNull(
            school?.trim()?.takeIf { it.isNotEmpty() },
            major?.trim()?.takeIf { it.isNotEmpty() },
            grade?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString(" · ").ifBlank { "未填写单位信息" }
    }
}
