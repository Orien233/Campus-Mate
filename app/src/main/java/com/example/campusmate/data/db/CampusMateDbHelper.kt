package com.example.campusmate.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.provider.BaseColumns

/** Creates the current test-build schema. Historical databases are not supported. */
class CampusMateDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(SQL_CREATE_COURSES)
        db.execSQL(SQL_CREATE_STUDY_TASKS)
        db.execSQL(SQL_CREATE_FOCUS_SESSIONS)
        db.execSQL(SQL_CREATE_STUDY_RECORDS)
        db.execSQL(SQL_CREATE_IMPORT_LOGS)
        db.execSQL(SQL_CREATE_STUDY_BUDDIES)
        db.execSQL(SQL_CREATE_WEATHER_CACHE)
        db.execSQL(SQL_CREATE_STUDY_PLANS)
        db.execSQL(SQL_CREATE_TASK_ATTACHMENTS)
        db.execSQL(SQL_CREATE_AI_MEMORIES)
        db.execSQL(SQL_CREATE_COURSE_MATERIALS)
        db.execSQL(SQL_CREATE_STUDY_FLASHCARDS)
        db.execSQL(SQL_INDEX_COURSES_TIME)
        db.execSQL(SQL_INDEX_TASKS_COURSE)
        db.execSQL(SQL_INDEX_TASKS_DUE)
        db.execSQL(SQL_INDEX_RECORDS_DATE)
        db.execSQL(SQL_INDEX_BUDDIES_URL)
        db.execSQL(SQL_INDEX_BUDDIES_EMAIL)
        db.execSQL(SQL_INDEX_WEATHER_CITY)
        db.execSQL(SQL_INDEX_PLANS_DATE)
        db.execSQL(SQL_INDEX_PLANS_STATUS)
        db.execSQL(SQL_INDEX_ATTACHMENTS_TASK)
        db.execSQL(SQL_INDEX_AI_MEMORIES_ACTIVE)
        db.execSQL(SQL_INDEX_COURSE_MATERIALS_COURSE)
        db.execSQL(SQL_INDEX_STUDY_FLASHCARDS_REVIEW)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // SQLiteOpenHelper requires this callback; never migrate or rebuild old data.
        error("This test build requires a fresh database. Reinstall or clear app data before use.")
    }

    companion object {
        const val DATABASE_NAME = "campus_mate.db"
        const val DATABASE_VERSION = 6

        private const val SQL_CREATE_COURSES = """
            CREATE TABLE courses (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                teacher TEXT,
                classroom TEXT,
                weekday INTEGER NOT NULL,
                start_section INTEGER NOT NULL,
                end_section INTEGER NOT NULL,
                start_week INTEGER DEFAULT 1,
                end_week INTEGER DEFAULT 18,
                week_type INTEGER DEFAULT 0,
                color TEXT,
                note TEXT,
                created_at INTEGER,
                updated_at INTEGER,
                is_deleted INTEGER DEFAULT 0
            )
        """

        private const val SQL_CREATE_STUDY_TASKS = """
            CREATE TABLE study_tasks (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                course_id INTEGER,
                title TEXT NOT NULL,
                description TEXT,
                type INTEGER NOT NULL,
                priority INTEGER DEFAULT 1,
                due_at INTEGER,
                remind_at INTEGER,
                status INTEGER DEFAULT 0,
                created_at INTEGER,
                updated_at INTEGER,
                is_deleted INTEGER DEFAULT 0
            )
        """

        private const val SQL_CREATE_FOCUS_SESSIONS = """
            CREATE TABLE focus_sessions (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                task_id INTEGER,
                course_id INTEGER,
                planned_duration_sec INTEGER,
                actual_duration_sec INTEGER,
                start_at INTEGER,
                end_at INTEGER,
                status INTEGER,
                pause_count INTEGER DEFAULT 0,
                interrupt_count INTEGER DEFAULT 0,
                created_at INTEGER
            )
        """

        private const val SQL_CREATE_STUDY_RECORDS = """
            CREATE TABLE study_records (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                task_id INTEGER,
                course_id INTEGER,
                focus_session_id INTEGER,
                title TEXT,
                duration_sec INTEGER NOT NULL,
                record_date TEXT NOT NULL,
                start_at INTEGER,
                end_at INTEGER,
                source INTEGER,
                note TEXT,
                created_at INTEGER
            )
        """

        private const val SQL_CREATE_IMPORT_LOGS = """
            CREATE TABLE import_logs (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_type INTEGER,
                imported_count INTEGER,
                skipped_count INTEGER,
                conflict_count INTEGER,
                created_at INTEGER,
                message TEXT
            )
        """

        private const val SQL_CREATE_STUDY_BUDDIES = """
            CREATE TABLE IF NOT EXISTS study_buddies (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                nickname TEXT NOT NULL,
                school TEXT,
                major TEXT,
                grade TEXT,
                bio TEXT,
                url TEXT,
                email TEXT,
                phone TEXT,
                source INTEGER,
                added_at INTEGER,
                note TEXT
            )
        """

        private const val SQL_CREATE_WEATHER_CACHE = """
            CREATE TABLE IF NOT EXISTS weather_cache (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                city TEXT,
                weather_text TEXT,
                temperature TEXT,
                humidity TEXT,
                wind TEXT,
                source TEXT,
                raw_json TEXT,
                updated_at INTEGER
            )
        """

        private const val SQL_CREATE_STUDY_PLANS = """
            CREATE TABLE IF NOT EXISTS study_plans (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                plan_date TEXT NOT NULL,
                planned_minutes INTEGER NOT NULL DEFAULT 0,
                actual_minutes INTEGER NOT NULL DEFAULT 0,
                start_time TEXT,
                end_time TEXT,
                type INTEGER NOT NULL DEFAULT 0,
                status INTEGER NOT NULL DEFAULT 0,
                source_type INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER,
                updated_at INTEGER
            )
        """

        private const val SQL_CREATE_TASK_ATTACHMENTS = """
            CREATE TABLE IF NOT EXISTS task_attachments (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                task_id INTEGER NOT NULL,
                uri TEXT NOT NULL,
                mime_type TEXT,
                title TEXT,
                created_at INTEGER
            )
        """

        private const val SQL_CREATE_AI_MEMORIES = """
            CREATE TABLE IF NOT EXISTS ai_memories (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                category INTEGER NOT NULL DEFAULT 4,
                content TEXT NOT NULL,
                is_enabled INTEGER NOT NULL DEFAULT 1,
                is_pinned INTEGER NOT NULL DEFAULT 0,
                expires_at INTEGER,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
        """

        private const val SQL_CREATE_COURSE_MATERIALS = """
            CREATE TABLE IF NOT EXISTS course_materials (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                course_id INTEGER NOT NULL,
                title TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                file_size_bytes INTEGER NOT NULL DEFAULT 0,
                deepseek_file_id TEXT NOT NULL,
                parse_purpose TEXT NOT NULL,
                summary TEXT,
                created_at INTEGER NOT NULL
            )
        """

        private const val SQL_CREATE_STUDY_FLASHCARDS = """
            CREATE TABLE IF NOT EXISTS study_flashcards (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                course_id INTEGER NOT NULL,
                material_id INTEGER,
                front TEXT NOT NULL,
                back TEXT NOT NULL,
                interval_days INTEGER NOT NULL DEFAULT 0,
                ease_factor REAL NOT NULL DEFAULT 2.5,
                repetitions INTEGER NOT NULL DEFAULT 0,
                next_review_at INTEGER NOT NULL,
                last_reviewed_at INTEGER,
                created_at INTEGER NOT NULL
            )
        """

        private const val SQL_INDEX_COURSES_TIME =
            "CREATE INDEX idx_courses_time ON courses(weekday, start_section, end_section, start_week, end_week, is_deleted)"
        private const val SQL_INDEX_TASKS_COURSE =
            "CREATE INDEX idx_tasks_course ON study_tasks(course_id, is_deleted)"
        private const val SQL_INDEX_TASKS_DUE =
            "CREATE INDEX idx_tasks_due ON study_tasks(due_at, status, is_deleted)"
        private const val SQL_INDEX_RECORDS_DATE =
            "CREATE INDEX idx_records_date ON study_records(record_date)"
        private const val SQL_INDEX_BUDDIES_URL =
            "CREATE INDEX IF NOT EXISTS idx_buddies_url ON study_buddies(url)"
        private const val SQL_INDEX_BUDDIES_EMAIL =
            "CREATE INDEX IF NOT EXISTS idx_buddies_email ON study_buddies(email)"
        private const val SQL_INDEX_WEATHER_CITY =
            "CREATE INDEX IF NOT EXISTS idx_weather_city ON weather_cache(city, updated_at)"
        private const val SQL_INDEX_PLANS_DATE =
            "CREATE INDEX IF NOT EXISTS idx_plans_date ON study_plans(plan_date)"
        private const val SQL_INDEX_PLANS_STATUS =
            "CREATE INDEX IF NOT EXISTS idx_plans_status ON study_plans(status)"
        private const val SQL_INDEX_ATTACHMENTS_TASK =
            "CREATE INDEX IF NOT EXISTS idx_attachments_task ON task_attachments(task_id, created_at)"
        private const val SQL_INDEX_AI_MEMORIES_ACTIVE =
            "CREATE INDEX IF NOT EXISTS idx_ai_memories_active ON ai_memories(is_enabled, is_pinned, expires_at, updated_at)"
        private const val SQL_INDEX_COURSE_MATERIALS_COURSE =
            "CREATE INDEX IF NOT EXISTS idx_course_materials_course ON course_materials(course_id, created_at)"
        private const val SQL_INDEX_STUDY_FLASHCARDS_REVIEW =
            "CREATE INDEX IF NOT EXISTS idx_study_flashcards_review ON study_flashcards(course_id, next_review_at)"
    }
}
