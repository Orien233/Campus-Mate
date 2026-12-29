package com.example.campusmate.domain.ai.proactive

import com.example.campusmate.data.model.Course
import com.example.campusmate.data.model.CourseMaterial
import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.data.model.StudyPlan
import com.example.campusmate.data.model.StudyTask
import com.example.campusmate.data.repository.SettingsSectionTimeSlot
import com.example.campusmate.domain.schedule.CourseTimeResolver
import com.example.campusmate.domain.schedule.SemesterWeekCalculator
import java.util.Locale

enum class ProactiveGuidanceKind {
    DDL_URGENT,
    FLASHCARDS_DUE,
    COURSE_MATERIAL_WARMUP,
    FREE_SLOT_FOCUS,
    AI_STUDY_NUDGE
}

enum class ProactiveGuidanceAction {
    OPEN_FLASHCARDS,
    OPEN_COURSE_QUIZ,
    OPEN_COURSE_TUTOR,
    START_FOCUS,
    OPEN_PLAN_TAB,
    OPEN_TASKS_TAB
}

data class ProactiveGuidanceItem(
    val id: String,
    val kind: ProactiveGuidanceKind,
    val badge: String,
    val title: String,
    val body: String,
    val actionLabel: String,
    val action: ProactiveGuidanceAction,
    val targetCourseId: Long? = null,
    val priorityScore: Int
)

data class ProactiveGuidanceInput(
    val nowMillis: Long,
    val todayDate: String,
    val currentMinutesOfDay: Int,
    val semesterStartDate: String?,
    val earliestPlanTime: String,
    val latestPlanTime: String,
    val dailyGoalMinutes: Int,
    val todayStudyMinutes: Int,
    val courses: List<Course>,
    val tasks: List<StudyTask>,
    val todayPlans: List<StudyPlan>,
    val materials: List<CourseMaterial>,
    val dueFlashcards: List<StudyFlashcard>,
    val sectionTimeSlots: List<SettingsSectionTimeSlot> = emptyList()
)

/**
 * Pure local, zero-cost proactive guidance engine.
 * Surfaces timely reminders and 1-tap actions on Dashboard without background LLM billing.
 */
object ProactiveGuidanceEngine {
    private const val HOUR_MILLIS = 60L * 60L * 1000L
    private const val URGENT_WINDOW_MILLIS = 48L * HOUR_MILLIS
    private const val MIN_FREE_SLOT_MINUTES = 45
    private const val MAX_ITEMS = 4
    const val COURSE_ID_ALL_FLASHCARDS = -1L
    private val TIME_PATTERN = Regex("""^(\d{1,2}):(\d{2})$""")

