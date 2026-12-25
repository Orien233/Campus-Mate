package com.example.campusmate.domain.profile

import com.example.campusmate.app.AppConfig
import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.data.model.UserProfile
import org.json.JSONObject

/** Pure JSON contract for public study cards; persistence stays in repositories. */
object PublicProfileJsonCodec {
    const val PUBLIC_PROFILE_VERSION = 2

    fun build(profile: UserProfile): String {
        require(profile.nickname.isNotBlank()) { "Profile nickname cannot be blank." }
        val json = JSONObject()
            .put("app", AppConfig.APP_NAME)
            .put("version", PUBLIC_PROFILE_VERSION)
            .put("nickname", profile.nickname.trim())
        json.putIfNotBlank("school", profile.school)
        json.putIfNotBlank("major", profile.major)
        json.putIfNotBlank("grade", profile.grade)
        json.putIfNotBlank("bio", profile.bio)
        json.putIfNotBlank("url", profile.url)
        if (profile.showEmail) {
            json.putIfNotBlank("email", profile.email)
        }
        if (profile.showPhone) {
            json.putIfNotBlank("phone", profile.phone)
        }
        return json.toString()
    }

    fun parse(json: String, source: Int = StudyBuddy.SOURCE_QR): StudyBuddy {
        val payload = JSONObject(json)
        val app = payload.optString("app")
        if (app != AppConfig.APP_NAME) {
            throw IllegalArgumentException("Unsupported profile app: $app")
        }
        val version = payload.optInt("version", -1)
        if (version != PUBLIC_PROFILE_VERSION) {
            throw IllegalArgumentException("Unsupported profile version: $version")
        }
        val nickname = payload.optString("nickname").trim()
        require(nickname.isNotBlank()) { "Profile nickname is required." }
        return StudyBuddy(
            nickname = nickname,
            school = payload.optNullableString("school"),
            major = payload.optNullableString("major"),
            grade = payload.optNullableString("grade"),
            bio = payload.optNullableString("bio"),
            url = payload.optNullableString("url"),
            email = payload.optNullableString("email"),
            phone = payload.optNullableString("phone"),
            source = source
        )
    }

    private fun JSONObject.putIfNotBlank(name: String, value: String?) {
        val trimmed = value?.trimToNull() ?: return
        put(name, trimmed)
    }

    private fun JSONObject.optNullableString(name: String): String? {
        if (!has(name) || isNull(name)) return null
        return optString(name).trimToNull()
    }

    private fun String.trimToNull(): String? = trim().takeIf { it.isNotEmpty() }
}
