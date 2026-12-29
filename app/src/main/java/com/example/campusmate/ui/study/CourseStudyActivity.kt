package com.example.campusmate.ui.study

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.campusmate.R
import com.example.campusmate.data.model.AiMemory
import com.example.campusmate.data.model.AiMemoryDraft
import com.example.campusmate.data.model.Course
import com.example.campusmate.data.model.CourseMaterial
import com.example.campusmate.data.model.StudyFlashcard
import com.example.campusmate.data.model.StudyRecord
import com.example.campusmate.data.model.StudyTask
import com.example.campusmate.data.repository.AiMemoryRepository
import com.example.campusmate.data.repository.CourseMaterialRepository
import com.example.campusmate.data.repository.CourseRepository
import com.example.campusmate.data.repository.LlmSettingsRepository
import com.example.campusmate.data.repository.SettingsRepository
import com.example.campusmate.data.repository.StudyFlashcardRepository
import com.example.campusmate.data.repository.StudyRecordRepository
import com.example.campusmate.data.repository.TaskRepository
import com.example.campusmate.domain.ai.context.AiContextPurpose
import com.example.campusmate.domain.ai.memory.AiMemoryRetriever
import com.example.campusmate.domain.ai.study.CourseFlashcardDraft
import com.example.campusmate.domain.ai.study.CourseQuizQuestion
import com.example.campusmate.domain.ai.study.CourseStudyChatTurn
import com.example.campusmate.domain.ai.study.CourseStudyContext
import com.example.campusmate.domain.ai.study.CourseStudyResult
import com.example.campusmate.domain.ai.study.CourseStudyService
import com.example.campusmate.domain.ai.study.FlashcardRating
import com.example.campusmate.domain.ai.study.FlashcardReviewScheduler
import com.example.campusmate.domain.ai.study.TutorMode
import com.example.campusmate.domain.llm.DeepSeekFilePolicy
import com.example.campusmate.domain.llm.DeepSeekFilePurpose
import com.example.campusmate.domain.llm.DeepSeekFileUploadResult
import com.example.campusmate.domain.llm.DeepSeekFilesClient
import com.example.campusmate.ui.task.TaskEditActivity
import com.example.campusmate.util.DateTimeUtils
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Interactive AI study companion bound to a single course and its DeepSeek-uploaded materials. */
class CourseStudyActivity : AppCompatActivity() {
    private lateinit var courseRepository: CourseRepository
    private lateinit var materialRepository: CourseMaterialRepository
    private lateinit var flashcardRepository: StudyFlashcardRepository
    private lateinit var taskRepository: TaskRepository
    private lateinit var memoryRepository: AiMemoryRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var llmSettingsRepository: LlmSettingsRepository
    private lateinit var studyRecordRepository: StudyRecordRepository
    private lateinit var filesClient: DeepSeekFilesClient
    private lateinit var studyService: CourseStudyService

    private lateinit var rootView: View
    private lateinit var toolbar: MaterialToolbar
    private lateinit var uploadProgress: ProgressBar
    private lateinit var uploadMaterialButton: MaterialButton
    private lateinit var materialsEmptyText: TextView
    private lateinit var materialChipScroll: View
    private lateinit var materialChipGroup: ChipGroup
    private lateinit var modeTabs: TabLayout

    // Tutor views
    private lateinit var tutorContainer: View
    private lateinit var tutorModeGroup: ChipGroup
    private lateinit var starterPromptsGroup: ChipGroup
    private lateinit var chatRecyclerView: RecyclerView
    private lateinit var chatAdapter: CourseStudyChatAdapter
    private lateinit var chatInput: TextInputEditText
    private lateinit var tutorProgress: ProgressBar
    private lateinit var chatSendButton: MaterialButton

    // Quiz views
    private lateinit var quizContainer: View
    private lateinit var quizTopicInput: TextInputEditText
    private lateinit var generateQuizButton: MaterialButton
    private lateinit var quizProgress: ProgressBar
    private lateinit var quizCard: View
    private lateinit var quizMetaText: TextView
    private lateinit var quizQuestionText: TextView
    private lateinit var quizOptionButtons: List<MaterialButton>
    private lateinit var quizFeedbackContainer: View
    private lateinit var quizResultText: TextView
    private lateinit var quizExplanationText: TextView
    private lateinit var quizSaveWeakMemoryButton: MaterialButton
    private lateinit var quizCreateReviewTaskButton: MaterialButton
    private lateinit var quizNextButton: MaterialButton