    fun evaluate(input: ProactiveGuidanceInput): List<ProactiveGuidanceItem> {
        val activeCourses = input.courses.filterNot { it.isDeleted }
        val courseById = activeCourses.associateBy(Course::id)
        val (todayCourses, currentWeek) = SemesterWeekCalculator.filterActiveCoursesForDate(
            courses = activeCourses,
            targetDate = input.todayDate,
            semesterStartDate = input.semesterStartDate
        )
        val materialsByCourse = input.materials.groupBy(CourseMaterial::courseId)
        val todoTasks = input.tasks.filter { !it.isDeleted && it.status == StudyTask.STATUS_TODO }
        val items = mutableListOf<ProactiveGuidanceItem>()

        // 1. Urgent / overdue DDL reminder
        val urgentTask = todoTasks
            .filter { task ->
                val due = task.dueAt ?: return@filter false
                due <= input.nowMillis + URGENT_WINDOW_MILLIS &&
                    (due < input.nowMillis || task.priority == StudyTask.PRIORITY_HIGH || task.type == StudyTask.TYPE_EXAM)
            }
            .minByOrNull { it.dueAt ?: Long.MAX_VALUE }
        if (urgentTask != null) {
            val dueAt = urgentTask.dueAt!!
            val overdue = dueAt < input.nowMillis
            val hoursLeft = ((dueAt - input.nowMillis) / HOUR_MILLIS).coerceAtLeast(1L)
            val courseId = urgentTask.courseId?.takeIf { materialsByCourse[it]?.isNotEmpty() == true }
            items += ProactiveGuidanceItem(
                id = "ddl:${urgentTask.id}",
                kind = ProactiveGuidanceKind.DDL_URGENT,
                badge = if (overdue) "已逾期提醒" else "DDL 冲刺",
                title = if (overdue) {
                    "待处理：${urgentTask.title} 已逾期"
                } else {
                    "距截止约 ${hoursLeft} 小时：${urgentTask.title}"
                },
                body = if (courseId != null) {
                    "该任务关联课程已上传课件，可直接进入 AI 伴学突击或马上专注推进。"
                } else {
                    "建议优先安排今日学习计划或开启 25 分钟专注集中攻克。"
                },
                actionLabel = if (courseId != null) "去课件伴学" else "去安排计划",
                action = if (courseId != null) ProactiveGuidanceAction.OPEN_COURSE_QUIZ else ProactiveGuidanceAction.OPEN_PLAN_TAB,
                targetCourseId = courseId,
                priorityScore = if (overdue) 100 else 92
            )
        }

        // 2. Due SM-2 flashcards reminder (cross-course hub when 2+ courses have due cards)
        val dueGroups = input.dueFlashcards.groupBy(StudyFlashcard::courseId)
        if (dueGroups.isNotEmpty()) {
            val totalDue = input.dueFlashcards.size
            val singleCourseEntry = dueGroups.entries.singleOrNull()
            if (singleCourseEntry != null) {
                val courseName = courseById[singleCourseEntry.key]?.name ?: "课程"
                items += ProactiveGuidanceItem(
                    id = "flashcards:${singleCourseEntry.key}",
                    kind = ProactiveGuidanceKind.FLASHCARDS_DUE,
                    badge = "记忆曲线复习",
                    title = "《$courseName》有 $totalDue 张闪卡到期",
                    body = "现在复习最符合间隔重复窗口，完成会自动记录学习时长并点亮热力图。",
                    actionLabel = "开始复习",
                    action = ProactiveGuidanceAction.OPEN_FLASHCARDS,
                    targetCourseId = singleCourseEntry.key,
                    priorityScore = 85
                )
            } else {
                items += ProactiveGuidanceItem(
                    id = "flashcards:all:$totalDue",
                    kind = ProactiveGuidanceKind.FLASHCARDS_DUE,
                    badge = "跨课程复习",
                    title = "共 $totalDue 张闪卡到期（覆盖 ${dueGroups.size} 门课）",
                    body = "一键开启跨课程间隔重复连刷，按遗忘曲线高效巩固各科高频考点。",
                    actionLabel = "全部连刷",
                    action = ProactiveGuidanceAction.OPEN_FLASHCARDS,
                    targetCourseId = COURSE_ID_ALL_FLASHCARDS,
                    priorityScore = 86
                )
            }
        }

        // 3. Today's course + uploaded DeepSeek material warmup
        val warmupCourse = todayCourses.firstOrNull { materialsByCourse[it.id]?.isNotEmpty() == true }
            ?: activeCourses.firstOrNull { course ->
                materialsByCourse[course.id]?.isNotEmpty() == true &&
                    todoTasks.any { it.courseId == course.id }
            }
        if (warmupCourse != null) {
            val matCount = materialsByCourse[warmupCourse.id]?.size ?: 0
            val weekPrefix = currentWeek?.let { "第 $it 周 · " }.orEmpty()
            items += ProactiveGuidanceItem(
                id = "warmup:${warmupCourse.id}",
                kind = ProactiveGuidanceKind.COURSE_MATERIAL_WARMUP,
                badge = "${weekPrefix}课件热身",
                title = "《${warmupCourse.name}》可做 4 题互动热身",
                body = "已关联 $matCount 份 DeepSeek 课件，用随堂测验提前排查理解盲点。",
                actionLabel = "开始快测",
                action = ProactiveGuidanceAction.OPEN_COURSE_QUIZ,
                targetCourseId = warmupCourse.id,
                priorityScore = 76
            )
        }

        // 4. Free slot recommendation today
        val freeSlot = findNextFreeSlot(
            currentMinutes = input.currentMinutesOfDay,
            earliestPlanTime = input.earliestPlanTime,
            latestPlanTime = input.latestPlanTime,
            todayCourses = todayCourses,
            todayPlans = input.todayPlans,
            timeResolver = CourseTimeResolver(input.sectionTimeSlots)
        )
        val topTask = todoTasks
            .sortedWith(compareByDescending<StudyTask> { it.priority }.thenBy { it.dueAt ?: Long.MAX_VALUE })
            .firstOrNull()
        if (freeSlot != null && topTask != null) {
            val durationMin = freeSlot.second - freeSlot.first
            items += ProactiveGuidanceItem(
                id = "slot:${freeSlot.first}:${topTask.id}",
                kind = ProactiveGuidanceKind.FREE_SLOT_FOCUS,
                badge = "空档推荐",
                title = "${formatMinutes(freeSlot.first)}-${formatMinutes(freeSlot.second)} 有 $durationMin 分钟空闲",
                body = "避开了今日课表与已有计划，建议专注推进《${topTask.title}》。",
                actionLabel = "开启专注",
                action = ProactiveGuidanceAction.START_FOCUS,
                priorityScore = 68
            )
        }

        // 5. Fallback gentle study nudge when daily goal not yet reached
        if (items.isEmpty() && input.todayStudyMinutes < input.dailyGoalMinutes) {
            val remain = (input.dailyGoalMinutes - input.todayStudyMinutes).coerceAtLeast(1)
            val fallbackCourse = activeCourses.firstOrNull()
            items += ProactiveGuidanceItem(
                id = "nudge:${input.todayDate}",
                kind = ProactiveGuidanceKind.AI_STUDY_NUDGE,
                badge = "今日进度",
                title = "距离今日学习目标还差 $remain 分钟",
                body = if (fallbackCourse != null) {
                    "可以开启一段番茄专注，或打开《${fallbackCourse.name}》上传课件与 DeepSeek 互动学习。"
                } else {
                    "可以开启一段 25 分钟番茄专注，或前往课程页添加课程并上传学习资料。"
                },
                actionLabel = if (fallbackCourse != null) "去课程伴学" else "开始专注",
                action = if (fallbackCourse != null) ProactiveGuidanceAction.OPEN_COURSE_TUTOR else ProactiveGuidanceAction.START_FOCUS,
                targetCourseId = fallbackCourse?.id,
                priorityScore = 40
            )
        }

        return items.sortedByDescending { it.priorityScore }.take(MAX_ITEMS)
    }

