package com.example.campusmate

import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.data.model.UserProfile
import com.example.campusmate.domain.profile.PublicProfileJsonCodec
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PublicProfileJsonCodecTest {
    @Test
    fun buildAndParse_roundTripsGeneralUrlAndPublicFields() {
        val profile = UserProfile(
            nickname = "  Example Person  ",
            school = " Example University ",
            major = " Computer Science ",
            grade = " Teacher ",
            bio = " Learning together ",
            url = " https://example.org/people/profile?lang=zh&view=public#bio "
        )

        val json = PublicProfileJsonCodec.build(profile)
        val payload = JSONObject(json)
        val buddy = PublicProfileJsonCodec.parse(json)

        assertEquals("CampusMate", payload.getString("app"))
        assertEquals(2, payload.getInt("version"))
        assertFalse(payload.has("github"))
        assertEquals(
            StudyBuddy(
                nickname = "Example Person",
                school = "Example University",
                major = "Computer Science",
                grade = "Teacher",
                bio = "Learning together",
                url = "https://example.org/people/profile?lang=zh&view=public#bio"
            ),
            buddy
        )
    }

    @Test
    fun build_respectsEachContactVisibilitySwitchIndependently() {
        for (showEmail in listOf(false, true)) {
            for (showPhone in listOf(false, true)) {
                val profile = UserProfile(
                    nickname = "Example Person",
                    email = " person@example.org ",
                    phone = " +1-202-555-0100 ",
                    showEmail = showEmail,
                    showPhone = showPhone
                )
                val json = PublicProfileJsonCodec.build(profile)
                val payload = JSONObject(json)
                val buddy = PublicProfileJsonCodec.parse(json)

                assertEquals(showEmail, payload.has("email"))
                assertEquals(showPhone, payload.has("phone"))
                assertEquals(if (showEmail) "person@example.org" else null, buddy.email)
                assertEquals(if (showPhone) "+1-202-555-0100" else null, buddy.phone)
            }
        }
    }

    @Test
    fun build_omitsEmptyFieldsAndLocalOnlyMetadata() {
        val payload = JSONObject(
            PublicProfileJsonCodec.build(
                UserProfile(
                    id = 7L,
                    nickname = "Example Person",
                    school = " ",
                    url = " \t ",
                    email = " ",
                    phone = null,
                    showEmail = true,
                    showPhone = true,
                    avatarUri = "content://example/avatar",
                    createdAt = 100L,
                    updatedAt = 200L
                )
            )
        )

        assertEquals(setOf("app", "version", "nickname"), payload.keys().asSequence().toSet())
    }

    @Test
    fun parse_rejectsLegacyGithubCardAndOtherVersions() {
        val legacyJson = """{"app":"CampusMate","version":1,"nickname":"Example Person","github":"https://example.org/legacy"}"""
        assertThrows(IllegalArgumentException::class.java) {
            PublicProfileJsonCodec.parse(legacyJson)
        }
        for (version in listOf(-1, 0, 3)) {
            assertThrows(IllegalArgumentException::class.java) {
                PublicProfileJsonCodec.parse(validPayload().put("version", version).toString())
            }
        }
        val missingVersion = validPayload().apply { remove("version") }
        assertThrows(IllegalArgumentException::class.java) {
            PublicProfileJsonCodec.parse(missingVersion.toString())
        }
    }

    @Test
    fun parse_rejectsWrongOrMissingApp() {
        for (app in listOf("OtherApp", "", "campusmate")) {
            assertThrows(IllegalArgumentException::class.java) {
                PublicProfileJsonCodec.parse(validPayload().put("app", app).toString())
            }
        }
        val missingApp = validPayload().apply { remove("app") }
        assertThrows(IllegalArgumentException::class.java) {
            PublicProfileJsonCodec.parse(missingApp.toString())
        }
    }

    @Test
    fun buildAndParse_rejectBlankOrMissingName() {
        for (nickname in listOf("", " \t\n ")) {
            assertThrows(IllegalArgumentException::class.java) {
                PublicProfileJsonCodec.build(UserProfile(nickname = nickname))
            }
            assertThrows(IllegalArgumentException::class.java) {
                PublicProfileJsonCodec.parse(validPayload().put("nickname", nickname).toString())
            }
        }
        val missingName = validPayload().apply { remove("nickname") }
        assertThrows(IllegalArgumentException::class.java) {
            PublicProfileJsonCodec.parse(missingName.toString())
        }
    }

    @Test
    fun parse_preservesCallerSourceAndDoesNotTrustPayloadSource() {
        val json = validPayload().put("source", 99).toString()

        assertEquals(StudyBuddy.SOURCE_QR, PublicProfileJsonCodec.parse(json).source)
        for (source in listOf(StudyBuddy.SOURCE_QR, StudyBuddy.SOURCE_MANUAL, StudyBuddy.SOURCE_AI_TEACHER)) {
            assertEquals(source, PublicProfileJsonCodec.parse(json, source).source)
        }
    }

    @Test
    fun parse_doesNotTreatLegacyGithubFieldAsUrl() {
        val json = validPayload().put("github", "https://example.org/legacy").toString()

        assertNull(PublicProfileJsonCodec.parse(json).url)
    }

    @Test
    fun parse_normalizesNullAndBlankOptionalFields() {
        val json = validPayload()
            .put("url", JSONObject.NULL)
            .put("email", " \t ")
            .put("phone", JSONObject.NULL)
            .toString()
        val buddy = PublicProfileJsonCodec.parse(json)

        assertNull(buddy.url)
        assertNull(buddy.email)
        assertNull(buddy.phone)
        assertNull(buddy.school)
    }

    private fun validPayload(): JSONObject = JSONObject()
        .put("app", "CampusMate")
        .put("version", 2)
        .put("nickname", "Example Person")
}