    // Flashcard views
    private lateinit var flashcardContainer: View
    private lateinit var flashcardStatsText: TextView
    private lateinit var generateFlashcardsButton: MaterialButton
    private lateinit var flashcardProgress: ProgressBar
    private lateinit var flashcardEmptyText: TextView
    private lateinit var flashcardReviewCard: MaterialCardView
    private lateinit var flashcardSideLabel: TextView
    private lateinit var flashcardContentText: TextView
    private lateinit var flashcardFlipHintText: TextView
    private lateinit var flashcardRatingRow: View

    private var courseId: Long = 0L
    private var currentCourse: Course? = null
    private var materials: List<CourseMaterial> = emptyList()
    private val selectedMaterialIds = linkedSetOf<Long>()

    private val chatTurns = mutableListOf<CourseStudyChatTurn>()
    private var nextTurnId = 1L
    private var tutorBusy = false

    private var quizQuestions: List<CourseQuizQuestion> = emptyList()
    private var quizIndex = 0
    private var quizCorrectCount = 0
    private var quizAnsweredCurrent = false
    private var quizBusy = false

    private var allFlashcards: List<StudyFlashcard> = emptyList()
    private var dueFlashcards: List<StudyFlashcard> = emptyList()
    private var showingFlashcardBack = false
    private var flashcardSessionStartMs = 0L
    private var flashcardReviewedCount = 0
    private var flashcardBusy = false

