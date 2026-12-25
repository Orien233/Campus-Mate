package com.example.campusmate

import com.example.campusmate.domain.ai.teacher.TeacherEvidencePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TeacherEvidencePolicyTest {
    @Test
    fun normalizeHttpUrl_rejectsLocalAndPrivateLiteralHosts() {
        listOf(
            "http://localhost/profile",
            "https://127.0.0.1/profile",
            "https://10.0.0.1/profile",
            "https://172.16.5.4/profile",
            "https://192.168.1.2/profile",
            "https://169.254.1.1/profile",
            "https://[::1]/profile",
            "https://[fc00::1]/profile",
            "https://[fe80::1]/profile",
            "https://localhost./profile",
            "https://faculty.localhost/profile",
            "https://faculty.local/profile",
            "https://faculty.internal/profile",
            "https://faculty.home.arpa/profile",
            "https://intranet/profile",
            "https://2130706433/profile",
            "https://127.1/profile",
            "https://0x7f000001/profile",
            "https://0177.0.0.1/profile",
            "https://[::ffff:127.0.0.1]/profile",
            "https://[fe80::1%25eth0]/profile",
            "https://0.0.0.1/profile",
            "https://100.64.1.1/profile",
            "https://224.0.0.1/profile",
            "https://[ff02::1]/profile",
            "https://255.255.255.255/profile"
        ).forEach { url -> assertNull(url, TeacherEvidencePolicy.normalizeHttpUrl(url)) }

        assertNotNull(TeacherEvidencePolicy.normalizeHttpUrl("https://example.edu/profile"))
    }

    @Test
    fun normalizeHttpUrl_preservesEscapesAndEvidenceRefAcrossRepeatedNormalization() {
        val raw = "HTTPS://Example.EDU.:443/faculty/%E5%BC%A0%20san?next=%2Fprofile%3Fa%3D1&name=%25#bio"
        val expected = "https://example.edu/faculty/%E5%BC%A0%20san?next=%2Fprofile%3Fa%3D1&name=%25"

        assertEquals(expected, TeacherEvidencePolicy.normalizeHttpUrl(raw))
        assertEquals(expected, TeacherEvidencePolicy.normalizeHttpUrl(expected))
        assertEquals(TeacherEvidencePolicy.evidenceRefForUrl(raw), TeacherEvidencePolicy.evidenceRefForUrl(expected))
    }

    @Test
    fun normalizeHttpUrl_handlesPublicHostsAndRejectsCredentialsInvalidPortsAndSchemes() {
        assertEquals("http://example.edu/", TeacherEvidencePolicy.normalizeHttpUrl("http://EXAMPLE.edu:80"))
        assertNotNull(TeacherEvidencePolicy.normalizeHttpUrl("https://8.8.8.8/profile"))
        assertNotNull(TeacherEvidencePolicy.normalizeHttpUrl("https://[2606:4700:4700::1111]/profile"))
        listOf(
            "https://user:password@example.edu/profile",
            "https://example.edu:65536/profile",
            "https://example.edu:0/profile",
            "javascript:alert(1)",
            "file:///profile",
            "//example.edu/profile",
            "https://example.edu/%not-escaped"
        ).forEach { url -> assertNull(url, TeacherEvidencePolicy.normalizeHttpUrl(url)) }
    }
}
