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
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure modular ZIP codec for CampusMate local backups.
 * Splits every business table and non-sensitive settings into dedicated JSON entries,
 * enforces Zip Slip & decompression limits, and strictly never serializes API keys.
 */
object BackupZipCodec {
    const val ENTRY_MANIFEST = "manifest.json"
    const val ENTRY_SETTINGS = "settings.json"
    const val ENTRY_COURSES = "courses.json"
    const val ENTRY_TASKS = "tasks.json"
    const val ENTRY_PLANS = "plans.json"
    const val ENTRY_FOCUS_SESSIONS = "focus_sessions.json"
    const val ENTRY_STUDY_RECORDS = "study_records.json"
    const val ENTRY_IMPORT_LOGS = "import_logs.json"
    const val ENTRY_CONTACTS = "contacts.json"
    const val ENTRY_TASK_ATTACHMENTS = "task_attachments.json"
    const val ENTRY_AI_MEMORIES = "ai_memories.json"
    const val ENTRY_COURSE_MATERIALS = "course_materials.json"
    const val ENTRY_STUDY_FLASHCARDS = "study_flashcards.json"

    const val MAX_ENTRIES = 32
    const val MAX_UNCOMPRESSED_BYTES = 20L * 1024L * 1024L

    fun write(bundle: BackupBundle, outputStream: OutputStream) {
        val counts = bundle.actualCounts()
        val manifest = bundle.manifest.copy(counts = counts)
        ZipOutputStream(outputStream).use { zip ->
            writeJsonEntry(zip, ENTRY_MANIFEST, encodeManifest(manifest).toString(2))
            bundle.settings?.let {
                writeJsonEntry(zip, ENTRY_SETTINGS, encodeSettings(it).toString(2))
            }
            writeJsonEntry(zip, ENTRY_COURSES, encodeArray(bundle.courses, ::encodeCourse).toString(2))
            writeJsonEntry(zip, ENTRY_TASKS, encodeArray(bundle.tasks, ::encodeTask).toString(2))
            writeJsonEntry(zip, ENTRY_PLANS, encodeArray(bundle.plans, ::encodePlan).toString(2))
            writeJsonEntry(zip, ENTRY_FOCUS_SESSIONS, encodeArray(bundle.focusSessions, ::encodeFocusSession).toString(2))
            writeJsonEntry(zip, ENTRY_STUDY_RECORDS, encodeArray(bundle.studyRecords, ::encodeStudyRecord).toString(2))
            writeJsonEntry(zip, ENTRY_IMPORT_LOGS, encodeArray(bundle.importLogs, ::encodeImportLog).toString(2))
            writeJsonEntry(zip, ENTRY_CONTACTS, encodeArray(bundle.contacts, ::encodeContact).toString(2))
            writeJsonEntry(zip, ENTRY_TASK_ATTACHMENTS, encodeArray(bundle.taskAttachments, ::encodeAttachment).toString(2))
            writeJsonEntry(zip, ENTRY_AI_MEMORIES, encodeArray(bundle.aiMemories, ::encodeAiMemory).toString(2))
            writeJsonEntry(zip, ENTRY_COURSE_MATERIALS, encodeArray(bundle.courseMaterials, ::encodeMaterial).toString(2))
            writeJsonEntry(zip, ENTRY_STUDY_FLASHCARDS, encodeArray(bundle.studyFlashcards, ::encodeFlashcard).toString(2))
        }
    }

