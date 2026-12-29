package com.example.campusmate.data.repository

import android.content.ContentValues
import android.content.Context
import android.provider.BaseColumns
import com.example.campusmate.data.db.CampusMateContract.AiMemories
import com.example.campusmate.data.db.CampusMateContract.CourseMaterials
import com.example.campusmate.data.db.CampusMateContract.Courses
import com.example.campusmate.data.db.CampusMateContract.FocusSessions
import com.example.campusmate.data.db.CampusMateContract.ImportLogs
import com.example.campusmate.data.db.CampusMateContract.StudyBuddies
import com.example.campusmate.data.db.CampusMateContract.StudyFlashcards
import com.example.campusmate.data.db.CampusMateContract.StudyPlans
import com.example.campusmate.data.db.CampusMateContract.StudyRecords
import com.example.campusmate.data.db.CampusMateContract.StudyTasks
import com.example.campusmate.data.db.CampusMateContract.TaskAttachments
import com.example.campusmate.data.model.AiMemory
import com.example.campusmate.data.model.Course
import com.example.campusmate.data.model.FocusSession
import com.example.campusmate.data.model.ImportLog
import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.data.model.StudyPlan
import com.example.campusmate.data.model.StudyRecord
import com.example.campusmate.data.model.StudyTask
import com.example.campusmate.data.model.TaskAttachment
import com.example.campusmate.data.model.llm.LlmMultimodalCapability
import com.example.campusmate.data.model.llm.LlmProviderConfig
import com.example.campusmate.data.model.llm.LlmScheduleParseMode
import com.example.campusmate.domain.backup.BackupBundle
import com.example.campusmate.domain.backup.BackupLlmSettingsSnapshot
import com.example.campusmate.domain.backup.BackupManifest
import com.example.campusmate.domain.backup.BackupRecordCounts
import com.example.campusmate.domain.backup.BackupSettingsSnapshot
import com.example.campusmate.domain.backup.BackupZipCodec
import com.example.campusmate.util.DateTimeUtils
import com.example.campusmate.util.DbUtils.getNullableLong
import com.example.campusmate.util.DbUtils.getNullableString
import com.example.campusmate.util.DbUtils.getRequiredInt
import com.example.campusmate.util.DbUtils.getRequiredLong
import com.example.campusmate.util.DbUtils.getRequiredString
import java.io.InputStream
import java.io.OutputStream

/**
 * Exports and restores modular CampusMate ZIP backup archives strictly via ContentResolver
 * and repositories. Never reads, exports, or overwrites the encrypted DeepSeek API Key.
 */
