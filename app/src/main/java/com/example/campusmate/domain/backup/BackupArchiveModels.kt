package com.example.campusmate.domain.backup

import com.example.campusmate.data.model.AiMemory
import com.example.campusmate.data.model.Course
import com.example.campusmate.data.model.CourseMaterial
import com.example.campusmate.data.model.FocusSession
import com.example.campusmate.data.model.ImportLog
import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.data.model.StudyPlan
import com.example.campusmate.data.model.StudyRecord
import com.example.campusmate.data.model.StudyTask
import com.example.campusmate.data.model.TaskAttachment
import com.example.campusmate.data.repository.SettingsSectionTimeSlot

/** Metadata header stored in manifest.json inside a CampusMate backup archive. */
data class BackupManifest(
    val backupVersion: Int = CURRENT_BACKUP_VERSION,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val appVersion: String,
    val counts: BackupRecordCounts
) {
    companion object {
        const val CURRENT_BACKUP_VERSION = 1
        const val CURRENT_SCHEMA_VERSION = 6
    }
}

data class BackupRecordCounts(
    val courses: Int = 0,
    val tasks: Int = 0,
    val plans: Int = 0,
    val focusSessions: Int = 0,
    val studyRecords: Int = 0,
    val importLogs: Int = 0,
    val contacts: Int = 0,
    val taskAttachments: Int = 0,
    val aiMemories: Int = 0,
    val courseMaterials: Int = 0,
    val studyFlashcards: Int = 0
) {
    val totalRecords: Int
        get() = courses + tasks + plans + focusSessions + studyRecords +
            importLogs + contacts + taskAttachments + aiMemories +
            courseMaterials + studyFlashcards
}

/** Non-sensitive DeepSeek preferences. Strictly excludes API Key and auth secrets. */
data class BackupLlmSettingsSnapshot(
    val enabled: Boolean,
    val scheduleParseEnabled: Boolean,
    val taskParseEnabled: Boolean,
    val planGenerateEnabled: Boolean,
    val dashboardAdviceEnabled: Boolean,
    val fileAnalysisEnabled: Boolean,
    val teacherLookupEnabled: Boolean,
    val multimodalCapability: String,
    val scheduleParseMode: String,
    val baseUrl: String,
    val model: String,
    val temperature: Float,
    val timeoutMillis: Int,
    val maxOutputTokens: Int
)

/** Non-sensitive app settings stored in settings.json inside the backup archive. */
data class BackupSettingsSnapshot(
    val dailyGoalMinutes: Int,
    val reminderEnabled: Boolean,
    val immersiveModeEnabled: Boolean,
    val weatherCity: String,
    val focusDndEnabled: Boolean,
    val notificationFilterEnabled: Boolean,
    val planEarliestTime: String,
    val planLatestTime: String,
    val semesterStartDate: String?,
    val sectionTimeSlots: List<SettingsSectionTimeSlot>,
    val aiMemoryEnabled: Boolean,
    val llm: BackupLlmSettingsSnapshot?
)

/** Full in-memory representation of one modular CampusMate ZIP backup archive. */
data class BackupBundle(
    val manifest: BackupManifest,
    val settings: BackupSettingsSnapshot? = null,
    val courses: List<Course> = emptyList(),
    val tasks: List<StudyTask> = emptyList(),
    val plans: List<StudyPlan> = emptyList(),
    val focusSessions: List<FocusSession> = emptyList(),
    val studyRecords: List<StudyRecord> = emptyList(),
    val importLogs: List<ImportLog> = emptyList(),
    val contacts: List<StudyBuddy> = emptyList(),
    val taskAttachments: List<TaskAttachment> = emptyList(),
    val aiMemories: List<AiMemory> = emptyList(),
    val courseMaterials: List<CourseMaterial> = emptyList(),
    val studyFlashcards: List<StudyFlashcard> = emptyList(),
    val warnings: List<String> = emptyList()
) {
    fun actualCounts(): BackupRecordCounts = BackupRecordCounts(
        courses = courses.size,
        tasks = tasks.size,
        plans = plans.size,
        focusSessions = focusSessions.size,
        studyRecords = studyRecords.size,
        importLogs = importLogs.size,
        contacts = contacts.size,
        taskAttachments = taskAttachments.size,
        aiMemories = aiMemories.size,
        courseMaterials = courseMaterials.size,
        studyFlashcards = studyFlashcards.size
    )
}

enum class BackupArchiveError {
    INVALID_ARCHIVE,
    UNSAFE_ENTRY_PATH,
    TOO_MANY_ENTRIES,
    ARCHIVE_TOO_LARGE,
    MISSING_MANIFEST,
    UNSUPPORTED_VERSION,
    CORRUPTED_JSON
}

class BackupArchiveException(
    val error: BackupArchiveError,
    message: String
) : IllegalArgumentException(message)