    private val materialPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(::confirmAndUploadMaterial)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_course_study)
        courseId = intent.getLongExtra(EXTRA_COURSE_ID, 0L)
        if (courseId <= 0L) {
            finish()
            return
        }
        initDependencies()
        bindViews()
        setupTabs()
        setupTutor()
        setupQuiz()
        setupFlashcards()
        loadInitialData()

        val initialTab = intent.getIntExtra(EXTRA_INITIAL_TAB, TAB_TUTOR).coerceIn(TAB_TUTOR, TAB_FLASHCARDS)
        modeTabs.getTabAt(initialTab)?.select()
        showTab(initialTab)
    }

    override fun onStop() {
        recordFlashcardStudyIfNeeded()
        super.onStop()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun initDependencies() {
        courseRepository = CourseRepository(this)
        materialRepository = CourseMaterialRepository(this)
        flashcardRepository = StudyFlashcardRepository(this)
        taskRepository = TaskRepository(this)
        memoryRepository = AiMemoryRepository(this)
        settingsRepository = SettingsRepository(this)
        llmSettingsRepository = LlmSettingsRepository(this)
        studyRecordRepository = StudyRecordRepository(this)
        filesClient = DeepSeekFilesClient()
        studyService = CourseStudyService(llmSettingsRepository)
    }

    private fun bindViews() {
        rootView = findViewById(R.id.courseStudyRoot)
        toolbar = findViewById(R.id.courseStudyToolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        uploadProgress = findViewById(R.id.studyUploadProgress)
        uploadMaterialButton = findViewById(R.id.uploadMaterialButton)
        materialsEmptyText = findViewById(R.id.studyMaterialsEmptyText)
        materialChipScroll = findViewById(R.id.studyMaterialChipScroll)
        materialChipGroup = findViewById(R.id.studyMaterialChipGroup)
        modeTabs = findViewById(R.id.studyModeTabs)

        tutorContainer = findViewById(R.id.studyTutorContainer)
        tutorModeGroup = findViewById(R.id.studyTutorModeGroup)
        starterPromptsGroup = findViewById(R.id.studyStarterPromptsGroup)
        chatRecyclerView = findViewById(R.id.studyChatRecyclerView)
        chatInput = findViewById(R.id.studyChatInput)
        tutorProgress = findViewById(R.id.studyTutorProgress)
        chatSendButton = findViewById(R.id.studyChatSendButton)

        quizContainer = findViewById(R.id.studyQuizContainer)
        quizTopicInput = findViewById(R.id.studyQuizTopicInput)
        generateQuizButton = findViewById(R.id.generateQuizButton)
        quizProgress = findViewById(R.id.studyQuizProgress)
        quizCard = findViewById(R.id.studyQuizCard)
        quizMetaText = findViewById(R.id.studyQuizMetaText)
        quizQuestionText = findViewById(R.id.studyQuizQuestionText)
        quizOptionButtons = listOf(
            findViewById(R.id.quizOption0Button),
            findViewById(R.id.quizOption1Button),
            findViewById(R.id.quizOption2Button),
            findViewById(R.id.quizOption3Button)
        )
        quizFeedbackContainer = findViewById(R.id.studyQuizFeedbackContainer)
        quizResultText = findViewById(R.id.studyQuizResultText)
        quizExplanationText = findViewById(R.id.studyQuizExplanationText)
        quizSaveWeakMemoryButton = findViewById(R.id.quizSaveWeakMemoryButton)
        quizCreateReviewTaskButton = findViewById(R.id.quizCreateReviewTaskButton)
        quizNextButton = findViewById(R.id.quizNextButton)

        flashcardContainer = findViewById(R.id.studyFlashcardContainer)
        flashcardStatsText = findViewById(R.id.flashcardStatsText)
        generateFlashcardsButton = findViewById(R.id.generateFlashcardsButton)
        flashcardProgress = findViewById(R.id.studyFlashcardProgress)
        flashcardEmptyText = findViewById(R.id.flashcardEmptyText)
        flashcardReviewCard = findViewById(R.id.flashcardReviewCard)
        flashcardSideLabel = findViewById(R.id.flashcardSideLabel)
        flashcardContentText = findViewById(R.id.flashcardContentText)
        flashcardFlipHintText = findViewById(R.id.flashcardFlipHintText)
        flashcardRatingRow = findViewById(R.id.flashcardRatingRow)

        uploadMaterialButton.setOnClickListener {
            val config = llmSettingsRepository.getConfig()
            if (!config.enabled || !llmSettingsRepository.hasApiKey()) {
                showMessage(getString(R.string.study_ai_not_ready))
                return@setOnClickListener
            }
            materialPicker.launch(arrayOf("*/*"))
        }
    }

    private fun setupTabs() {
        modeTabs.addTab(modeTabs.newTab().setText(R.string.study_tab_tutor))
        modeTabs.addTab(modeTabs.newTab().setText(R.string.study_tab_quiz))
        modeTabs.addTab(modeTabs.newTab().setText(R.string.study_tab_flashcards))
        modeTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = showTab(tab.position)
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    private fun showTab(position: Int) {
        tutorContainer.visibility = if (position == TAB_TUTOR) View.VISIBLE else View.GONE
        quizContainer.visibility = if (position == TAB_QUIZ) View.VISIBLE else View.GONE
        flashcardContainer.visibility = if (position == TAB_FLASHCARDS) View.VISIBLE else View.GONE
    }

    private fun setupTutor() {
        chatAdapter = CourseStudyChatAdapter { suggestion ->
            sendTutorQuestion(suggestion)
        }
        chatRecyclerView.layoutManager = LinearLayoutManager(this)
        chatRecyclerView.adapter = chatAdapter

        val starters = listOf(
            getString(R.string.study_starter_outline),
            getString(R.string.study_starter_hard_points),
            getString(R.string.study_starter_exam_tips)
        )
        starters.forEach { prompt ->
            val chip = Chip(this).apply {
                text = prompt
                isCheckable = false
                setOnClickListener { sendTutorQuestion(prompt) }
            }
            starterPromptsGroup.addView(chip)
        }

        chatSendButton.setOnClickListener {
            val text = chatInput.text?.toString()?.trim().orEmpty()
            if (text.isBlank()) {
                showMessage(getString(R.string.study_tutor_input_required))
            } else {
                chatInput.setText("")
                sendTutorQuestion(text)
            }
        }
        findViewById<MaterialButton>(R.id.clearTutorChatButton).setOnClickListener {
            chatTurns.clear()
            chatAdapter.submitList(emptyList())
            starterPromptsGroup.visibility = View.VISIBLE
        }
    }

    private fun setupQuiz() {
        generateQuizButton.setOnClickListener { generateQuiz() }
        quizOptionButtons.forEachIndexed { index, button ->
            button.setOnClickListener { answerQuizOption(index) }
        }
        quizNextButton.setOnClickListener {
            if (quizIndex + 1 < quizQuestions.size) {
                quizIndex += 1
                bindCurrentQuizQuestion()
            } else {
                showMessage(
                    getString(R.string.study_quiz_completed_summary, quizCorrectCount, quizQuestions.size)
                )
            }
        }
        quizSaveWeakMemoryButton.setOnClickListener { saveCurrentQuizTopicAsMemory() }
        quizCreateReviewTaskButton.setOnClickListener { openReviewTaskForCurrentQuiz() }
    }

    private fun setupFlashcards() {
        generateFlashcardsButton.setOnClickListener { generateFlashcardsFromAi() }
        flashcardReviewCard.setOnClickListener {
            if (dueFlashcards.isEmpty()) return@setOnClickListener
            showingFlashcardBack = !showingFlashcardBack
            bindCurrentFlashcard()
        }
        findViewById<MaterialButton>(R.id.rateAgainButton).setOnClickListener { rateCurrentFlashcard(FlashcardRating.AGAIN) }
        findViewById<MaterialButton>(R.id.rateHardButton).setOnClickListener { rateCurrentFlashcard(FlashcardRating.HARD) }
        findViewById<MaterialButton>(R.id.rateGoodButton).setOnClickListener { rateCurrentFlashcard(FlashcardRating.GOOD) }
        findViewById<MaterialButton>(R.id.rateEasyButton).setOnClickListener { rateCurrentFlashcard(FlashcardRating.EASY) }
    }

    private fun loadInitialData() {
        lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                val course = courseRepository.getCourseById(courseId)
                val loadedMaterials = materialRepository.getMaterialsByCourse(courseId)
                val cards = flashcardRepository.getFlashcardsByCourse(courseId)
                Triple(course, loadedMaterials, cards)
            }
            val course = data.first
            if (course == null) {
                finish()
                return@launch
            }
            currentCourse = course
            toolbar.title = getString(R.string.study_space_title, course.name)
            materials = data.second
            if (selectedMaterialIds.isEmpty()) {
                materials.take(MAX_DEFAULT_SELECTED_MATERIALS).forEach { selectedMaterialIds.add(it.id) }
            }
            bindMaterials()
            updateFlashcardData(data.third)
        }
    }

    private fun bindMaterials() {
        materialChipGroup.removeAllViews()
        if (materials.isEmpty()) {
            materialsEmptyText.visibility = View.VISIBLE
            materialChipScroll.visibility = View.GONE
            return
        }
        materialsEmptyText.visibility = View.GONE
        materialChipScroll.visibility = View.VISIBLE
        materials.forEach { material ->
            val chip = Chip(this).apply {
                text = material.title
                isCheckable = true
                isChecked = material.id in selectedMaterialIds
                isCloseIconVisible = true
                setOnCheckedChangeListener { _, checked ->
                    if (checked) {
                        if (selectedMaterialIds.size >= MAX_SELECTED_MATERIALS) {
                            isChecked = false
                            showMessage(getString(R.string.study_material_limit_reached))
                        } else {
                            selectedMaterialIds.add(material.id)
                        }
                    } else {
                        selectedMaterialIds.remove(material.id)
                    }
                }
                setOnCloseIconClickListener { confirmDeleteMaterial(material) }
            }
            materialChipGroup.addView(chip)
        }
    }

    private fun confirmAndUploadMaterial(uri: Uri) {
        lifecycleScope.launch {
            val meta = withContext(Dispatchers.IO) { inspectUri(uri) }
            if (meta == null) {
                showMessage(getString(R.string.ai_file_error_read_failed))
                return@launch
            }
            if (!DeepSeekFilePolicy.isSupported(meta.mimeType, meta.displayName)) {
                showMessage(getString(R.string.study_material_unsupported))
                return@launch
            }
            if (meta.sizeBytes != null && meta.sizeBytes > DeepSeekFilePolicy.MAX_UPLOAD_BYTES) {
                showMessage(getString(R.string.study_material_too_large))
                return@launch
            }
            val purposes = DeepSeekFilePolicy.allowedPurposes(meta.mimeType, meta.displayName)
            val labels = purposes.map { purposeLabel(it) }.toTypedArray()
            var chosenIndex = 0
            MaterialAlertDialogBuilder(this@CourseStudyActivity)
                .setTitle(R.string.study_upload_confirm_title)
                .setSingleChoiceItems(labels, 0) { _, which -> chosenIndex = which }
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.study_upload_confirm_action) { _, _ ->
                    uploadMaterialToDeepSeek(uri, meta, purposes[chosenIndex])
                }
                .show()
        }
    }

    private fun uploadMaterialToDeepSeek(
        uri: Uri,
        meta: SelectedMaterialMeta,
        purpose: DeepSeekFilePurpose
    ) {
        uploadMaterialButton.isEnabled = false
        uploadProgress.visibility = View.VISIBLE
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val config = llmSettingsRepository.getConfig()
                val apiKey = llmSettingsRepository.getApiKey()
                    ?: return@withContext DeepSeekFileUploadResult.Failure(getString(R.string.study_ai_not_ready))
                val bytes = readBoundedBytes(uri, DeepSeekFilePolicy.MAX_UPLOAD_BYTES)
                    ?: return@withContext DeepSeekFileUploadResult.Failure(getString(R.string.ai_file_error_read_failed))
                val result = filesClient.uploadFile(
                    bytes = bytes,
                    filename = meta.displayName,
                    mimeType = meta.mimeType,
                    purpose = purpose,
                    config = config,
                    apiKey = apiKey
                )
                if (result is DeepSeekFileUploadResult.Success) {
                    val savedId = materialRepository.addMaterial(
                        CourseMaterial(
                            courseId = courseId,
                            title = result.filename,
                            mimeType = meta.mimeType,
                            fileSizeBytes = result.bytes,
                            deepSeekFileId = result.fileId,
                            parsePurpose = result.purpose.apiValue
                        )
                    )
                    if (savedId > 0L) {
                        selectedMaterialIds.add(savedId)
                    }
                }
                result
            }
            uploadMaterialButton.isEnabled = true
            uploadProgress.visibility = View.GONE
            when (outcome) {
                is DeepSeekFileUploadResult.Success -> {
                    showMessage(getString(R.string.study_upload_success, outcome.filename))
                    refreshMaterials()
                }
                is DeepSeekFileUploadResult.Failure -> showMessage(outcome.message)
            }
        }
    }

    private fun confirmDeleteMaterial(material: CourseMaterial) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.study_material_delete_title)
            .setMessage(getString(R.string.study_material_delete_message, material.title))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        materialRepository.deleteMaterial(material.id)
                        val config = llmSettingsRepository.getConfig()
                        val key = llmSettingsRepository.getApiKey()
                        if (!key.isNullOrBlank()) {
                            filesClient.deleteFile(material.deepSeekFileId, config, key)
                        }
                    }
                    selectedMaterialIds.remove(material.id)
                    refreshMaterials()
                    showMessage(getString(R.string.study_material_deleted))
                }
            }
            .show()
    }

    private fun refreshMaterials() {
        lifecycleScope.launch {
            materials = withContext(Dispatchers.IO) { materialRepository.getMaterialsByCourse(courseId) }
            val validIds = materials.map { it.id }.toSet()
            selectedMaterialIds.retainAll(validIds)
            bindMaterials()
        }
    }

    private fun sendTutorQuestion(question: String) {
        if (tutorBusy) return
        val course = currentCourse ?: return
        tutorBusy = true
        chatSendButton.isEnabled = false
        tutorProgress.visibility = View.VISIBLE
        starterPromptsGroup.visibility = View.GONE

        val historyBefore = chatTurns.map { it.toLlmMessage() }
        chatTurns.add(CourseStudyChatTurn(id = nextTurnId++, isUser = true, text = question))
        chatAdapter.submitList(chatTurns.toList())
        chatRecyclerView.scrollToPosition(chatTurns.lastIndex)

        val mode = if (tutorModeGroup.checkedChipId == R.id.chipModeDirect) {
            TutorMode.DIRECT
        } else {
            TutorMode.SOCRATIC
        }

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val context = buildStudyContext(course, question)
                studyService.askTutor(context, mode, question, historyBefore)
            }
            tutorBusy = false
            chatSendButton.isEnabled = true
            tutorProgress.visibility = View.GONE
            when (result) {
                is CourseStudyResult.Success -> {
                    val reply = result.data
                    chatTurns.add(
                        CourseStudyChatTurn(
                            id = nextTurnId++,
                            isUser = false,
                            text = reply.answer,
                            checkQuestion = reply.checkQuestion,
                            followUpSuggestions = reply.followUpSuggestions,
                            citations = reply.citations
                        )
                    )
                    chatAdapter.submitList(chatTurns.toList())
                    chatRecyclerView.scrollToPosition(chatTurns.lastIndex)
                }
                is CourseStudyResult.Failure -> showMessage(result.message)
            }
        }
    }

    private fun generateQuiz() {
        if (quizBusy) return
        val course = currentCourse ?: return
        quizBusy = true
        generateQuizButton.isEnabled = false
        quizProgress.visibility = View.VISIBLE
        val focusTopic = quizTopicInput.text?.toString()?.trim().orEmpty()

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val context = buildStudyContext(course, focusTopic)
                studyService.generateQuiz(context, focusTopic.ifBlank { null }, count = 4)
            }
            quizBusy = false
            generateQuizButton.isEnabled = true
            quizProgress.visibility = View.GONE
            when (result) {
                is CourseStudyResult.Success -> {
                    quizQuestions = result.data
                    quizIndex = 0
                    quizCorrectCount = 0
                    quizCard.visibility = View.VISIBLE
                    bindCurrentQuizQuestion()
                }
                is CourseStudyResult.Failure -> showMessage(result.message)
            }
        }
    }

    private fun bindCurrentQuizQuestion() {
        val q = quizQuestions.getOrNull(quizIndex) ?: return
        quizAnsweredCurrent = false
        quizMetaText.text = getString(
            R.string.study_quiz_meta_format,
            quizIndex + 1,
            quizQuestions.size,
            q.topic,
            quizCorrectCount
        )
        quizQuestionText.text = q.question
        val prefixes = listOf("A", "B", "C", "D")
        quizOptionButtons.forEachIndexed { idx, btn ->
            btn.isEnabled = true
            btn.text = getString(R.string.study_quiz_option_format, prefixes[idx], q.options[idx])
            btn.setStrokeColorResource(R.color.campus_outline)
        }
        quizFeedbackContainer.visibility = View.GONE
    }

    private fun answerQuizOption(selectedIndex: Int) {
        if (quizAnsweredCurrent) return
        val q = quizQuestions.getOrNull(quizIndex) ?: return
        quizAnsweredCurrent = true
        val isCorrect = selectedIndex == q.correctIndex
        if (isCorrect) quizCorrectCount += 1

        quizOptionButtons.forEachIndexed { idx, btn ->
            btn.isEnabled = false
            when {
                idx == q.correctIndex -> btn.setStrokeColorResource(R.color.success)
                idx == selectedIndex && !isCorrect -> btn.setStrokeColorResource(R.color.error)
            }
        }
        quizFeedbackContainer.visibility = View.VISIBLE
        quizResultText.text = getString(
            if (isCorrect) R.string.study_quiz_correct else R.string.study_quiz_wrong
        )
        quizResultText.setTextColor(getColor(if (isCorrect) R.color.success else R.color.error))
        quizExplanationText.text = q.explanation
        quizNextButton.setText(
            if (quizIndex + 1 < quizQuestions.size) R.string.study_quiz_next else R.string.study_quiz_finish
        )
    }

    private fun saveCurrentQuizTopicAsMemory() {
        val course = currentCourse ?: return
        val q = quizQuestions.getOrNull(quizIndex) ?: return
        val content = getString(R.string.study_quiz_memory_template, course.name, q.topic)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.study_quiz_save_memory_confirm_title)
            .setMessage(content)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save) { _, _ ->
                lifecycleScope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            memoryRepository.addUserMemory(
                                AiMemoryDraft(
                                    category = AiMemory.CATEGORY_GOAL,
                                    content = content
                                )
                            ) > 0L
                        }.getOrDefault(false)
                    }
                    showMessage(
                        getString(
                            if (saved) R.string.study_quiz_memory_saved else R.string.study_quiz_memory_failed
                        )
                    )
                }
            }
            .show()
    }

    private fun openReviewTaskForCurrentQuiz() {
        val course = currentCourse ?: return
        val q = quizQuestions.getOrNull(quizIndex) ?: return
        val intent = Intent(this, TaskEditActivity::class.java)
            .putExtra(TaskEditActivity.EXTRA_PREFILL_TITLE, getString(R.string.study_quiz_task_title, course.name, q.topic))
            .putExtra(TaskEditActivity.EXTRA_PREFILL_DESCRIPTION, q.explanation)
            .putExtra(TaskEditActivity.EXTRA_PREFILL_COURSE_ID, course.id)
            .putExtra(TaskEditActivity.EXTRA_TASK_TYPE, StudyTask.TYPE_REVIEW)
            .putExtra(TaskEditActivity.EXTRA_PREFILL_PRIORITY, StudyTask.PRIORITY_HIGH)
        startActivity(intent)
    }

    private fun generateFlashcardsFromAi() {
        if (flashcardBusy) return
        val course = currentCourse ?: return
        flashcardBusy = true
        generateFlashcardsButton.isEnabled = false
        flashcardProgress.visibility = View.VISIBLE

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val context = buildStudyContext(course, "")
                studyService.generateFlashcards(context, count = 6)
            }
            flashcardBusy = false
            generateFlashcardsButton.isEnabled = true
            flashcardProgress.visibility = View.GONE
            when (result) {
                is CourseStudyResult.Success -> showFlashcardConfirmDialog(result.data)
                is CourseStudyResult.Failure -> showMessage(result.message)
            }
        }
    }

    private fun showFlashcardConfirmDialog(drafts: List<CourseFlashcardDraft>) {
        val labels = drafts.map { "${it.front}\n→ ${it.back}" }.toTypedArray()
        val checked = BooleanArray(drafts.size) { true }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.study_flashcard_confirm_title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.study_flashcard_confirm_save) { _, _ ->
                val selected = drafts.filterIndexed { index, _ -> checked[index] }
                if (selected.isEmpty()) return@setPositiveButton
                val materialId = selectedMaterialIds.firstOrNull()
                lifecycleScope.launch {
                    val inserted = withContext(Dispatchers.IO) {
                        val now = DateTimeUtils.nowMillis()
                        flashcardRepository.addFlashcards(
                            selected.map {
                                StudyFlashcard(
                                    courseId = courseId,
                                    materialId = materialId,
                                    front = it.front,
                                    back = it.back,
                                    nextReviewAt = now,
                                    createdAt = now
                                )
                            }
                        )
                    }
                    val refreshed = withContext(Dispatchers.IO) {
                        flashcardRepository.getFlashcardsByCourse(courseId)
                    }
                    updateFlashcardData(refreshed)
                    showMessage(getString(R.string.study_flashcard_saved_count, inserted))
                }
            }
            .show()
    }

    private fun updateFlashcardData(cards: List<StudyFlashcard>) {
        allFlashcards = cards
        val now = DateTimeUtils.nowMillis()
        dueFlashcards = cards.filter { it.nextReviewAt <= now }
        showingFlashcardBack = false
        flashcardStatsText.text = getString(
            R.string.study_flashcard_stats,
            allFlashcards.size,
            dueFlashcards.size
        )
        if (dueFlashcards.isEmpty()) {
            flashcardReviewCard.visibility = View.GONE
            flashcardRatingRow.visibility = View.GONE
            flashcardEmptyText.visibility = View.VISIBLE
            flashcardEmptyText.setText(
                if (allFlashcards.isEmpty()) R.string.study_flashcard_empty else R.string.study_flashcard_all_done
            )
            recordFlashcardStudyIfNeeded()
        } else {
            if (flashcardSessionStartMs == 0L) flashcardSessionStartMs = now
            flashcardEmptyText.visibility = View.GONE
            flashcardReviewCard.visibility = View.VISIBLE
            bindCurrentFlashcard()
        }
    }

    private fun bindCurrentFlashcard() {
        val card = dueFlashcards.firstOrNull() ?: return
        flashcardSideLabel.setText(
            if (showingFlashcardBack) R.string.study_flashcard_back_label else R.string.study_flashcard_front_label
        )
        flashcardContentText.text = if (showingFlashcardBack) card.back else card.front
        flashcardFlipHintText.visibility = if (showingFlashcardBack) View.GONE else View.VISIBLE
        flashcardRatingRow.visibility = if (showingFlashcardBack) View.VISIBLE else View.GONE
    }

    private fun rateCurrentFlashcard(rating: FlashcardRating) {
        val current = dueFlashcards.firstOrNull() ?: return
        val now = DateTimeUtils.nowMillis()
        val updated = FlashcardReviewScheduler.review(current, rating, now)
        flashcardReviewedCount += 1
        lifecycleScope.launch {
            val cards = withContext(Dispatchers.IO) {
                flashcardRepository.updateReviewState(updated)
                flashcardRepository.getFlashcardsByCourse(courseId)
            }
            updateFlashcardData(cards)
        }
    }

    private fun recordFlashcardStudyIfNeeded() {
        val course = currentCourse ?: return
        if (flashcardReviewedCount <= 0 || flashcardSessionStartMs <= 0L) return
        val start = flashcardSessionStartMs
        val end = DateTimeUtils.nowMillis()
        val reviewed = flashcardReviewedCount
        flashcardSessionStartMs = 0L
        flashcardReviewedCount = 0
        val durationSec = ((end - start) / 1000L).toInt().coerceAtLeast(60)
        lifecycleScope.launch(Dispatchers.IO) {
            studyRecordRepository.addStudyRecord(
                StudyRecord(
                    courseId = course.id,
                    title = getString(R.string.study_flashcard_record_title, course.name),
                    durationSec = durationSec,
                    recordDate = DateTimeUtils.todayDate(),
                    startAt = start,
                    endAt = end,
                    source = StudyRecord.SOURCE_MANUAL,
                    note = getString(R.string.study_flashcard_record_note, reviewed)
                )
            )
        }
    }

    private fun buildStudyContext(course: Course, query: String): CourseStudyContext {
        val activeMaterials = materials.filter { it.id in selectedMaterialIds }
        val tasks = taskRepository.getAllTasks()
            .filter { it.courseId == course.id && it.status == StudyTask.STATUS_TODO && !it.isDeleted }
            .map { it.title }
        val now = DateTimeUtils.nowMillis()
        val memories = if (settingsRepository.isAiMemoryEnabled()) {
            AiMemoryRetriever.retrieve(
                candidates = memoryRepository.getActiveMemories(now),
                purpose = AiContextPurpose.PLAN_DAY,
                queryTerms = listOf(course.name, query) + tasks,
                nowMillis = now,
                limit = 4
            ).map { it.content }
        } else {
            emptyList()
        }
        return CourseStudyContext(
            courseId = course.id,
            courseName = course.name,
            selectedMaterialTitles = activeMaterials.map { it.title },
            selectedFileIds = activeMaterials.map { it.deepSeekFileId },
            upcomingTaskTitles = tasks,
            memoryHints = memories
        )
    }

    private fun inspectUri(uri: Uri): SelectedMaterialMeta? {
        return runCatching {
            var name = ""
            var size: Long? = null
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx)?.trim().orEmpty()
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                    }
                }
            val mime = contentResolver.getType(uri)?.trim().orEmpty().ifBlank { "application/octet-stream" }
            SelectedMaterialMeta(
                displayName = name.ifBlank { "course-material" },
                mimeType = mime,
                sizeBytes = size
            )
        }.getOrNull()
    }

    private fun readBoundedBytes(uri: Uri, maxBytes: Int): ByteArray? {
        return runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) return null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    private fun purposeLabel(purpose: DeepSeekFilePurpose): String = getString(
        when (purpose) {
            DeepSeekFilePurpose.RICH_LAYOUT_RECOGNITION -> R.string.study_purpose_rich_layout
            DeepSeekFilePurpose.TEXT_RECOGNITION -> R.string.study_purpose_text_only
            DeepSeekFilePurpose.USER_DATA -> R.string.study_purpose_user_data
        }
    )

    private fun showMessage(message: String) {
        Snackbar.make(rootView, message, Snackbar.LENGTH_LONG).show()
    }

    private data class SelectedMaterialMeta(
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long?
    )

    companion object {
        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val TAB_TUTOR = 0
        const val TAB_QUIZ = 1
        const val TAB_FLASHCARDS = 2
        private const val MAX_DEFAULT_SELECTED_MATERIALS = 2
        private const val MAX_SELECTED_MATERIALS = 5

        fun intentFor(context: Context, courseId: Long, initialTab: Int = TAB_TUTOR): Intent {
            return Intent(context, CourseStudyActivity::class.java)
                .putExtra(EXTRA_COURSE_ID, courseId)
                .putExtra(EXTRA_INITIAL_TAB, initialTab)
        }
    }
}