    fun read(inputStream: InputStream): BackupBundle {
        val entries = readSafeEntries(inputStream)
        val manifestRaw = entries[ENTRY_MANIFEST]
            ?: throw BackupArchiveException(BackupArchiveError.MISSING_MANIFEST, "备份包缺少 manifest.json")
        val manifest = runCatching { decodeManifest(JSONObject(manifestRaw)) }
            .getOrElse {
                if (it is BackupArchiveException) throw it
                throw BackupArchiveException(BackupArchiveError.CORRUPTED_JSON, "manifest.json 解析失败")
            }
        if (manifest.backupVersion != BackupManifest.CURRENT_BACKUP_VERSION) {
            throw BackupArchiveException(
                BackupArchiveError.UNSUPPORTED_VERSION,
                "不支持的备份版本：v${manifest.backupVersion}"
            )
        }

        val warnings = mutableListOf<String>()
        val settings = entries[ENTRY_SETTINGS]?.let { raw ->
            runCatching { decodeSettings(JSONObject(raw)) }
                .onFailure { warnings += "settings.json 解析异常，已跳过偏好恢复" }
                .getOrNull()
        }

        fun <T> readDomainList(entryName: String, decoder: (JSONObject) -> T?): List<T> {
            val raw = entries[entryName]
            if (raw == null) {
                warnings += "备份包中未包含 $entryName，按空列表处理"
                return emptyList()
            }
            return runCatching { decodeArray(JSONArray(raw), decoder) }
                .getOrElse {
                    throw BackupArchiveException(
                        BackupArchiveError.CORRUPTED_JSON,
                        "$entryName 格式损坏"
                    )
                }
        }

        return BackupBundle(
            manifest = manifest,
            settings = settings,
            courses = readDomainList(ENTRY_COURSES, ::decodeCourse),
            tasks = readDomainList(ENTRY_TASKS, ::decodeTask),
            plans = readDomainList(ENTRY_PLANS, ::decodePlan),
            focusSessions = readDomainList(ENTRY_FOCUS_SESSIONS, ::decodeFocusSession),
            studyRecords = readDomainList(ENTRY_STUDY_RECORDS, ::decodeStudyRecord),
            importLogs = readDomainList(ENTRY_IMPORT_LOGS, ::decodeImportLog),
            contacts = readDomainList(ENTRY_CONTACTS, ::decodeContact),
            taskAttachments = readDomainList(ENTRY_TASK_ATTACHMENTS, ::decodeAttachment),
            aiMemories = readDomainList(ENTRY_AI_MEMORIES, ::decodeAiMemory),
            courseMaterials = readDomainList(ENTRY_COURSE_MATERIALS, ::decodeMaterial),
            studyFlashcards = readDomainList(ENTRY_STUDY_FLASHCARDS, ::decodeFlashcard),
            warnings = warnings
        )
    }

