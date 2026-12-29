package com.example.campusmate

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
import com.example.campusmate.domain.backup.BackupArchiveError
import com.example.campusmate.domain.backup.BackupArchiveException
import com.example.campusmate.domain.backup.BackupBundle
import com.example.campusmate.domain.backup.BackupLlmSettingsSnapshot
import com.example.campusmate.domain.backup.BackupManifest
import com.example.campusmate.domain.backup.BackupRecordCounts
import com.example.campusmate.domain.backup.BackupSettingsSnapshot
import com.example.campusmate.domain.backup.BackupZipCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupZipCodecTest {

    @Test
    fun roundTripPreservesAllDomainModulesAndNeverWritesApiKey() {
        val original = BackupBundle(
            manifest = BackupManifest(
                exportedAt = 1_700_000_000_000L,
                appVersion = "1.0",
                counts = BackupRecordCounts()
            ),
            settings = BackupSettingsSnapshot(
                dailyGoalMinutes = 90,
                reminderEnabled = true,
                immersiveModeEnabled = false,
                weatherCity = "北京",
                focusDndEnabled = true,
                notificationFilterEnabled = false,
                planEarliestTime = "08:30",
                planLatestTime = "22:30",
                semesterStartDate = "2026-09-07",
                sectionTimeSlots = listOf(SettingsSectionTimeSlot(1, "08:00", "08:50")),
                aiMemoryEnabled = true,
                llm = BackupLlmSettingsSnapshot(
                    enabled = true,
                    scheduleParseEnabled = true,
                    taskParseEnabled = true,
                    planGenerateEnabled = true,
                    dashboardAdviceEnabled = true,
                    fileAnalysisEnabled = true,
                    teacherLookupEnabled = false,
                    multimodalCapability = "IMAGE_INPUT",
                    scheduleParseMode = "LLM_FIRST_FALLBACK_LOCAL",
                    baseUrl = "https://api.deepseek.com",
                    model = "deepseek-flash",
                    temperature = 0.3f,
                    timeoutMillis = 20000,
                    maxOutputTokens = 1200
                )
            ),
            courses = listOf(
                Course(id = 10L, name = "高等数学", teacher = "张教授", classroom = "思源楼 301", weekday = 1, startSection = 1, endSection = 2)
            ),
            tasks = listOf(
                StudyTask(id = 20L, courseId = 10L, title = "第四章习题", dueAt = 1_700_100_000_000L)
            ),
            plans = listOf(
                StudyPlan(id = 30L, title = "微积分复习", planDate = "2026-10-10", plannedMinutes = 45, startTime = "19:00", endTime = "19:45")
            ),
            focusSessions = listOf(
                FocusSession(id = 40L, taskId = 20L, courseId = 10L, plannedDurationSec = 1500, actualDurationSec = 1500, status = FocusSession.STATUS_FINISHED)
            ),
            studyRecords = listOf(
                StudyRecord(id = 50L, taskId = 20L, courseId = 10L, focusSessionId = 40L, title = "高等数学专注", durationSec = 1500, recordDate = "2026-10-10")
            ),
            importLogs = listOf(
                ImportLog(id = 60L, sourceType = ImportLog.SOURCE_WEBVIEW, importedCount = 8, skippedCount = 0, conflictCount = 1, message = "ok")
            ),
            contacts = listOf(
                StudyBuddy(id = 70L, nickname = "张教授", school = "BJTU", url = "https://faculty.example.edu/zhang", source = StudyBuddy.SOURCE_AI_TEACHER)
            ),
            taskAttachments = listOf(
                TaskAttachment(id = 80L, taskId = 20L, uri = "content://docs/1", mimeType = "image/png", title = "题目截图.png")
            ),
            aiMemories = listOf(
                AiMemory(id = 90L, category = AiMemory.CATEGORY_GOAL, content = "期中数学目标 90+", isPinned = true)
            ),
            courseMaterials = listOf(
                CourseMaterial(
                    id = 100L,
                    courseId = 10L,
                    title = "ch4.pdf",
                    mimeType = "application/pdf",
                    fileSizeBytes = 204800L,
                    deepSeekFileId = "file-api-abc123",
                    parsePurpose = "text_recognition",
                    summary = "第四章核心定理摘要"
                )
            ),
            studyFlashcards = listOf(
                StudyFlashcard(
                    id = 110L,
                    courseId = 10L,
                    materialId = 100L,
                    front = "拉格朗日中值定理条件？",
                    back = "闭区间连续，开区间可导",
                    intervalDays = 6,
                    easeFactor = 2.6f,
                    repetitions = 2,
                    nextReviewAt = 1_700_500_000_000L
                )
            )
        )

        val bytes = ByteArrayOutputStream().also { BackupZipCodec.write(original, it) }.toByteArray()

        // Verify ZIP contains modular entries and strictly no apiKey string
        val entryNames = mutableSetOf<String>()
        val allText = StringBuilder()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryNames += entry.name
                allText.append(zis.readBytes().toString(StandardCharsets.UTF_8))
                zis.closeEntry()
            }
        }
        assertTrue(BackupZipCodec.ENTRY_MANIFEST in entryNames)
        assertTrue(BackupZipCodec.ENTRY_COURSES in entryNames)
        assertTrue(BackupZipCodec.ENTRY_COURSE_MATERIALS in entryNames)
        assertTrue(BackupZipCodec.ENTRY_STUDY_FLASHCARDS in entryNames)
        assertFalse(allText.toString().contains("apiKey", ignoreCase = true))

        val decoded = BackupZipCodec.read(ByteArrayInputStream(bytes))
        assertEquals(1, decoded.manifest.backupVersion)
        assertEquals(11, decoded.actualCounts().totalRecords)
        assertEquals("高等数学", decoded.courses.single().name)
        assertEquals(10L, decoded.tasks.single().courseId)
        assertEquals("file-api-abc123", decoded.courseMaterials.single().deepSeekFileId)
        assertEquals("第四章核心定理摘要", decoded.courseMaterials.single().summary)
        assertEquals(100L, decoded.studyFlashcards.single().materialId)
        assertNotNull(decoded.settings)
        assertEquals("2026-09-07", decoded.settings?.semesterStartDate)
        assertEquals("deepseek-flash", decoded.settings?.llm?.model)
    }

    @Test
    fun rejectsZipSlipTraversalEntry() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("../evil.json"))
            zip.write("{}".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
        val error = runCatching { BackupZipCodec.read(ByteArrayInputStream(out.toByteArray())) }
            .exceptionOrNull() as? BackupArchiveException
        assertNotNull(error)
        assertEquals(BackupArchiveError.UNSAFE_ENTRY_PATH, error?.error)
    }

    @Test
    fun rejectsUnsupportedBackupVersion() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupZipCodec.ENTRY_MANIFEST))
            zip.write("""{"backupVersion":99,"schemaVersion":6,"exportedAt":1,"appVersion":"2.0"}""".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
        val error = runCatching { BackupZipCodec.read(ByteArrayInputStream(out.toByteArray())) }
            .exceptionOrNull() as? BackupArchiveException
        assertNotNull(error)
        assertEquals(BackupArchiveError.UNSUPPORTED_VERSION, error?.error)
    }

    @Test
    fun toleratesMissingOptionalDomainEntriesWithWarnings() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupZipCodec.ENTRY_MANIFEST))
            zip.write("""{"backupVersion":1,"schemaVersion":6,"exportedAt":1,"appVersion":"1.0"}""".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(BackupZipCodec.ENTRY_COURSES))
            zip.write("""[{"id":1,"name":"数据结构","weekday":2,"startSection":3,"endSection":4}]""".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
        val decoded = BackupZipCodec.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(1, decoded.courses.size)
        assertTrue(decoded.tasks.isEmpty())
        assertTrue(decoded.warnings.isNotEmpty())
    }
}