    internal fun findNextFreeSlot(
        currentMinutes: Int,
        earliestPlanTime: String,
        latestPlanTime: String,
        todayCourses: List<Course>,
        todayPlans: List<StudyPlan>,
        timeResolver: CourseTimeResolver
    ): Pair<Int, Int>? {
        val windowStart = maxOf(currentMinutes, parseMinutes(earliestPlanTime) ?: (8 * 60))
        val windowEnd = parseMinutes(latestPlanTime) ?: (22 * 60)
        if (windowEnd - windowStart < MIN_FREE_SLOT_MINUTES) return null

        val busy = buildList {
            todayCourses.forEach { course ->
                val range = timeResolver.resolve(course)
                val s = parseMinutes(range.startTime)
                val e = parseMinutes(range.endTime)
                if (s != null && e != null && e > s) add(s to e)
            }
            todayPlans.filter { it.status == StudyPlan.STATUS_PENDING }.forEach { plan ->
                val s = parseMinutes(plan.startTime)
                val e = parseMinutes(plan.endTime)
                if (s != null && e != null && e > s) add(s to e)
            }
        }.sortedBy { it.first }

        var cursor = windowStart
        for ((s, e) in busy) {
            if (e <= cursor) continue
            if (s - cursor >= MIN_FREE_SLOT_MINUTES) {
                return cursor to minOf(s, windowEnd)
            }
            cursor = maxOf(cursor, e)
            if (cursor >= windowEnd) return null
        }
        return if (windowEnd - cursor >= MIN_FREE_SLOT_MINUTES) cursor to windowEnd else null
    }

    private fun parseMinutes(value: String?): Int? {
        val match = TIME_PATTERN.matchEntire(value?.trim().orEmpty()) ?: return null
        val h = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return h * 60 + m
    }

    private fun formatMinutes(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 23 * 60 + 59)
        return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
    }
}