    private fun readSafeEntries(inputStream: InputStream): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var entryCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(8192)
        try {
            ZipInputStream(inputStream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount += 1
                    if (entryCount > MAX_ENTRIES) {
                        throw BackupArchiveException(
                            BackupArchiveError.TOO_MANY_ENTRIES,
                            "备份包条目数超过安全上限 ($MAX_ENTRIES)"
                        )
                    }
                    val name = entry.name
                    validateEntryName(name)
                    if (!entry.isDirectory) {
                        val out = ByteArrayOutputStream()
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            totalBytes += read
                            if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                                throw BackupArchiveException(
                                    BackupArchiveError.ARCHIVE_TOO_LARGE,
                                    "备份包解压后体积超过安全上限 (20 MiB)"
                                )
                            }
                            out.write(buffer, 0, read)
                        }
                        result[name] = out.toString(StandardCharsets.UTF_8.name())
                    }
                    zip.closeEntry()
                }
            }
        } catch (e: BackupArchiveException) {
            throw e
        } catch (e: Exception) {
            throw BackupArchiveException(BackupArchiveError.INVALID_ARCHIVE, "无法读取 ZIP 备份文件")
        }
        if (result.isEmpty()) {
            throw BackupArchiveException(BackupArchiveError.INVALID_ARCHIVE, "ZIP 备份包为空或格式无效")
        }
        return result
    }

    private fun validateEntryName(name: String) {
        if (name.isBlank() ||
            name.startsWith("/") ||
            name.startsWith("\\") ||
            name.contains("..") ||
            name.contains("\\") ||
            name.any { it.code < 32 }
        ) {
            throw BackupArchiveException(
                BackupArchiveError.UNSAFE_ENTRY_PATH,
                "检测到非法备份文件路径：$name"
            )
        }
    }

    private fun writeJsonEntry(zip: ZipOutputStream, entryName: String, content: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun <T> encodeArray(items: List<T>, encoder: (T) -> JSONObject): JSONArray {
        return JSONArray().apply { items.forEach { put(encoder(it)) } }
    }

    private fun <T> decodeArray(array: JSONArray, decoder: (JSONObject) -> T?): List<T> {
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                decoder(obj)?.let(::add)
            }
        }
    }

    private fun encodeManifest(manifest: BackupManifest): JSONObject = JSONObject().apply {
        put("backupVersion", manifest.backupVersion)
        put("schemaVersion", manifest.schemaVersion)
        put("exportedAt", manifest.exportedAt)
        put("appVersion", manifest.appVersion)
        put("counts", JSONObject().apply {
            put("courses", manifest.counts.courses)
            put("tasks", manifest.counts.tasks)
            put("plans", manifest.counts.plans)
            put("focusSessions", manifest.counts.focusSessions)
            put("studyRecords", manifest.counts.studyRecords)
            put("importLogs", manifest.counts.importLogs)
            put("contacts", manifest.counts.contacts)
            put("taskAttachments", manifest.counts.taskAttachments)
            put("aiMemories", manifest.counts.aiMemories)
            put("courseMaterials", manifest.counts.courseMaterials)
            put("studyFlashcards", manifest.counts.studyFlashcards)
        })
    }

    private fun decodeManifest(obj: JSONObject): BackupManifest {
        val countsObj = obj.optJSONObject("counts") ?: JSONObject()
        return BackupManifest(
            backupVersion = obj.optInt("backupVersion", -1),
            schemaVersion = obj.optInt("schemaVersion", 0),
            exportedAt = obj.optLong("exportedAt", 0L),
            appVersion = obj.optString("appVersion", ""),
            counts = BackupRecordCounts(
                courses = countsObj.optInt("courses", 0),
                tasks = countsObj.optInt("tasks", 0),
                plans = countsObj.optInt("plans", 0),
                focusSessions = countsObj.optInt("focusSessions", 0),
                studyRecords = countsObj.optInt("studyRecords", 0),
                importLogs = countsObj.optInt("importLogs", 0),
                contacts = countsObj.optInt("contacts", 0),
                taskAttachments = countsObj.optInt("taskAttachments", 0),
                aiMemories = countsObj.optInt("aiMemories", 0),
                courseMaterials = countsObj.optInt("courseMaterials", 0),
                studyFlashcards = countsObj.optInt("studyFlashcards", 0)
            )
        )
    }

    private fun encodeSettings(settings: BackupSettingsSnapshot): JSONObject = JSONObject().apply {
        put("dailyGoalMinutes", settings.dailyGoalMinutes)
        put("reminderEnabled", settings.reminderEnabled)
        put("immersiveModeEnabled", settings.immersiveModeEnabled)
        put("weatherCity", settings.weatherCity)
        put("focusDndEnabled", settings.focusDndEnabled)
        put("notificationFilterEnabled", settings.notificationFilterEnabled)
        put("planEarliestTime", settings.planEarliestTime)
        put("planLatestTime", settings.planLatestTime)
        putOpt("semesterStartDate", settings.semesterStartDate)
        put("aiMemoryEnabled", settings.aiMemoryEnabled)
        put("sectionTimeSlots", JSONArray().apply {
            settings.sectionTimeSlots.forEach { slot ->
                put(JSONObject().apply {
                    put("section", slot.section)
                    put("startTime", slot.startTime)
                    put("endTime", slot.endTime)
                })
            }
        })
        settings.llm?.let { llm ->
            put("llm", JSONObject().apply {
                put("enabled", llm.enabled)
                put("scheduleParseEnabled", llm.scheduleParseEnabled)
                put("taskParseEnabled", llm.taskParseEnabled)
                put("planGenerateEnabled", llm.planGenerateEnabled)
                put("dashboardAdviceEnabled", llm.dashboardAdviceEnabled)
                put("fileAnalysisEnabled", llm.fileAnalysisEnabled)
                put("teacherLookupEnabled", llm.teacherLookupEnabled)
                put("multimodalCapability", llm.multimodalCapability)
                put("scheduleParseMode", llm.scheduleParseMode)
                put("baseUrl", llm.baseUrl)
                put("model", llm.model)
                put("temperature", llm.temperature.toDouble())
                put("timeoutMillis", llm.timeoutMillis)
                put("maxOutputTokens", llm.maxOutputTokens)
            })
        }
    }

    private fun decodeSettings(obj: JSONObject): BackupSettingsSnapshot {
        val slots = buildList {
            val arr = obj.optJSONArray("sectionTimeSlots") ?: return@buildList
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val section = item.optInt("section", -1)
                val start = item.optString("startTime", "").trim()
                val end = item.optString("endTime", "").trim()
                if (section > 0 && start.isNotEmpty() && end.isNotEmpty()) {
                    add(SettingsSectionTimeSlot(section, start, end))
                }
            }
        }
        val llmObj = obj.optJSONObject("llm")
        val llm = llmObj?.let {
            BackupLlmSettingsSnapshot(
                enabled = it.optBoolean("enabled", false),
                scheduleParseEnabled = it.optBoolean("scheduleParseEnabled", false),
                taskParseEnabled = it.optBoolean("taskParseEnabled", false),
                planGenerateEnabled = it.optBoolean("planGenerateEnabled", false),
                dashboardAdviceEnabled = it.optBoolean("dashboardAdviceEnabled", false),
                fileAnalysisEnabled = it.optBoolean("fileAnalysisEnabled", false),
                teacherLookupEnabled = it.optBoolean("teacherLookupEnabled", false),
                multimodalCapability = it.optString("multimodalCapability", ""),
                scheduleParseMode = it.optString("scheduleParseMode", ""),
                baseUrl = it.optString("baseUrl", ""),
                model = it.optString("model", ""),
                temperature = it.optDouble("temperature", 0.3).toFloat(),
                timeoutMillis = it.optInt("timeoutMillis", 20000),
                maxOutputTokens = it.optInt("maxOutputTokens", 1200)
            )
        }
        return BackupSettingsSnapshot(
            dailyGoalMinutes = obj.optInt("dailyGoalMinutes", 60).coerceIn(1, 1440),
            reminderEnabled = obj.optBoolean("reminderEnabled", true),
            immersiveModeEnabled = obj.optBoolean("immersiveModeEnabled", false),
            weatherCity = obj.optString("weatherCity", ""),
            focusDndEnabled = obj.optBoolean("focusDndEnabled", false),
            notificationFilterEnabled = obj.optBoolean("notificationFilterEnabled", false),
            planEarliestTime = obj.optString("planEarliestTime", "08:00"),
            planLatestTime = obj.optString("planLatestTime", "22:00"),
            semesterStartDate = obj.optNullableString("semesterStartDate"),
            sectionTimeSlots = slots,
            aiMemoryEnabled = obj.optBoolean("aiMemoryEnabled", false),
            llm = llm
        )
    }

    private fun encodeCourse(c: Course): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("name", c.name)
        putOpt("teacher", c.teacher)
        putOpt("classroom", c.classroom)
        put("weekday", c.weekday)
        put("startSection", c.startSection)
        put("endSection", c.endSection)
        put("startWeek", c.startWeek)
        put("endWeek", c.endWeek)
        put("weekType", c.weekType)
        putOpt("color", c.color)
        putOpt("note", c.note)
        put("createdAt", c.createdAt)
        put("updatedAt", c.updatedAt)
        put("isDeleted", c.isDeleted)
    }

    private fun decodeCourse(o: JSONObject): Course? {
        val name = o.optString("name", "").trim()
        if (name.isBlank()) return null
        return Course(
            id = o.optLong("id", 0L),
            name = name,
            teacher = o.optNullableString("teacher"),
            classroom = o.optNullableString("classroom"),
            weekday = o.optInt("weekday", 1).coerceIn(1, 7),
            startSection = o.optInt("startSection", 1).coerceIn(1, 20),
            endSection = o.optInt("endSection", 2).coerceIn(1, 20),
            startWeek = o.optInt("startWeek", 1).coerceIn(1, 60),
            endWeek = o.optInt("endWeek", 18).coerceIn(1, 60),
            weekType = o.optInt("weekType", Course.WEEK_TYPE_EVERY).coerceIn(0, 2),
            color = o.optNullableString("color"),
            note = o.optNullableString("note"),
            createdAt = o.optLong("createdAt", 0L),
            updatedAt = o.optLong("updatedAt", 0L),
            isDeleted = o.optBoolean("isDeleted", false)
        )
    }

    private fun encodeTask(t: StudyTask): JSONObject = JSONObject().apply {
        put("id", t.id)
        putOpt("courseId", t.courseId)
        put("title", t.title)
        putOpt("description", t.description)
        put("type", t.type)
        put("priority", t.priority)
        putOpt("dueAt", t.dueAt)
        putOpt("remindAt", t.remindAt)
        put("status", t.status)
        put("createdAt", t.createdAt)
        put("updatedAt", t.updatedAt)
        put("isDeleted", t.isDeleted)
    }

    private fun decodeTask(o: JSONObject): StudyTask? {
        val title = o.optString("title", "").trim()
        if (title.isBlank()) return null
        return StudyTask(
            id = o.optLong("id", 0L),
            courseId = o.optNullableLong("courseId"),
            title = title,
            description = o.optNullableString("description"),
            type = o.optInt("type", StudyTask.TYPE_HOMEWORK).coerceIn(0, 5),
            priority = o.optInt("priority", StudyTask.PRIORITY_NORMAL).coerceIn(0, 2),
            dueAt = o.optNullableLong("dueAt"),
            remindAt = o.optNullableLong("remindAt"),
            status = o.optInt("status", StudyTask.STATUS_TODO).coerceIn(0, 2),
            createdAt = o.optLong("createdAt", 0L),
            updatedAt = o.optLong("updatedAt", 0L),
            isDeleted = o.optBoolean("isDeleted", false)
        )
    }

    private fun encodePlan(p: StudyPlan): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("title", p.title)
        put("planDate", p.planDate)
        put("plannedMinutes", p.plannedMinutes)
        put("actualMinutes", p.actualMinutes)
        putOpt("startTime", p.startTime)
        putOpt("endTime", p.endTime)
        put("type", p.type)
        put("status", p.status)
        put("sourceType", p.sourceType)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
    }

    private fun decodePlan(o: JSONObject): StudyPlan? {
        val title = o.optString("title", "").trim()
        val planDate = o.optString("planDate", "").trim()
        if (title.isBlank() || planDate.isBlank()) return null
        return StudyPlan(
            id = o.optLong("id", 0L),
            title = title,
            planDate = planDate,
            plannedMinutes = o.optInt("plannedMinutes", 30).coerceAtLeast(0),
            actualMinutes = o.optInt("actualMinutes", 0).coerceAtLeast(0),
            startTime = o.optNullableString("startTime"),
            endTime = o.optNullableString("endTime"),
            type = o.optInt("type", StudyPlan.TYPE_DAILY).coerceIn(0, 1),
            status = o.optInt("status", StudyPlan.STATUS_PENDING).coerceIn(0, 2),
            sourceType = o.optInt("sourceType", StudyPlan.SOURCE_MANUAL).coerceIn(0, 2),
            createdAt = o.optLong("createdAt", 0L),
            updatedAt = o.optLong("updatedAt", 0L)
        )
    }

    private fun encodeFocusSession(f: FocusSession): JSONObject = JSONObject().apply {
        put("id", f.id)
        putOpt("taskId", f.taskId)
        putOpt("courseId", f.courseId)
        put("plannedDurationSec", f.plannedDurationSec)
        put("actualDurationSec", f.actualDurationSec)
        putOpt("startAt", f.startAt)
        putOpt("endAt", f.endAt)
        put("status", f.status)
        put("pauseCount", f.pauseCount)
        put("interruptCount", f.interruptCount)
        put("createdAt", f.createdAt)
    }

    private fun decodeFocusSession(o: JSONObject): FocusSession = FocusSession(
        id = o.optLong("id", 0L),
        taskId = o.optNullableLong("taskId"),
        courseId = o.optNullableLong("courseId"),
        plannedDurationSec = o.optInt("plannedDurationSec", 0).coerceAtLeast(0),
        actualDurationSec = o.optInt("actualDurationSec", 0).coerceAtLeast(0),
        startAt = o.optNullableLong("startAt"),
        endAt = o.optNullableLong("endAt"),
        status = o.optInt("status", FocusSession.STATUS_FINISHED).coerceIn(0, 4),
        pauseCount = o.optInt("pauseCount", 0).coerceAtLeast(0),
        interruptCount = o.optInt("interruptCount", 0).coerceAtLeast(0),
        createdAt = o.optLong("createdAt", 0L)
    )

    private fun encodeStudyRecord(r: StudyRecord): JSONObject = JSONObject().apply {
        put("id", r.id)
        putOpt("taskId", r.taskId)
        putOpt("courseId", r.courseId)
        putOpt("focusSessionId", r.focusSessionId)
        putOpt("title", r.title)
        put("durationSec", r.durationSec)
        put("recordDate", r.recordDate)
        putOpt("startAt", r.startAt)
        putOpt("endAt", r.endAt)
        put("source", r.source)
        putOpt("note", r.note)
        put("createdAt", r.createdAt)
    }

    private fun decodeStudyRecord(o: JSONObject): StudyRecord? {
        val date = o.optString("recordDate", "").trim()
        if (date.isBlank()) return null
        return StudyRecord(
            id = o.optLong("id", 0L),
            taskId = o.optNullableLong("taskId"),
            courseId = o.optNullableLong("courseId"),
            focusSessionId = o.optNullableLong("focusSessionId"),
            title = o.optNullableString("title"),
            durationSec = o.optInt("durationSec", 0).coerceAtLeast(0),
            recordDate = date,
            startAt = o.optNullableLong("startAt"),
            endAt = o.optNullableLong("endAt"),
            source = o.optInt("source", StudyRecord.SOURCE_FOCUS_AUTO).coerceIn(0, 1),
            note = o.optNullableString("note"),
            createdAt = o.optLong("createdAt", 0L)
        )
    }

    private fun encodeImportLog(l: ImportLog): JSONObject = JSONObject().apply {
        put("id", l.id)
        put("sourceType", l.sourceType)
        put("importedCount", l.importedCount)
        put("skippedCount", l.skippedCount)
        put("conflictCount", l.conflictCount)
        put("createdAt", l.createdAt)
        putOpt("message", l.message)
    }

    private fun decodeImportLog(o: JSONObject): ImportLog = ImportLog(
        id = o.optLong("id", 0L),
        sourceType = o.optInt("sourceType", ImportLog.SOURCE_PASTED_HTML),
        importedCount = o.optInt("importedCount", 0).coerceAtLeast(0),
        skippedCount = o.optInt("skippedCount", 0).coerceAtLeast(0),
        conflictCount = o.optInt("conflictCount", 0).coerceAtLeast(0),
        createdAt = o.optLong("createdAt", 0L),
        message = o.optNullableString("message")
    )

    private fun encodeContact(b: StudyBuddy): JSONObject = JSONObject().apply {
        put("id", b.id)
        put("nickname", b.nickname)
        putOpt("school", b.school)
        putOpt("major", b.major)
        putOpt("grade", b.grade)
        putOpt("bio", b.bio)
        putOpt("url", b.url)
        putOpt("email", b.email)
        putOpt("phone", b.phone)
        put("source", b.source)
        put("addedAt", b.addedAt)
        putOpt("note", b.note)
    }

    private fun decodeContact(o: JSONObject): StudyBuddy? {
        val nickname = o.optString("nickname", "").trim()
        if (nickname.isBlank()) return null
        return StudyBuddy(
            id = o.optLong("id", 0L),
            nickname = nickname,
            school = o.optNullableString("school"),
            major = o.optNullableString("major"),
            grade = o.optNullableString("grade"),
            bio = o.optNullableString("bio"),
            url = o.optNullableString("url"),
            email = o.optNullableString("email"),
            phone = o.optNullableString("phone"),
            source = o.optInt("source", StudyBuddy.SOURCE_MANUAL),
            addedAt = o.optLong("addedAt", 0L),
            note = o.optNullableString("note")
        )
    }

    private fun encodeAttachment(a: TaskAttachment): JSONObject = JSONObject().apply {
        put("id", a.id)
        put("taskId", a.taskId)
        put("uri", a.uri)
        putOpt("mimeType", a.mimeType)
        putOpt("title", a.title)
        put("createdAt", a.createdAt)
    }

    private fun decodeAttachment(o: JSONObject): TaskAttachment? {
        val taskId = o.optLong("taskId", 0L)
        val uri = o.optString("uri", "").trim()
        if (taskId <= 0L || uri.isBlank()) return null
        return TaskAttachment(
            id = o.optLong("id", 0L),
            taskId = taskId,
            uri = uri,
            mimeType = o.optNullableString("mimeType"),
            title = o.optNullableString("title"),
            createdAt = o.optLong("createdAt", 0L)
        )
    }

    private fun encodeAiMemory(m: AiMemory): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("category", m.category)
        put("content", m.content)
        put("isEnabled", m.isEnabled)
        put("isPinned", m.isPinned)
        putOpt("expiresAt", m.expiresAt)
        put("createdAt", m.createdAt)
        put("updatedAt", m.updatedAt)
    }

    private fun decodeAiMemory(o: JSONObject): AiMemory? {
        val content = o.optString("content", "").trim().take(AiMemory.MAX_CONTENT_LENGTH)
        if (content.isBlank()) return null
        val category = o.optInt("category", AiMemory.CATEGORY_OTHER)
            .takeIf { it in AiMemory.validCategories } ?: AiMemory.CATEGORY_OTHER
        return AiMemory(
            id = o.optLong("id", 0L),
            category = category,
            content = content,
            isEnabled = o.optBoolean("isEnabled", true),
            isPinned = o.optBoolean("isPinned", false),
            expiresAt = o.optNullableLong("expiresAt"),
            createdAt = o.optLong("createdAt", 0L),
            updatedAt = o.optLong("updatedAt", 0L)
        )
    }

    private fun encodeMaterial(m: CourseMaterial): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("courseId", m.courseId)
        put("title", m.title)
        put("mimeType", m.mimeType)
        put("fileSizeBytes", m.fileSizeBytes)
        put("deepSeekFileId", m.deepSeekFileId)
        put("parsePurpose", m.parsePurpose)
        putOpt("summary", m.summary)
        put("createdAt", m.createdAt)
    }

    private fun decodeMaterial(o: JSONObject): CourseMaterial? {
        val courseId = o.optLong("courseId", 0L)
        val title = o.optString("title", "").trim()
        val fileId = o.optString("deepSeekFileId", "").trim()
        if (courseId <= 0L || title.isBlank() || fileId.isBlank()) return null
        return CourseMaterial(
            id = o.optLong("id", 0L),
            courseId = courseId,
            title = title,
            mimeType = o.optString("mimeType", "application/octet-stream").trim(),
            fileSizeBytes = o.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
            deepSeekFileId = fileId,
            parsePurpose = o.optString("parsePurpose", "user_data").trim(),
            summary = o.optNullableString("summary"),
            createdAt = o.optLong("createdAt", 0L)
        )
    }

    private fun encodeFlashcard(f: StudyFlashcard): JSONObject = JSONObject().apply {
        put("id", f.id)
        put("courseId", f.courseId)
        putOpt("materialId", f.materialId)
        put("front", f.front)
        put("back", f.back)
        put("intervalDays", f.intervalDays)
        put("easeFactor", f.easeFactor.toDouble())
        put("repetitions", f.repetitions)
        put("nextReviewAt", f.nextReviewAt)
        putOpt("lastReviewedAt", f.lastReviewedAt)
        put("createdAt", f.createdAt)
    }

    private fun decodeFlashcard(o: JSONObject): StudyFlashcard? {
        val courseId = o.optLong("courseId", 0L)
        val front = o.optString("front", "").trim()
        val back = o.optString("back", "").trim()
        if (courseId <= 0L || front.isBlank() || back.isBlank()) return null
        return StudyFlashcard(
            id = o.optLong("id", 0L),
            courseId = courseId,
            materialId = o.optNullableLong("materialId"),
            front = front,
            back = back,
            intervalDays = o.optInt("intervalDays", 0).coerceAtLeast(0),
            easeFactor = o.optDouble("easeFactor", 2.5).toFloat().coerceAtLeast(1.3f),
            repetitions = o.optInt("repetitions", 0).coerceAtLeast(0),
            nextReviewAt = o.optLong("nextReviewAt", 0L),
            lastReviewedAt = o.optNullableLong("lastReviewedAt"),
            createdAt = o.optLong("createdAt", 0L)
        )
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").trim().takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return runCatching { getLong(key) }.getOrNull()
    }
}
