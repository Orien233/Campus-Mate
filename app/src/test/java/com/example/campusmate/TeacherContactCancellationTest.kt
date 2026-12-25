package com.example.campusmate

import com.example.campusmate.data.model.llm.LlmProviderConfig
import com.example.campusmate.domain.ai.teacher.TeacherContactDiscoveryService
import com.example.campusmate.domain.ai.teacher.TeacherContactSearchInput
import com.example.campusmate.domain.ai.teacher.TeacherEvidencePolicy
import com.example.campusmate.domain.ai.teacher.TeacherPublicEvidence
import com.example.campusmate.domain.ai.teacher.TeacherPublicSearchResponse
import com.example.campusmate.domain.ai.teacher.TeacherPublicSearchSource
import com.example.campusmate.domain.llm.LlmClient
import com.example.campusmate.domain.llm.LlmGenerateRequest
import com.example.campusmate.domain.llm.LlmGenerateResult
import com.example.campusmate.domain.llm.LlmSettingsSource
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TeacherContactCancellationTest {
    @Test
    fun cancelledRequestNeverStartsSearchOrModel() {
        val service = TeacherContactDiscoveryService(
            settings,
            TeacherPublicSearchSource { error("Search must not start") },
            clientFactory = { error("Model must not start") }
        )

        assertThrows(CancellationException::class.java) {
            service.generate(input) { throw CancellationException("Cancelled") }
        }
    }

    @Test
    fun cancellationDuringSearchStopsBeforeModel() {
        var cancelled = false
        val service = TeacherContactDiscoveryService(
            settings,
            TeacherPublicSearchSource {
                cancelled = true
                searchResponse
            },
            clientFactory = { error("Model must not start after cancellation") }
        )

        assertThrows(CancellationException::class.java) {
            service.generate(input) {
                if (cancelled) throw CancellationException("Cancelled")
            }
        }
    }

    @Test
    fun searchCancellationIsNotConvertedIntoFailure() {
        val cancelled = CancellationException("Search cancelled")
        val service = TeacherContactDiscoveryService(
            settings,
            TeacherPublicSearchSource { throw cancelled },
            clientFactory = { error("Model must not start") }
        )

        assertSame(cancelled, assertThrows(CancellationException::class.java) { service.generate(input) })
    }

    @Test
    fun modelCancellationIsNotConvertedIntoFailure() {
        val cancelled = CancellationException("Model cancelled")
        val service = TeacherContactDiscoveryService(
            settings,
            TeacherPublicSearchSource { searchResponse },
            clientFactory = { client { throw cancelled } }
        )

        assertSame(cancelled, assertThrows(CancellationException::class.java) { service.generate(input) })
    }

    @Test
    fun swallowedModelInterruptionStillCancelsTheRequest() {
        var cancelled = false
        val service = TeacherContactDiscoveryService(
            settings,
            TeacherPublicSearchSource { searchResponse },
            clientFactory = {
                client {
                    cancelled = true
                    // The current synchronous clients can convert interrupted I/O into a failure.
                    LlmGenerateResult.Failure("Interrupted I/O")
                }
            }
        )

        assertThrows(CancellationException::class.java) {
            service.generate(input) {
                if (cancelled) throw CancellationException("Cancelled")
            }
        }
    }

    @Test
    fun cancellingOwnerInterruptsBlockingSearchWithoutStartingModel() = runBlocking {
        val started = CountDownLatch(1)
        val interrupted = AtomicBoolean(false)
        val service = TeacherContactDiscoveryService(
            settings,
            TeacherPublicSearchSource {
                started.countDown()
                try {
                    CountDownLatch(1).await(5, TimeUnit.SECONDS)
                } catch (error: InterruptedException) {
                    interrupted.set(true)
                    throw error
                }
                error("Search should have been interrupted")
            },
            clientFactory = { error("Model must not start after cancellation") }
        )
        val requestJob = launch(Dispatchers.Default) {
            val requestContext = currentCoroutineContext()
            runInterruptible(Dispatchers.IO) {
                service.generate(input) { requestContext.ensureActive() }
            }
        }

        try {
            assertTrue("Fake search did not start", started.await(5, TimeUnit.SECONDS))
        } finally {
            requestJob.cancelAndJoin()
        }
        assertTrue("Blocking search did not receive an interrupt", interrupted.get())
    }

    private fun client(generate: () -> LlmGenerateResult): LlmClient = object : LlmClient {
        override fun generate(
            request: LlmGenerateRequest,
            config: LlmProviderConfig,
            apiKey: String
        ): LlmGenerateResult = generate()

        override fun testConnection(config: LlmProviderConfig, apiKey: String): LlmGenerateResult =
            error("Connection test is not part of discovery")
    }

    private val input = TeacherContactSearchInput("示例课程", "示例教师")
    private val searchResponse = TeacherPublicSearchResponse(
        listOf(
            TeacherPublicEvidence(
                evidenceRef = requireNotNull(TeacherEvidencePolicy.evidenceRefForUrl("https://example.edu/teacher")),
                title = "示例教师",
                url = "https://example.edu/teacher",
                snippet = "公开简介"
            )
        )
    )
    private val settings = object : LlmSettingsSource {
        override fun getConfig() = LlmProviderConfig(enabled = true, teacherLookupEnabled = true)
        override fun hasApiKey() = true
        override fun getApiKey() = "test-only-placeholder"
    }
}
