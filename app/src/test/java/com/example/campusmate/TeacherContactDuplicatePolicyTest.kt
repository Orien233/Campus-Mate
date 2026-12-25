package com.example.campusmate

import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.domain.ai.teacher.TeacherContactDuplicatePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TeacherContactDuplicatePolicyTest {
    private val teacher = StudyBuddy(
        nickname = "Example Teacher",
        school = "Example University",
        major = "Mathematics",
        url = "https://example.org/people/teacher"
    )

    @Test
    fun sameNameAndOrganization_doNotHideDifferentPeople() {
        assertFalse(matches(teacher.copy(url = "https://example.org/people/another")))
        assertFalse(matches(teacher.copy(url = null)))
    }

    @Test
    fun unknownOrganizations_doNotMakeNamesUnique() {
        assertFalse(TeacherContactDuplicatePolicy.matches(
            teacher.copy(school = null, url = "https://example.org/people/another"),
            teacher.copy(school = null)
        ))
    }

    @Test
    fun sharedFacultyPage_preservesDifferentNamesAndDepartments() {
        assertFalse(matches(teacher.copy(nickname = "Another Teacher")))
        assertFalse(matches(teacher.copy(major = "Physics")))
        assertFalse(matches(teacher.copy(school = "Another University")))
    }

    @Test
    fun matchingNameAndEmail_identifyAnExistingContact() {
        assertTrue(TeacherContactDuplicatePolicy.matches(
            teacher.copy(email = " PERSON@example.org ", url = null),
            teacher.copy(email = "person@example.org")
        ))
        assertFalse(TeacherContactDuplicatePolicy.matches(
            teacher.copy(nickname = "Another Teacher", email = "office@example.org"),
            teacher.copy(email = "office@example.org")
        ))
    }

    @Test
    fun matchingUrlAndIdentity_skipRepeatedDiscoveryOnly() {
        assertTrue(matches(teacher.copy(id = 42, source = StudyBuddy.SOURCE_AI_TEACHER)))
        assertFalse(matches(teacher.copy(url = "https://example.org/people/Teacher")))
        assertFalse(TeacherContactDuplicatePolicy.matches(
            teacher.copy(url = null, email = " "),
            teacher.copy(url = null, email = " ")
        ))
    }

    private fun matches(candidate: StudyBuddy) = TeacherContactDuplicatePolicy.matches(candidate, teacher)
}
