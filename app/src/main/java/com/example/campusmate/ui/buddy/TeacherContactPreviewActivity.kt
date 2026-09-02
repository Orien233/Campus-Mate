package com.example.campusmate.ui.buddy

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.campusmate.R
import com.example.campusmate.data.model.Course
import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.data.repository.CourseRepository
import com.example.campusmate.data.repository.LlmSettingsRepository
import com.example.campusmate.data.repository.StudyBuddyRepository
import com.example.campusmate.data.repository.UserProfileRepository
import com.example.campusmate.domain.ai.teacher.TeacherContactCandidate
import com.example.campusmate.domain.ai.teacher.TeacherContactDiscoveryService
import com.example.campusmate.domain.ai.teacher.TeacherContactDuplicatePolicy
import com.example.campusmate.domain.ai.teacher.TeacherContactError
import com.example.campusmate.domain.ai.teacher.TeacherContactResult
import com.example.campusmate.domain.ai.teacher.TeacherContactSearchInput
import com.example.campusmate.domain.ai.teacher.TeacherLookupCourseInput
import com.example.campusmate.domain.ai.teacher.TeacherLookupLaunchPolicy
import com.example.campusmate.domain.ai.teacher.TeacherPublicEvidence
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** Searches public teacher information and saves only candidates explicitly confirmed by the user. */
class TeacherContactPreviewActivity : AppCompatActivity() {
    private lateinit var rootView: View
    private lateinit var recyclerView: RecyclerView
    private lateinit var loadingGroup: View
    private lateinit var messageGroup: View
    private lateinit var messageText: TextView
    private lateinit var retryButton: MaterialButton
    private lateinit var confirmButton: MaterialButton
    private lateinit var summaryText: TextView
    private lateinit var adapter: TeacherContactCandidateAdapter
    private lateinit var courseRepository: CourseRepository
    private lateinit var buddyRepository: StudyBuddyRepository
    private lateinit var llmSettingsRepository: LlmSettingsRepository
    private lateinit var discoveryService: TeacherContactDiscoveryService
    private var requestedCourseIds: List<Long> = emptyList()
    private var discoveryJob: Job? = null
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_teacher_contact_preview)

        rootView = findViewById(R.id.teacherContactPreviewRoot)
        courseRepository = CourseRepository(this)
        buddyRepository = StudyBuddyRepository(this)
        llmSettingsRepository = LlmSettingsRepository(this)
        discoveryService = TeacherContactDiscoveryService(llmSettingsRepository)
        requestedCourseIds = readCourseIds()

        setupToolbar()
        setupList()
        setupActions()
        if (savedInstanceState == null) discoverContacts()
        else showMessage(getString(R.string.teacher_contact_recreated), canRetry = true)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun finish() {
        discoveryJob?.cancel()
        super.finish()
    }

    override fun onDestroy() {
        discoveryJob?.cancel()
        super.onDestroy()
    }

    private fun setupToolbar() {
        val toolbar = findViewById<MaterialToolbar>(R.id.teacherContactPreviewToolbar)
        toolbar.title = getString(R.string.teacher_contact_preview_title)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    private fun setupList() {
        recyclerView = findViewById(R.id.teacherContactRecyclerView)
        loadingGroup = findViewById(R.id.teacherContactLoadingGroup)
        messageGroup = findViewById(R.id.teacherContactMessageGroup)
        messageText = findViewById(R.id.teacherContactMessageText)
        retryButton = findViewById(R.id.teacherContactRetryButton)
        confirmButton = findViewById(R.id.teacherContactConfirmButton)
        summaryText = findViewById(R.id.teacherContactSummaryText)
        adapter = TeacherContactCandidateAdapter(::refreshSummary)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter
    }

    private fun setupActions() {
        findViewById<MaterialButton>(R.id.teacherContactCancelButton).setOnClickListener { finish() }
        retryButton.setOnClickListener { discoverContacts() }
        confirmButton.setOnClickListener { saveSelectedContacts() }
    }

    private fun discoverContacts() {
        if (discoveryJob?.isActive == true) return
        val config = llmSettingsRepository.getConfig()
        if (!config.enabled || !config.teacherLookupEnabled) {
            showMessage(getString(R.string.teacher_contact_disabled), canRetry = false)
            return
        }
        showLoading()
        discoveryJob = lifecycleScope.launch {
            val requestContext = currentCoroutineContext()
            // Interrupt blocking I/O on cancellation; also check the owning job because
            // a synchronous HTTP client may catch an interruption and return a failure.
            val outcome = runInterruptible(Dispatchers.IO) {
                requestContext.ensureActive()
                val courses = requestedCourseIds.mapNotNull(courseRepository::getCourseById)
                val seeds = TeacherLookupLaunchPolicy.buildSeeds(
                    courses.map { TeacherLookupCourseInput(it.name, it.teacher) },
                    UserProfileRepository(applicationContext).getProfile()?.school
                )
                if (seeds.isEmpty()) {
                    return@runInterruptible DiscoveryOutcome.NoValidCourses
                }
                discoverAll(seeds, courses) { requestContext.ensureActive() }
            }
            when (outcome) {
                DiscoveryOutcome.NoValidCourses -> showMessage(
                    getString(R.string.teacher_contact_invalid_courses),
                    canRetry = false
                )
                DiscoveryOutcome.Empty -> showMessage(
                    getString(R.string.teacher_contact_empty),
                    canRetry = true
                )
                is DiscoveryOutcome.Failed -> showMessage(
                    getString(R.string.teacher_contact_error, outcome.message),
                    canRetry = true
                )
                is DiscoveryOutcome.Found -> showCandidates(outcome.items, outcome.warningCount)
            }
        }
    }

    private fun discoverAll(
        seeds: List<TeacherContactSearchInput>,
        courses: List<Course>,
        checkCancelled: () -> Unit
    ): DiscoveryOutcome {
        val items = mutableListOf<TeacherContactCandidateItem>()
        val failures = mutableListOf<TeacherContactResult.Failure>()
        var warningCount = 0
        seeds.forEach { seed ->
            checkCancelled()
            when (val result = discoveryService.discover(seed, checkCancelled)) {
                is TeacherContactResult.Failure -> {
                    failures += result
                    warningCount += result.warnings.size
                }
                is TeacherContactResult.Success -> {
                    warningCount += result.envelope.warnings.size
                    val evidenceByRef = result.envelope.evidence.associateBy(TeacherPublicEvidence::evidenceRef)
                    val courseNames = courses.filter { course ->
                        course.teacher.orEmpty().contains(seed.teacherName, ignoreCase = true)
                    }.map(Course::name).distinct()
                    items += result.envelope.candidates.map { candidate ->
                        candidate.toUiItem(evidenceByRef, courseNames)
                    }
                }
            }
        }
        checkCancelled()
        val distinctItems = items.distinctBy { item ->
            item.copy(evidence = emptyList(), courseNames = emptyList())
        }
        if (distinctItems.isNotEmpty()) return DiscoveryOutcome.Found(distinctItems, warningCount)
        if (failures.isEmpty() || failures.all { it.error == TeacherContactError.NO_RESULTS }) {
            return DiscoveryOutcome.Empty
        }
        return DiscoveryOutcome.Failed(failures.first().message)
    }

    private fun TeacherContactCandidate.toUiItem(
        evidenceByRef: Map<String, TeacherPublicEvidence>,
        courseNames: List<String>
    ): TeacherContactCandidateItem {
        val evidenceLines = evidenceRefs.mapNotNull(evidenceByRef::get).map { evidence ->
            listOf(evidence.title, evidence.snippet, evidence.url)
                .filter(String::isNotBlank)
                .joinToString(" — ")
        }
        return TeacherContactCandidateItem(
            name = teacherName,
            organization = organization,
            department = department,
            title = role,
            profileUrl = url,
            email = email,
            phone = phone,
            bio = bio,
            evidence = evidenceLines,
            courseNames = courseNames
        )
    }

    private fun showLoading() {
        adapter.submitList(emptyList())
        loadingGroup.visibility = View.VISIBLE
        messageGroup.visibility = View.GONE
        recyclerView.visibility = View.GONE
        confirmButton.isEnabled = false
        summaryText.text = getString(R.string.teacher_contact_loading)
    }

    private fun showMessage(message: String, canRetry: Boolean) {
        loadingGroup.visibility = View.GONE
        recyclerView.visibility = View.GONE
        messageGroup.visibility = View.VISIBLE
        messageText.text = message
        retryButton.visibility = if (canRetry) View.VISIBLE else View.GONE
        confirmButton.isEnabled = false
        summaryText.text = message
    }

    private fun showCandidates(items: List<TeacherContactCandidateItem>, warningCount: Int) {
        loadingGroup.visibility = View.GONE
        messageGroup.visibility = View.GONE
        recyclerView.visibility = View.VISIBLE
        adapter.submitList(items)
        refreshSummary()
        if (warningCount > 0) {
            Snackbar.make(
                rootView,
                getString(R.string.teacher_contact_warning_count, warningCount),
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private fun refreshSummary() {
        val selectedCount = adapter.selectedItems().size
        summaryText.text = getString(
            R.string.teacher_contact_summary,
            adapter.itemCount,
            selectedCount
        )
        confirmButton.isEnabled = !saving && adapter.itemCount > 0 && selectedCount > 0
    }

    private fun saveSelectedContacts() {
        if (saving) return
        val selected = adapter.selectedItems()
        if (selected.isEmpty()) {
            Snackbar.make(rootView, R.string.teacher_contact_none_selected, Snackbar.LENGTH_SHORT).show()
            return
        }
        confirmButton.isEnabled = false
        saving = true
        lifecycleScope.launch {
            val counts = withContext(Dispatchers.IO) {
                var added = 0
                var skipped = 0
                var failed = 0
                selected.forEach { item ->
                    try {
                        if (isDuplicate(item)) {
                            skipped += 1
                        } else {
                            val id = buddyRepository.addBuddy(item.toStudyBuddy())
                            if (id > 0L) added += 1 else failed += 1
                        }
                    } catch (_: Exception) {
                        failed += 1
                    }
                }
                SaveCounts(added, skipped, failed)
            }
            Toast.makeText(
                this@TeacherContactPreviewActivity,
                getString(
                    R.string.teacher_contact_saved_summary,
                    counts.added,
                    counts.skipped,
                    counts.failed
                ),
                Toast.LENGTH_LONG
            ).show()
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun isDuplicate(item: TeacherContactCandidateItem): Boolean {
        val candidate = item.toStudyBuddy()
        return buddyRepository.getAllBuddies().any { buddy ->
            TeacherContactDuplicatePolicy.matches(candidate, buddy)
        }
    }

    private fun TeacherContactCandidateItem.toStudyBuddy(): StudyBuddy {
        return StudyBuddy(
            nickname = name,
            school = organization,
            major = department,
            grade = title,
            bio = bio,
            url = profileUrl,
            email = email,
            phone = phone,
            source = StudyBuddy.SOURCE_AI_TEACHER,
            note = getString(R.string.teacher_contact_note, courseNames.joinToString("、"))
        )
    }

    @Suppress("DEPRECATION")
    private fun readCourseIds(): List<Long> {
        val primitiveIds = intent.getLongArrayExtra(EXTRA_COURSE_IDS)?.toList().orEmpty()
        val boxedIds = (intent.getSerializableExtra(EXTRA_COURSE_IDS) as? ArrayList<*>)
            ?.mapNotNull { it as? Long }
            .orEmpty()
        return (primitiveIds + boxedIds).filter { it > 0L }.distinct()
    }

    private sealed interface DiscoveryOutcome {
        data object NoValidCourses : DiscoveryOutcome
        data object Empty : DiscoveryOutcome
        data class Failed(val message: String) : DiscoveryOutcome
        data class Found(
            val items: List<TeacherContactCandidateItem>,
            val warningCount: Int
        ) : DiscoveryOutcome
    }

    private data class SaveCounts(val added: Int, val skipped: Int, val failed: Int)

    companion object {
        const val EXTRA_COURSE_IDS = "extra_course_ids"
    }
}