class BackupArchiveRepository(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val settingsRepository = SettingsRepository(appContext)
    private val llmSettingsRepository = LlmSettingsRepository(appContext)
    private val dataMaintenanceRepository = DataMaintenanceRepository(appContext)
    private val dashboardAdviceCacheRepository = DashboardAdviceCacheRepository(appContext)
    private val courseRepository = CourseRepository(appContext)
    private val taskRepository = TaskRepository(appContext)
    private val studyPlanRepository = StudyPlanRepository(appContext)
    private val studyBuddyRepository = StudyBuddyRepository(appContext)
    private val courseMaterialRepository = CourseMaterialRepository(appContext)

    fun exportToStream(outputStream: OutputStream, appVersion: String): BackupManifest {
        val now = DateTimeUtils.nowMillis()
        val courses = courseRepository.getAllCourses()
        val activeCourseIds = courses.map(Course::id).toSet()
        val tasks = taskRepository.getAllTasks()
        val activeTaskIds = tasks.map(StudyTask::id).toSet()
        val plans = studyPlanRepository.getAllPlans()
        val focusSessions = queryAllFocusSessions()
        val studyRecords = queryAllStudyRecords()
        val importLogs = queryAllImportLogs()
        val contacts = studyBuddyRepository.getAllBuddies()
        val attachments = queryAllTaskAttachments().filter { it.taskId in activeTaskIds }
        val memories = queryAllAiMemories()
        val materials = courseMaterialRepository.getAllMaterials().filter { it.courseId in activeCourseIds }
        val flashcards = queryAllFlashcards().filter { it.courseId in activeCourseIds }

        val bundle = BackupBundle(
            manifest = BackupManifest(
                exportedAt = now,
                appVersion = appVersion,
                counts = BackupRecordCounts()
            ),
            settings = captureSettingsSnapshot(),
            courses = courses,
            tasks = tasks,
            plans = plans,
            focusSessions = focusSessions,
            studyRecords = studyRecords,
            importLogs = importLogs,
            contacts = contacts,
            taskAttachments = attachments,
            aiMemories = memories,
            courseMaterials = materials,
            studyFlashcards = flashcards
        )
        BackupZipCodec.write(bundle, outputStream)
        return bundle.manifest.copy(counts = bundle.actualCounts())
    }

    fun inspectFromStream(inputStream: InputStream): BackupBundle {
        return BackupZipCodec.read(inputStream)
    }

    fun restoreBundle(bundle: BackupBundle): BackupRecordCounts {
        dataMaintenanceRepository.clearAllData()
        dashboardAdviceCacheRepository.clear()

        val now = DateTimeUtils.nowMillis()
        val restoredCourses = bulkInsert(Courses.CONTENT_URI, bundle.courses.map { c ->
            ContentValues().apply {
                if (c.id > 0L) put(BaseColumns._ID, c.id)
                put(Courses.COLUMN_NAME, c.name)
                put(Courses.COLUMN_TEACHER, c.teacher)
                put(Courses.COLUMN_CLASSROOM, c.classroom)
                put(Courses.COLUMN_WEEKDAY, c.weekday)
                put(Courses.COLUMN_START_SECTION, c.startSection)
                put(Courses.COLUMN_END_SECTION, c.endSection)
                put(Courses.COLUMN_START_WEEK, c.startWeek)
                put(Courses.COLUMN_END_WEEK, c.endWeek)
                put(Courses.COLUMN_WEEK_TYPE, c.weekType)
                put(Courses.COLUMN_COLOR, c.color)
                put(Courses.COLUMN_NOTE, c.note)
                put(Courses.COLUMN_CREATED_AT, c.createdAt.takeIf { it > 0L } ?: now)
                put(Courses.COLUMN_UPDATED_AT, c.updatedAt.takeIf { it > 0L } ?: now)
                put(Courses.COLUMN_IS_DELETED, if (c.isDeleted) 1 else 0)
            }
        })

        val restoredTasks = bulkInsert(StudyTasks.CONTENT_URI, bundle.tasks.map { t ->
            ContentValues().apply {
                if (t.id > 0L) put(BaseColumns._ID, t.id)
                t.courseId?.let { put(StudyTasks.COLUMN_COURSE_ID, it) }
                put(StudyTasks.COLUMN_TITLE, t.title)
                put(StudyTasks.COLUMN_DESCRIPTION, t.description)
                put(StudyTasks.COLUMN_TYPE, t.type)
                put(StudyTasks.COLUMN_PRIORITY, t.priority)
                t.dueAt?.let { put(StudyTasks.COLUMN_DUE_AT, it) }
                t.remindAt?.let { put(StudyTasks.COLUMN_REMIND_AT, it) }
                put(StudyTasks.COLUMN_STATUS, t.status)
                put(StudyTasks.COLUMN_CREATED_AT, t.createdAt.takeIf { it > 0L } ?: now)
                put(StudyTasks.COLUMN_UPDATED_AT, t.updatedAt.takeIf { it > 0L } ?: now)
                put(StudyTasks.COLUMN_IS_DELETED, if (t.isDeleted) 1 else 0)
            }
        })

        val restoredFocus = bulkInsert(FocusSessions.CONTENT_URI, bundle.focusSessions.map { f ->
            ContentValues().apply {
                if (f.id > 0L) put(BaseColumns._ID, f.id)
                f.taskId?.let { put(FocusSessions.COLUMN_TASK_ID, it) }
                f.courseId?.let { put(FocusSessions.COLUMN_COURSE_ID, it) }
                put(FocusSessions.COLUMN_PLANNED_DURATION_SEC, f.plannedDurationSec)
                put(FocusSessions.COLUMN_ACTUAL_DURATION_SEC, f.actualDurationSec)
                f.startAt?.let { put(FocusSessions.COLUMN_START_AT, it) }
                f.endAt?.let { put(FocusSessions.COLUMN_END_AT, it) }
                put(FocusSessions.COLUMN_STATUS, f.status)
                put(FocusSessions.COLUMN_PAUSE_COUNT, f.pauseCount)
                put(FocusSessions.COLUMN_INTERRUPT_COUNT, f.interruptCount)
                put(FocusSessions.COLUMN_CREATED_AT, f.createdAt.takeIf { it > 0L } ?: now)
            }
        })

        val restoredRecords = bulkInsert(StudyRecords.CONTENT_URI, bundle.studyRecords.map { r ->
            ContentValues().apply {
                if (r.id > 0L) put(BaseColumns._ID, r.id)
                r.taskId?.let { put(StudyRecords.COLUMN_TASK_ID, it) }
                r.courseId?.let { put(StudyRecords.COLUMN_COURSE_ID, it) }
                r.focusSessionId?.let { put(StudyRecords.COLUMN_FOCUS_SESSION_ID, it) }
                put(StudyRecords.COLUMN_TITLE, r.title)
                put(StudyRecords.COLUMN_DURATION_SEC, r.durationSec)
                put(StudyRecords.COLUMN_RECORD_DATE, r.recordDate)
                r.startAt?.let { put(StudyRecords.COLUMN_START_AT, it) }
                r.endAt?.let { put(StudyRecords.COLUMN_END_AT, it) }
                put(StudyRecords.COLUMN_SOURCE, r.source)
                put(StudyRecords.COLUMN_NOTE, r.note)
                put(StudyRecords.COLUMN_CREATED_AT, r.createdAt.takeIf { it > 0L } ?: now)
            }
        })

        val restoredLogs = bulkInsert(ImportLogs.CONTENT_URI, bundle.importLogs.map { l ->
            ContentValues().apply {
                if (l.id > 0L) put(BaseColumns._ID, l.id)
                put(ImportLogs.COLUMN_SOURCE_TYPE, l.sourceType)
                put(ImportLogs.COLUMN_IMPORTED_COUNT, l.importedCount)
                put(ImportLogs.COLUMN_SKIPPED_COUNT, l.skippedCount)
                put(ImportLogs.COLUMN_CONFLICT_COUNT, l.conflictCount)
                put(ImportLogs.COLUMN_CREATED_AT, l.createdAt.takeIf { it > 0L } ?: now)
                put(ImportLogs.COLUMN_MESSAGE, l.message)
            }
        })

        val restoredContacts = bulkInsert(StudyBuddies.CONTENT_URI, bundle.contacts.map { b ->
            ContentValues().apply {
                if (b.id > 0L) put(BaseColumns._ID, b.id)
                put(StudyBuddies.COLUMN_NICKNAME, b.nickname)
                put(StudyBuddies.COLUMN_SCHOOL, b.school)
                put(StudyBuddies.COLUMN_MAJOR, b.major)
                put(StudyBuddies.COLUMN_GRADE, b.grade)
                put(StudyBuddies.COLUMN_BIO, b.bio)
                put(StudyBuddies.COLUMN_URL, b.url)
                put(StudyBuddies.COLUMN_EMAIL, b.email)
                put(StudyBuddies.COLUMN_PHONE, b.phone)
                put(StudyBuddies.COLUMN_SOURCE, b.source)
                put(StudyBuddies.COLUMN_ADDED_AT, b.addedAt.takeIf { it > 0L } ?: now)
                put(StudyBuddies.COLUMN_NOTE, b.note)
            }
        })

        val restoredPlans = bulkInsert(StudyPlans.CONTENT_URI, bundle.plans.map { p ->
            p.toContentValues(
                createdAt = p.createdAt.takeIf { it > 0L } ?: now,
                updatedAt = p.updatedAt.takeIf { it > 0L } ?: now
            )
        })

        val restoredAttachments = bulkInsert(TaskAttachments.CONTENT_URI, bundle.taskAttachments.map { a ->
            ContentValues().apply {
                if (a.id > 0L) put(BaseColumns._ID, a.id)
                put(TaskAttachments.COLUMN_TASK_ID, a.taskId)
                put(TaskAttachments.COLUMN_URI, a.uri)
                put(TaskAttachments.COLUMN_MIME_TYPE, a.mimeType)
                put(TaskAttachments.COLUMN_TITLE, a.title)
                put(TaskAttachments.COLUMN_CREATED_AT, a.createdAt.takeIf { it > 0L } ?: now)
            }
        })

        val restoredMemories = bulkInsert(AiMemories.CONTENT_URI, bundle.aiMemories.map { m ->
            ContentValues().apply {
                if (m.id > 0L) put(BaseColumns._ID, m.id)
                put(AiMemories.COLUMN_CATEGORY, m.category)
                put(AiMemories.COLUMN_CONTENT, m.content)
                put(AiMemories.COLUMN_IS_ENABLED, if (m.isEnabled) 1 else 0)
                put(AiMemories.COLUMN_IS_PINNED, if (m.isPinned) 1 else 0)
                m.expiresAt?.let { put(AiMemories.COLUMN_EXPIRES_AT, it) }
                put(AiMemories.COLUMN_CREATED_AT, m.createdAt.takeIf { it > 0L } ?: now)
                put(AiMemories.COLUMN_UPDATED_AT, m.updatedAt.takeIf { it > 0L } ?: now)
            }
        })

        val restoredMaterials = bulkInsert(CourseMaterials.CONTENT_URI, bundle.courseMaterials.map { m ->
            ContentValues().apply {
                if (m.id > 0L) put(BaseColumns._ID, m.id)
                put(CourseMaterials.COLUMN_COURSE_ID, m.courseId)
                put(CourseMaterials.COLUMN_TITLE, m.title)
                put(CourseMaterials.COLUMN_MIME_TYPE, m.mimeType)
                put(CourseMaterials.COLUMN_FILE_SIZE_BYTES, m.fileSizeBytes)
                put(CourseMaterials.COLUMN_DEEPSEEK_FILE_ID, m.deepSeekFileId)
                put(CourseMaterials.COLUMN_PARSE_PURPOSE, m.parsePurpose)
                put(CourseMaterials.COLUMN_SUMMARY, m.summary)
                put(CourseMaterials.COLUMN_CREATED_AT, m.createdAt.takeIf { it > 0L } ?: now)
            }
        })

        val restoredFlashcards = bulkInsert(StudyFlashcards.CONTENT_URI, bundle.studyFlashcards.map { f ->
            ContentValues().apply {
                if (f.id > 0L) put(BaseColumns._ID, f.id)
                put(StudyFlashcards.COLUMN_COURSE_ID, f.courseId)
                f.materialId?.let { put(StudyFlashcards.COLUMN_MATERIAL_ID, it) }
                put(StudyFlashcards.COLUMN_FRONT, f.front)
                put(StudyFlashcards.COLUMN_BACK, f.back)
                put(StudyFlashcards.COLUMN_INTERVAL_DAYS, f.intervalDays)
                put(StudyFlashcards.COLUMN_EASE_FACTOR, f.easeFactor)
                put(StudyFlashcards.COLUMN_REPETITIONS, f.repetitions)
                put(StudyFlashcards.COLUMN_NEXT_REVIEW_AT, f.nextReviewAt)
                f.lastReviewedAt?.let { put(StudyFlashcards.COLUMN_LAST_REVIEWED_AT, it) }
                put(StudyFlashcards.COLUMN_CREATED_AT, f.createdAt.takeIf { it > 0L } ?: now)
            }
        })

        bundle.settings?.let(::restoreSettingsSnapshot)

        return BackupRecordCounts(
            courses = restoredCourses,
            tasks = restoredTasks,
            plans = restoredPlans,
            focusSessions = restoredFocus,
            studyRecords = restoredRecords,
            importLogs = restoredLogs,
            contacts = restoredContacts,
            taskAttachments = restoredAttachments,
            aiMemories = restoredMemories,
            courseMaterials = restoredMaterials,
            studyFlashcards = restoredFlashcards
        )
    }

    private fun bulkInsert(uri: android.net.Uri, values: List<ContentValues>): Int {
        if (values.isEmpty()) return 0
        return resolver.bulkInsert(uri, values.toTypedArray())
    }

    private fun captureSettingsSnapshot(): BackupSettingsSnapshot {
        val llmConfig = llmSettingsRepository.getConfig()
        return BackupSettingsSnapshot(
            dailyGoalMinutes = settingsRepository.getDailyGoalMinutes(),
            reminderEnabled = settingsRepository.isReminderEnabled(),
            immersiveModeEnabled = settingsRepository.isImmersiveModeEnabled(),
            weatherCity = settingsRepository.getWeatherCity(),
            focusDndEnabled = settingsRepository.isFocusDndEnabled(),
            notificationFilterEnabled = settingsRepository.isNotificationFilterEnabled(),
            planEarliestTime = settingsRepository.getPlanEarliestTime(),
            planLatestTime = settingsRepository.getPlanLatestTime(),
            semesterStartDate = settingsRepository.getSemesterStartDate(),
            sectionTimeSlots = settingsRepository.getSectionTimeSlots(),
            aiMemoryEnabled = settingsRepository.isAiMemoryEnabled(),
            llm = BackupLlmSettingsSnapshot(
                enabled = llmConfig.enabled,
                scheduleParseEnabled = llmConfig.scheduleParseEnabled,
                taskParseEnabled = llmConfig.taskParseEnabled,
                planGenerateEnabled = llmConfig.planGenerateEnabled,
                dashboardAdviceEnabled = llmConfig.dashboardAdviceEnabled,
                fileAnalysisEnabled = llmConfig.fileAnalysisEnabled,
                teacherLookupEnabled = llmConfig.teacherLookupEnabled,
                multimodalCapability = llmConfig.multimodalCapability.name,
                scheduleParseMode = llmConfig.scheduleParseMode.name,
                baseUrl = llmConfig.baseUrl,
                model = llmConfig.model,
                temperature = llmConfig.temperature,
                timeoutMillis = llmConfig.timeoutMillis,
                maxOutputTokens = llmConfig.maxOutputTokens
            )
        )
    }

    private fun restoreSettingsSnapshot(snapshot: BackupSettingsSnapshot) {
        settingsRepository.setDailyGoalMinutes(snapshot.dailyGoalMinutes)
        settingsRepository.setReminderEnabled(snapshot.reminderEnabled)
        settingsRepository.setImmersiveModeEnabled(snapshot.immersiveModeEnabled)
        if (snapshot.weatherCity.isNotBlank()) {
            settingsRepository.setWeatherCity(snapshot.weatherCity)
        }
        settingsRepository.setFocusDndEnabled(snapshot.focusDndEnabled)
        settingsRepository.setNotificationFilterEnabled(snapshot.notificationFilterEnabled)
        settingsRepository.setPlanEarliestTime(snapshot.planEarliestTime)
        settingsRepository.setPlanLatestTime(snapshot.planLatestTime)
        settingsRepository.setSemesterStartDate(snapshot.semesterStartDate)
        settingsRepository.setSectionTimeSlots(snapshot.sectionTimeSlots)
        settingsRepository.setAiMemoryEnabled(snapshot.aiMemoryEnabled)

        snapshot.llm?.let { llm ->
            val current = llmSettingsRepository.getConfig()
            val capability = enumValues<LlmMultimodalCapability>()
                .firstOrNull { it.name == llm.multimodalCapability }
                ?: current.multimodalCapability
            val parseMode = enumValues<LlmScheduleParseMode>()
                .firstOrNull { it.name == llm.scheduleParseMode }
                ?: current.scheduleParseMode
            llmSettingsRepository.saveConfig(
                LlmProviderConfig(
                    enabled = llm.enabled,
                    scheduleParseEnabled = llm.scheduleParseEnabled,
                    taskParseEnabled = llm.taskParseEnabled,
                    planGenerateEnabled = llm.planGenerateEnabled,
                    dashboardAdviceEnabled = llm.dashboardAdviceEnabled,
                    fileAnalysisEnabled = llm.fileAnalysisEnabled,
                    teacherLookupEnabled = llm.teacherLookupEnabled,
                    multimodalCapability = capability,
                    scheduleParseMode = parseMode,
                    baseUrl = llm.baseUrl.ifBlank { current.baseUrl },
                    model = llm.model.ifBlank { current.model },
                    temperature = llm.temperature.coerceIn(0f, 2f),
                    timeoutMillis = llm.timeoutMillis.coerceIn(5_000, 120_000),
                    maxOutputTokens = llm.maxOutputTokens.coerceIn(128, 8192)
                )
            )
        }
    }

    private fun queryAllFocusSessions(): List<FocusSession> {
        val list = mutableListOf<FocusSession>()
        resolver.query(FocusSessions.CONTENT_URI, null, null, null, "${BaseColumns._ID} ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    FocusSession(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        taskId = cursor.getNullableLong(FocusSessions.COLUMN_TASK_ID),
                        courseId = cursor.getNullableLong(FocusSessions.COLUMN_COURSE_ID),
                        plannedDurationSec = cursor.getRequiredInt(FocusSessions.COLUMN_PLANNED_DURATION_SEC),
                        actualDurationSec = cursor.getRequiredInt(FocusSessions.COLUMN_ACTUAL_DURATION_SEC),
                        startAt = cursor.getNullableLong(FocusSessions.COLUMN_START_AT),
                        endAt = cursor.getNullableLong(FocusSessions.COLUMN_END_AT),
                        status = cursor.getRequiredInt(FocusSessions.COLUMN_STATUS),
                        pauseCount = cursor.getRequiredInt(FocusSessions.COLUMN_PAUSE_COUNT),
                        interruptCount = cursor.getRequiredInt(FocusSessions.COLUMN_INTERRUPT_COUNT),
                        createdAt = cursor.getRequiredLong(FocusSessions.COLUMN_CREATED_AT)
                    )
                )
            }
        }
        return list
    }

    private fun queryAllTaskAttachments(): List<TaskAttachment> {
        val list = mutableListOf<TaskAttachment>()
        resolver.query(TaskAttachments.CONTENT_URI, null, null, null, "${BaseColumns._ID} ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    TaskAttachment(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        taskId = cursor.getRequiredLong(TaskAttachments.COLUMN_TASK_ID),
                        uri = cursor.getRequiredString(TaskAttachments.COLUMN_URI),
                        mimeType = cursor.getNullableString(TaskAttachments.COLUMN_MIME_TYPE),
                        title = cursor.getNullableString(TaskAttachments.COLUMN_TITLE),
                        createdAt = cursor.getRequiredLong(TaskAttachments.COLUMN_CREATED_AT)
                    )
                )
            }
        }
        return list
    }

    private fun queryAllStudyRecords(): List<StudyRecord> {
        val list = mutableListOf<StudyRecord>()
        resolver.query(StudyRecords.CONTENT_URI, null, null, null, "${BaseColumns._ID} ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    StudyRecord(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        taskId = cursor.getNullableLong(StudyRecords.COLUMN_TASK_ID),
                        courseId = cursor.getNullableLong(StudyRecords.COLUMN_COURSE_ID),
                        focusSessionId = cursor.getNullableLong(StudyRecords.COLUMN_FOCUS_SESSION_ID),
                        title = cursor.getNullableString(StudyRecords.COLUMN_TITLE),
                        durationSec = cursor.getRequiredInt(StudyRecords.COLUMN_DURATION_SEC),
                        recordDate = cursor.getRequiredString(StudyRecords.COLUMN_RECORD_DATE),
                        startAt = cursor.getNullableLong(StudyRecords.COLUMN_START_AT),
                        endAt = cursor.getNullableLong(StudyRecords.COLUMN_END_AT),
                        source = cursor.getRequiredInt(StudyRecords.COLUMN_SOURCE),
                        note = cursor.getNullableString(StudyRecords.COLUMN_NOTE),
                        createdAt = cursor.getRequiredLong(StudyRecords.COLUMN_CREATED_AT)
                    )
                )
            }
        }
        return list
    }

    private fun queryAllImportLogs(): List<ImportLog> {
        val list = mutableListOf<ImportLog>()
        resolver.query(ImportLogs.CONTENT_URI, null, null, null, "${BaseColumns._ID} ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    ImportLog(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        sourceType = cursor.getRequiredInt(ImportLogs.COLUMN_SOURCE_TYPE),
                        importedCount = cursor.getRequiredInt(ImportLogs.COLUMN_IMPORTED_COUNT),
                        skippedCount = cursor.getRequiredInt(ImportLogs.COLUMN_SKIPPED_COUNT),
                        conflictCount = cursor.getRequiredInt(ImportLogs.COLUMN_CONFLICT_COUNT),
                        createdAt = cursor.getRequiredLong(ImportLogs.COLUMN_CREATED_AT),
                        message = cursor.getNullableString(ImportLogs.COLUMN_MESSAGE)
                    )
                )
            }
        }
        return list
    }

    private fun queryAllAiMemories(): List<AiMemory> {
        val list = mutableListOf<AiMemory>()
        resolver.query(AiMemories.CONTENT_URI, null, null, null, "${BaseColumns._ID} ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    AiMemory(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        category = cursor.getRequiredInt(AiMemories.COLUMN_CATEGORY),
                        content = cursor.getRequiredString(AiMemories.COLUMN_CONTENT),
                        isEnabled = cursor.getRequiredInt(AiMemories.COLUMN_IS_ENABLED) != 0,
                        isPinned = cursor.getRequiredInt(AiMemories.COLUMN_IS_PINNED) != 0,
                        expiresAt = cursor.getNullableLong(AiMemories.COLUMN_EXPIRES_AT),
                        createdAt = cursor.getRequiredLong(AiMemories.COLUMN_CREATED_AT),
                        updatedAt = cursor.getRequiredLong(AiMemories.COLUMN_UPDATED_AT)
                    )
                )
            }
        }
        return list
    }

    private fun queryAllFlashcards(): List<StudyFlashcard> {
        val list = mutableListOf<StudyFlashcard>()
        resolver.query(StudyFlashcards.CONTENT_URI, null, null, null, "${BaseColumns._ID} ASC")?.use { cursor ->
            val easeIndex = cursor.getColumnIndexOrThrow(StudyFlashcards.COLUMN_EASE_FACTOR)
            while (cursor.moveToNext()) {
                list.add(
                    StudyFlashcard(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        courseId = cursor.getRequiredLong(StudyFlashcards.COLUMN_COURSE_ID),
                        materialId = cursor.getNullableLong(StudyFlashcards.COLUMN_MATERIAL_ID),
                        front = cursor.getRequiredString(StudyFlashcards.COLUMN_FRONT),
                        back = cursor.getRequiredString(StudyFlashcards.COLUMN_BACK),
                        intervalDays = cursor.getRequiredInt(StudyFlashcards.COLUMN_INTERVAL_DAYS),
                        easeFactor = cursor.getFloat(easeIndex),
                        repetitions = cursor.getRequiredInt(StudyFlashcards.COLUMN_REPETITIONS),
                        nextReviewAt = cursor.getRequiredLong(StudyFlashcards.COLUMN_NEXT_REVIEW_AT),
                        lastReviewedAt = cursor.getNullableLong(StudyFlashcards.COLUMN_LAST_REVIEWED_AT),
                        createdAt = cursor.getRequiredLong(StudyFlashcards.COLUMN_CREATED_AT)
                    )
                )
            }
        }
        return list
    }
}
