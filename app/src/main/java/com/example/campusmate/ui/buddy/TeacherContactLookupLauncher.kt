package com.example.campusmate.ui.buddy

import android.app.Activity
import android.content.Intent
import com.example.campusmate.data.repository.CourseRepository
import com.example.campusmate.data.repository.LlmSettingsRepository

/** UI follow-up only after successful creation and the user's saved, explicit search consent. */
object TeacherContactLookupLauncher {
    fun launchIfEnabled(activity: Activity, createdCourseIds: List<Long>) {
        runCatching {
            if (createdCourseIds.isEmpty()) return
            val settings = LlmSettingsRepository(activity)
            val config = settings.getConfig()
            if (!config.enabled || !config.teacherLookupEnabled || !settings.hasApiKey()) return
            val courses = CourseRepository(activity)
            val eligibleIds = createdCourseIds.distinct().filter { id ->
                id > 0L && !courses.getCourseById(id)?.teacher.isNullOrBlank()
            }
            if (eligibleIds.isEmpty()) return
            activity.startActivity(
                Intent(activity, TeacherContactPreviewActivity::class.java)
                    .putExtra(TeacherContactPreviewActivity.EXTRA_COURSE_IDS, eligibleIds.toLongArray())
            )
        }
    }
}
