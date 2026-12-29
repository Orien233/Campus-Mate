package com.example.campusmate.data.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.BaseColumns
import com.example.campusmate.data.db.CampusMateContract.CourseMaterials
import com.example.campusmate.data.model.CourseMaterial
import com.example.campusmate.util.DateTimeUtils
import com.example.campusmate.util.DbUtils.getNullableString
import com.example.campusmate.util.DbUtils.getRequiredLong
import com.example.campusmate.util.DbUtils.getRequiredString

/** Repository for DeepSeek-uploaded course materials scoped behind ContentResolver. */
class CourseMaterialRepository(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun addMaterial(material: CourseMaterial): Long {
        require(material.courseId > 0L) { "courseId is required." }
        require(material.title.isNotBlank()) { "Material title cannot be blank." }
        require(material.deepSeekFileId.isNotBlank()) { "deepSeekFileId cannot be blank." }
        val now = material.createdAt.takeIf { it > 0L } ?: DateTimeUtils.nowMillis()
        val values = ContentValues().apply {
            put(CourseMaterials.COLUMN_COURSE_ID, material.courseId)
            put(CourseMaterials.COLUMN_TITLE, material.title.trim())
            put(CourseMaterials.COLUMN_MIME_TYPE, material.mimeType.trim())
            put(CourseMaterials.COLUMN_FILE_SIZE_BYTES, material.fileSizeBytes.coerceAtLeast(0L))
            put(CourseMaterials.COLUMN_DEEPSEEK_FILE_ID, material.deepSeekFileId.trim())
            put(CourseMaterials.COLUMN_PARSE_PURPOSE, material.parsePurpose.trim())
            put(CourseMaterials.COLUMN_SUMMARY, material.summary?.trim()?.takeIf { it.isNotEmpty() })
            put(CourseMaterials.COLUMN_CREATED_AT, now)
        }
        val uri = resolver.insert(CourseMaterials.CONTENT_URI, values)
        return uri?.let(ContentUris::parseId) ?: -1L
    }

    fun getMaterialsByCourse(courseId: Long): List<CourseMaterial> {
        return query(
            selection = "${CourseMaterials.COLUMN_COURSE_ID}=?",
            selectionArgs = arrayOf(courseId.toString()),
            sortOrder = "${CourseMaterials.COLUMN_CREATED_AT} DESC"
        )
    }

    fun getAllMaterials(): List<CourseMaterial> {
        return query(sortOrder = "${CourseMaterials.COLUMN_CREATED_AT} DESC")
    }

    fun updateSummary(id: Long, summary: String): Boolean {
        require(id > 0L) { "Material id is required." }
        val normalized = summary.trim().takeIf { it.isNotEmpty() } ?: return false
        val values = ContentValues().apply {
            put(CourseMaterials.COLUMN_SUMMARY, normalized)
        }
        return resolver.update(CourseMaterials.buildItemUri(id), values, null, null) > 0
    }

    fun deleteMaterial(id: Long): Boolean {
        require(id > 0L) { "Material id is required." }
        return resolver.delete(CourseMaterials.buildItemUri(id), null, null) > 0
    }

    private fun query(
        selection: String? = null,
        selectionArgs: Array<String>? = null,
        sortOrder: String? = null
    ): List<CourseMaterial> {
        val list = mutableListOf<CourseMaterial>()
        resolver.query(CourseMaterials.CONTENT_URI, null, selection, selectionArgs, sortOrder)?.use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    CourseMaterial(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        courseId = cursor.getRequiredLong(CourseMaterials.COLUMN_COURSE_ID),
                        title = cursor.getRequiredString(CourseMaterials.COLUMN_TITLE),
                        mimeType = cursor.getRequiredString(CourseMaterials.COLUMN_MIME_TYPE),
                        fileSizeBytes = cursor.getRequiredLong(CourseMaterials.COLUMN_FILE_SIZE_BYTES),
                        deepSeekFileId = cursor.getRequiredString(CourseMaterials.COLUMN_DEEPSEEK_FILE_ID),
                        parsePurpose = cursor.getRequiredString(CourseMaterials.COLUMN_PARSE_PURPOSE),
                        summary = cursor.getNullableString(CourseMaterials.COLUMN_SUMMARY),
                        createdAt = cursor.getRequiredLong(CourseMaterials.COLUMN_CREATED_AT)
                    )
                )
            }
        }
        return list
    }
}
