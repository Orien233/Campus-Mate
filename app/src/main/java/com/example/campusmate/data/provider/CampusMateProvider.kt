package com.example.campusmate.data.provider

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.SQLException
import android.database.sqlite.SQLiteQueryBuilder
import android.net.Uri
import android.provider.BaseColumns
import com.example.campusmate.data.db.CampusMateContract
import com.example.campusmate.data.db.CampusMateDbHelper

/** ContentProvider boundary for all CampusMate local data access. */
class CampusMateProvider : ContentProvider() {
    private lateinit var dbHelper: CampusMateDbHelper

    override fun onCreate(): Boolean {
        val appContext = context?.applicationContext ?: return false
        dbHelper = CampusMateDbHelper(appContext)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val match = uriMatcher.match(uri)
        val queryBuilder = SQLiteQueryBuilder().apply {
            tables = tableForMatch(match)
            itemIdForMatch(match, uri)?.let { id ->
                appendWhere("${BaseColumns._ID}=$id")
            }
        }

        val cursor = queryBuilder.query(
            dbHelper.readableDatabase,
            projection,
            selection,
            selectionArgs,
            null,
            null,
            sortOrder
        )
        cursor.setNotificationUri(context?.contentResolver, uri)
        return cursor
    }

    override fun getType(uri: Uri): String {
        return when (uriMatcher.match(uri)) {
            COURSES -> CampusMateContract.Courses.CONTENT_TYPE
            COURSE_ID -> CampusMateContract.Courses.CONTENT_ITEM_TYPE
            TASKS -> CampusMateContract.StudyTasks.CONTENT_TYPE
            TASK_ID -> CampusMateContract.StudyTasks.CONTENT_ITEM_TYPE
            FOCUS_SESSIONS -> CampusMateContract.FocusSessions.CONTENT_TYPE
            FOCUS_SESSION_ID -> CampusMateContract.FocusSessions.CONTENT_ITEM_TYPE
            STUDY_RECORDS -> CampusMateContract.StudyRecords.CONTENT_TYPE
            STUDY_RECORD_ID -> CampusMateContract.StudyRecords.CONTENT_ITEM_TYPE
            IMPORT_LOGS -> CampusMateContract.ImportLogs.CONTENT_TYPE
            IMPORT_LOG_ID -> CampusMateContract.ImportLogs.CONTENT_ITEM_TYPE
            STUDY_BUDDIES -> CampusMateContract.StudyBuddies.CONTENT_TYPE
            STUDY_BUDDY_ID -> CampusMateContract.StudyBuddies.CONTENT_ITEM_TYPE
            WEATHER_CACHE -> CampusMateContract.WeatherCache.CONTENT_TYPE
            WEATHER_CACHE_ID -> CampusMateContract.WeatherCache.CONTENT_ITEM_TYPE
            STUDY_PLANS -> CampusMateContract.StudyPlans.CONTENT_TYPE
            STUDY_PLAN_ID -> CampusMateContract.StudyPlans.CONTENT_ITEM_TYPE
            TASK_ATTACHMENTS -> CampusMateContract.TaskAttachments.CONTENT_TYPE
            TASK_ATTACHMENT_ID -> CampusMateContract.TaskAttachments.CONTENT_ITEM_TYPE
            AI_MEMORIES -> CampusMateContract.AiMemories.CONTENT_TYPE
            AI_MEMORY_ID -> CampusMateContract.AiMemories.CONTENT_ITEM_TYPE
            COURSE_MATERIALS -> CampusMateContract.CourseMaterials.CONTENT_TYPE
            COURSE_MATERIAL_ID -> CampusMateContract.CourseMaterials.CONTENT_ITEM_TYPE
            STUDY_FLASHCARDS -> CampusMateContract.StudyFlashcards.CONTENT_TYPE
            STUDY_FLASHCARD_ID -> CampusMateContract.StudyFlashcards.CONTENT_ITEM_TYPE
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val match = uriMatcher.match(uri)
        if (!isCollectionMatch(match)) {
            throw IllegalArgumentException("Insert does not support item URI: $uri")
        }

        val table = tableForMatch(match)
        val rowId = dbHelper.writableDatabase.insert(table, null, values ?: ContentValues())
        if (rowId <= 0L) {
            throw SQLException("Failed to insert row into $uri")
        }

        val insertedUri = ContentUris.withAppendedId(collectionUriForMatch(match), rowId)
        notifyChange(insertedUri)
        return insertedUri
    }

    override fun bulkInsert(uri: Uri, values: Array<out ContentValues>): Int {
        val match = uriMatcher.match(uri)
        if (!isCollectionMatch(match)) {
            throw IllegalArgumentException("Bulk insert does not support item URI: $uri")
        }

        val db = dbHelper.writableDatabase
        val table = tableForMatch(match)
        var insertedCount = 0
        db.beginTransaction()
        try {
            values.forEach { contentValues ->
                val rowId = db.insert(table, null, contentValues)
                if (rowId > 0L) {
                    insertedCount++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (insertedCount > 0) {
            notifyChange(uri)
        }
        return insertedCount
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        val match = uriMatcher.match(uri)
        val table = tableForMatch(match)
        val (finalSelection, finalSelectionArgs) = withItemSelection(match, uri, selection, selectionArgs)
        val rows = dbHelper.writableDatabase.update(table, values, finalSelection, finalSelectionArgs)
        if (rows > 0) {
            notifyChange(uri)
        }
        return rows
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        val match = uriMatcher.match(uri)
        val table = tableForMatch(match)
        val (finalSelection, finalSelectionArgs) = withItemSelection(match, uri, selection, selectionArgs)
        val rows = dbHelper.writableDatabase.delete(table, finalSelection, finalSelectionArgs)
        if (rows > 0) {
            notifyChange(uri)
        }
        return rows
    }

    private fun tableForMatch(match: Int): String {
        return when (match) {
            COURSES, COURSE_ID -> CampusMateContract.Courses.TABLE_NAME
            TASKS, TASK_ID -> CampusMateContract.StudyTasks.TABLE_NAME
            FOCUS_SESSIONS, FOCUS_SESSION_ID -> CampusMateContract.FocusSessions.TABLE_NAME
            STUDY_RECORDS, STUDY_RECORD_ID -> CampusMateContract.StudyRecords.TABLE_NAME
            IMPORT_LOGS, IMPORT_LOG_ID -> CampusMateContract.ImportLogs.TABLE_NAME
            STUDY_BUDDIES, STUDY_BUDDY_ID -> CampusMateContract.StudyBuddies.TABLE_NAME
            WEATHER_CACHE, WEATHER_CACHE_ID -> CampusMateContract.WeatherCache.TABLE_NAME
            STUDY_PLANS, STUDY_PLAN_ID -> CampusMateContract.StudyPlans.TABLE_NAME
            TASK_ATTACHMENTS, TASK_ATTACHMENT_ID -> CampusMateContract.TaskAttachments.TABLE_NAME
            AI_MEMORIES, AI_MEMORY_ID -> CampusMateContract.AiMemories.TABLE_NAME
            COURSE_MATERIALS, COURSE_MATERIAL_ID -> CampusMateContract.CourseMaterials.TABLE_NAME
            STUDY_FLASHCARDS, STUDY_FLASHCARD_ID -> CampusMateContract.StudyFlashcards.TABLE_NAME
            else -> throw IllegalArgumentException("Unknown URI match: $match")
        }
    }

    private fun itemIdForMatch(match: Int, uri: Uri): Long? {
        return when (match) {
            COURSE_ID,
            TASK_ID,
            FOCUS_SESSION_ID,
            STUDY_RECORD_ID,
            IMPORT_LOG_ID,
            STUDY_BUDDY_ID,
            WEATHER_CACHE_ID,
            STUDY_PLAN_ID,
            TASK_ATTACHMENT_ID,
            AI_MEMORY_ID,
            COURSE_MATERIAL_ID,
            STUDY_FLASHCARD_ID -> ContentUris.parseId(uri)
            else -> null
        }
    }

    private fun withItemSelection(
        match: Int,
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Pair<String?, Array<String>?> {
        val id = itemIdForMatch(match, uri) ?: return Pair(selection, selectionArgs?.map { it }?.toTypedArray())
        val idSelection = "${BaseColumns._ID}=?"
        val idSelectionArgs = arrayOf(id.toString())
        if (selection.isNullOrBlank()) {
            return Pair(idSelection, idSelectionArgs)
        }
        return Pair("($idSelection) AND ($selection)", idSelectionArgs + selectionArgs.orEmpty())
    }

    private fun collectionUriForMatch(match: Int): Uri {
        return when (match) {
            COURSES -> CampusMateContract.Courses.CONTENT_URI
            TASKS -> CampusMateContract.StudyTasks.CONTENT_URI
            FOCUS_SESSIONS -> CampusMateContract.FocusSessions.CONTENT_URI
            STUDY_RECORDS -> CampusMateContract.StudyRecords.CONTENT_URI
            IMPORT_LOGS -> CampusMateContract.ImportLogs.CONTENT_URI
            STUDY_BUDDIES -> CampusMateContract.StudyBuddies.CONTENT_URI
            WEATHER_CACHE -> CampusMateContract.WeatherCache.CONTENT_URI
            STUDY_PLANS -> CampusMateContract.StudyPlans.CONTENT_URI
            TASK_ATTACHMENTS -> CampusMateContract.TaskAttachments.CONTENT_URI
            AI_MEMORIES -> CampusMateContract.AiMemories.CONTENT_URI
            COURSE_MATERIALS -> CampusMateContract.CourseMaterials.CONTENT_URI
            STUDY_FLASHCARDS -> CampusMateContract.StudyFlashcards.CONTENT_URI
            else -> throw IllegalArgumentException("Not a collection match: $match")
        }
    }

    private fun isCollectionMatch(match: Int): Boolean {
        return match == COURSES ||
            match == TASKS ||
            match == FOCUS_SESSIONS ||
            match == STUDY_RECORDS ||
            match == IMPORT_LOGS ||
            match == STUDY_BUDDIES ||
            match == WEATHER_CACHE ||
            match == STUDY_PLANS ||
            match == TASK_ATTACHMENTS ||
            match == AI_MEMORIES ||
            match == COURSE_MATERIALS ||
            match == STUDY_FLASHCARDS
    }

    private fun notifyChange(uri: Uri) {
        context?.contentResolver?.notifyChange(uri, null)
    }

    companion object {
        private const val COURSES = 100
        private const val COURSE_ID = 101
        private const val TASKS = 200
        private const val TASK_ID = 201
        private const val FOCUS_SESSIONS = 300
        private const val FOCUS_SESSION_ID = 301
        private const val STUDY_RECORDS = 400
        private const val STUDY_RECORD_ID = 401
        private const val IMPORT_LOGS = 500
        private const val IMPORT_LOG_ID = 501
        private const val STUDY_BUDDIES = 700
        private const val STUDY_BUDDY_ID = 701
        private const val WEATHER_CACHE = 800
        private const val WEATHER_CACHE_ID = 801
        private const val STUDY_PLANS = 900
        private const val STUDY_PLAN_ID = 901
        private const val TASK_ATTACHMENTS = 1000
        private const val TASK_ATTACHMENT_ID = 1001
        private const val AI_MEMORIES = 1100
        private const val AI_MEMORY_ID = 1101
        private const val COURSE_MATERIALS = 1200
        private const val COURSE_MATERIAL_ID = 1201
        private const val STUDY_FLASHCARDS = 1300
        private const val STUDY_FLASHCARD_ID = 1301

        private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_COURSES, COURSES)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_COURSES}/#", COURSE_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_TASKS, TASKS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_TASKS}/#", TASK_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_FOCUS_SESSIONS, FOCUS_SESSIONS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_FOCUS_SESSIONS}/#", FOCUS_SESSION_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_STUDY_RECORDS, STUDY_RECORDS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_STUDY_RECORDS}/#", STUDY_RECORD_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_IMPORT_LOGS, IMPORT_LOGS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_IMPORT_LOGS}/#", IMPORT_LOG_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_STUDY_BUDDIES, STUDY_BUDDIES)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_STUDY_BUDDIES}/#", STUDY_BUDDY_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_WEATHER_CACHE, WEATHER_CACHE)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_WEATHER_CACHE}/#", WEATHER_CACHE_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_STUDY_PLANS, STUDY_PLANS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_STUDY_PLANS}/#", STUDY_PLAN_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_TASK_ATTACHMENTS, TASK_ATTACHMENTS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_TASK_ATTACHMENTS}/#", TASK_ATTACHMENT_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_AI_MEMORIES, AI_MEMORIES)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_AI_MEMORIES}/#", AI_MEMORY_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_COURSE_MATERIALS, COURSE_MATERIALS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_COURSE_MATERIALS}/#", COURSE_MATERIAL_ID)
            addURI(CampusMateContract.AUTHORITY, CampusMateContract.PATH_STUDY_FLASHCARDS, STUDY_FLASHCARDS)
            addURI(CampusMateContract.AUTHORITY, "${CampusMateContract.PATH_STUDY_FLASHCARDS}/#", STUDY_FLASHCARD_ID)
        }
    }
}
