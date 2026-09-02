package com.example.campusmate.data.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.BaseColumns
import com.example.campusmate.data.db.CampusMateContract
import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.data.model.UserProfile
import com.example.campusmate.domain.profile.PublicProfileJsonCodec
import com.example.campusmate.util.DateTimeUtils
import com.example.campusmate.util.DbUtils.getBooleanFlag
import com.example.campusmate.util.DbUtils.getNullableString
import com.example.campusmate.util.DbUtils.getRequiredLong
import com.example.campusmate.util.DbUtils.getRequiredString

/** Repository for the local study-card profile and its public JSON payload. */
class UserProfileRepository(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun getProfile(): UserProfile? {
        return queryProfiles(
            sortOrder = "${CampusMateContract.UserProfile.COLUMN_UPDATED_AT} DESC LIMIT 1"
        ).firstOrNull()
    }

    fun saveProfile(profile: UserProfile): Long {
        validateProfile(profile)
        val now = DateTimeUtils.nowMillis()
        val existing = if (profile.id > 0L) profile else getProfile()
        return if (existing != null && existing.id > 0L) {
            resolver.update(
                CampusMateContract.UserProfile.buildItemUri(existing.id),
                profile.toContentValues(
                    createdAt = existing.createdAt.takeIf { it > 0L },
                    updatedAt = now
                ),
                null,
                null
            )
            existing.id
        } else {
            val uri = resolver.insert(
                CampusMateContract.UserProfile.CONTENT_URI,
                profile.toContentValues(createdAt = now, updatedAt = now)
            )
            uri?.let(ContentUris::parseId) ?: -1L
        }
    }

    fun buildPublicProfileJson(): String {
        val profile = getProfile() ?: throw IllegalStateException("Profile is empty.")
        return PublicProfileJsonCodec.build(profile)
    }

    fun parsePublicProfileJson(json: String, source: Int = StudyBuddy.SOURCE_QR): StudyBuddy {
        return PublicProfileJsonCodec.parse(json, source)
    }

    private fun queryProfiles(sortOrder: String? = null): List<UserProfile> {
        val profiles = mutableListOf<UserProfile>()
        resolver.query(CampusMateContract.UserProfile.CONTENT_URI, null, null, null, sortOrder)?.use { cursor ->
            while (cursor.moveToNext()) {
                profiles.add(
                    UserProfile(
                        id = cursor.getRequiredLong(BaseColumns._ID),
                        nickname = cursor.getRequiredString(CampusMateContract.UserProfile.COLUMN_NICKNAME),
                        school = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_SCHOOL),
                        major = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_MAJOR),
                        grade = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_GRADE),
                        bio = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_BIO),
                        avatarUri = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_AVATAR_URI),
                        url = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_URL),
                        email = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_EMAIL),
                        phone = cursor.getNullableString(CampusMateContract.UserProfile.COLUMN_PHONE),
                        showEmail = cursor.getBooleanFlag(CampusMateContract.UserProfile.COLUMN_SHOW_EMAIL),
                        showPhone = cursor.getBooleanFlag(CampusMateContract.UserProfile.COLUMN_SHOW_PHONE),
                        createdAt = cursor.getRequiredLong(CampusMateContract.UserProfile.COLUMN_CREATED_AT),
                        updatedAt = cursor.getRequiredLong(CampusMateContract.UserProfile.COLUMN_UPDATED_AT)
                    )
                )
            }
        }
        return profiles
    }

    private fun UserProfile.toContentValues(createdAt: Long? = null, updatedAt: Long? = null): ContentValues {
        return ContentValues().apply {
            put(CampusMateContract.UserProfile.COLUMN_NICKNAME, nickname.trim())
            put(CampusMateContract.UserProfile.COLUMN_SCHOOL, school?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_MAJOR, major?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_GRADE, grade?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_BIO, bio?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_AVATAR_URI, avatarUri?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_URL, url?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_EMAIL, email?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_PHONE, phone?.trimToNull())
            put(CampusMateContract.UserProfile.COLUMN_SHOW_EMAIL, if (showEmail) 1 else 0)
            put(CampusMateContract.UserProfile.COLUMN_SHOW_PHONE, if (showPhone) 1 else 0)
            createdAt?.let { put(CampusMateContract.UserProfile.COLUMN_CREATED_AT, it) }
            updatedAt?.let { put(CampusMateContract.UserProfile.COLUMN_UPDATED_AT, it) }
        }
    }

    private fun validateProfile(profile: UserProfile) {
        require(profile.nickname.isNotBlank()) { "Profile nickname cannot be blank." }
    }

    private fun String.trimToNull(): String? = trim().takeIf { it.isNotEmpty() }

    companion object {
        const val PUBLIC_PROFILE_VERSION = PublicProfileJsonCodec.PUBLIC_PROFILE_VERSION
    }
}
