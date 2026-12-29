package com.example.campusmate.data.repository

import android.content.Context
import com.example.campusmate.data.db.CampusMateContract

/** Maintenance operations for local data cleanup, scoped behind ContentResolver. */
class DataMaintenanceRepository(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun clearAllData(): DataClearResult {
        val flashcardCount = resolver.delete(CampusMateContract.StudyFlashcards.CONTENT_URI, null, null)
        val materialCount = resolver.delete(CampusMateContract.CourseMaterials.CONTENT_URI, null, null)
        val memoryCount = resolver.delete(CampusMateContract.AiMemories.CONTENT_URI, null, null)
        val planCount = resolver.delete(CampusMateContract.StudyPlans.CONTENT_URI, null, null)
        val attachmentCount = resolver.delete(CampusMateContract.TaskAttachments.CONTENT_URI, null, null)
        val weatherCount = resolver.delete(CampusMateContract.WeatherCache.CONTENT_URI, null, null)
        val buddyCount = resolver.delete(CampusMateContract.StudyBuddies.CONTENT_URI, null, null)
        val studyRecordCount = resolver.delete(CampusMateContract.StudyRecords.CONTENT_URI, null, null)
        val focusSessionCount = resolver.delete(CampusMateContract.FocusSessions.CONTENT_URI, null, null)
        val importLogCount = resolver.delete(CampusMateContract.ImportLogs.CONTENT_URI, null, null)
        val taskCount = resolver.delete(CampusMateContract.StudyTasks.CONTENT_URI, null, null)
        val courseCount = resolver.delete(CampusMateContract.Courses.CONTENT_URI, null, null)
        return DataClearResult(
            courseCount = courseCount,
            taskCount = taskCount,
            focusSessionCount = focusSessionCount,
            studyRecordCount = studyRecordCount,
            importLogCount = importLogCount,
            buddyCount = buddyCount,
            weatherCount = weatherCount,
            planCount = planCount,
            attachmentCount = attachmentCount,
            memoryCount = memoryCount,
            materialCount = materialCount,
            flashcardCount = flashcardCount
        )
    }
}

data class DataClearResult(
    val courseCount: Int,
    val taskCount: Int,
    val focusSessionCount: Int,
    val studyRecordCount: Int,
    val importLogCount: Int,
    val buddyCount: Int = 0,
    val weatherCount: Int = 0,
    val planCount: Int = 0,
    val attachmentCount: Int = 0,
    val memoryCount: Int = 0,
    val materialCount: Int = 0,
    val flashcardCount: Int = 0
) {
    val totalCount: Int
        get() = courseCount + taskCount + focusSessionCount + studyRecordCount + importLogCount + buddyCount + weatherCount + planCount + attachmentCount + memoryCount + materialCount + flashcardCount
}
