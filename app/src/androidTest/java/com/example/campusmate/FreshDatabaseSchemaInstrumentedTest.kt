package com.example.campusmate

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.campusmate.data.db.CampusMateDbHelper
import com.example.campusmate.data.db.CampusMateContract.AiMemories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Checks only a fresh in-memory schema; it never touches an installed app database. */
@RunWith(AndroidJUnit4::class)
class FreshDatabaseSchemaInstrumentedTest {
    @Test
    fun freshSchemaHasContactUrlsAndMemoryTable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SQLiteDatabase.create(null).use { db ->
            CampusMateDbHelper(context).use { it.onCreate(db) }
            assertEquals(6, CampusMateDbHelper.DATABASE_VERSION)
            val tables = buildSet {
                db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }.filterNot { it.startsWith("sqlite_") }.toSet()
            assertEquals(setOf("courses", "study_tasks", "focus_sessions", "study_records",
                "import_logs", "user_profile", "study_buddies", "weather_cache", "study_plans",
                "task_attachments", "ai_memories"), tables)
            listOf("user_profile", "study_buddies").forEach { table ->
                val columns = columns(db, table)
                assertTrue(columns.contains("url"))
                assertFalse(columns.contains("github"))
            }
            assertEquals(
                setOf("_id", "category", "content", "is_enabled", "is_pinned",
                    "expires_at", "created_at", "updated_at"),
                columns(db, "ai_memories")
            )
            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='index' AND name='idx_buddies_url'",
                null
            ).use { assertTrue(it.moveToFirst()) }
            assertMemoryDefaults(db)
        }
    }

    private fun assertMemoryDefaults(db: SQLiteDatabase) {
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='index' AND name='idx_ai_memories_active'",
            null
        ).use { assertTrue(it.moveToFirst()) }
        val id = db.insertOrThrow(AiMemories.TABLE_NAME, null, ContentValues().apply {
            put(AiMemories.COLUMN_CONTENT, "user entered goal")
            put(AiMemories.COLUMN_CREATED_AT, 100L)
            put(AiMemories.COLUMN_UPDATED_AT, 100L)
        })
        db.rawQuery(
            "SELECT category, is_enabled, is_pinned, expires_at FROM ai_memories WHERE _id=?",
            arrayOf(id.toString())
        ).use {
            assertTrue(it.moveToFirst())
            assertEquals(AiMemories.CATEGORY_OTHER, it.getInt(0))
            assertEquals(1, it.getInt(1))
            assertEquals(0, it.getInt(2))
            assertTrue(it.isNull(3))
        }
    }

    private fun columns(db: SQLiteDatabase, table: String): Set<String> = buildSet {
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
        }
    }
}
