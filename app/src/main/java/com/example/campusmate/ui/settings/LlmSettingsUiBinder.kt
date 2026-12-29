package com.example.campusmate.ui.settings

import android.view.View
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.campusmate.R
import com.example.campusmate.data.model.llm.LlmAuthHeaderType
import com.example.campusmate.data.model.llm.LlmMultimodalCapability
import com.example.campusmate.data.model.llm.LlmProviderConfig
import com.example.campusmate.data.model.llm.LlmProviderType
import com.example.campusmate.data.repository.LlmSettingsRepository
import com.example.campusmate.domain.llm.LlmClientFactory
import com.example.campusmate.domain.llm.LlmGenerateResult
import com.example.campusmate.domain.llm.LlmHttpUtils
import com.example.campusmate.domain.llm.LlmProviderPresets
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class LlmSettingsUiBinder(
    private val fragment: Fragment,
    private val rootView: View,
    private val showMessage: (String) -> Unit
) {
    private val repository = LlmSettingsRepository(fragment.requireContext())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private lateinit var enabledSwitch: SwitchMaterial
    private lateinit var scheduleParseSwitch: SwitchMaterial
    private lateinit var taskParseSwitch: SwitchMaterial
    private lateinit var planGenerateSwitch: SwitchMaterial
    private lateinit var dashboardAdviceSwitch: SwitchMaterial
    private lateinit var fileAnalysisSwitch: SwitchMaterial
    private lateinit var teacherLookupSwitch: SwitchMaterial
    private lateinit var baseUrlInputLayout: TextInputLayout
    private lateinit var baseUrlInput: TextInputEditText
    private lateinit var modelInputLayout: TextInputLayout
    private lateinit var modelInput: MaterialAutoCompleteTextView
    private lateinit var multimodalCapabilityInputLayout: TextInputLayout
    private lateinit var multimodalCapabilityInput: MaterialAutoCompleteTextView
    private lateinit var apiKeyInput: TextInputEditText
    private lateinit var apiKeyStatusText: TextView
    private lateinit var temperatureInputLayout: TextInputLayout
    private lateinit var temperatureInput: TextInputEditText
    private lateinit var timeoutInputLayout: TextInputLayout
    private lateinit var timeoutInput: TextInputEditText
    private lateinit var maxTokensInputLayout: TextInputLayout
    private lateinit var maxTokensInput: TextInputEditText
    private lateinit var presetNotesText: TextView
    private lateinit var saveButton: MaterialButton
    private lateinit var testButton: MaterialButton
    private lateinit var clearKeyButton: MaterialButton
    private lateinit var restorePresetButton: MaterialButton
    private lateinit var advancedToggleButton: MaterialButton
    private lateinit var advancedSettingsContainer: View

    private var advancedExpanded: Boolean = false
    private var capabilityModel: String = ""

    fun bind() {
        bindViews()
        setupModelDropdown()
        setupMultimodalCapabilityDropdown()
        bindCurrentSettings()
        setupActions()
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    private fun bindViews() {
        enabledSwitch = rootView.findViewById(R.id.llmEnabledSwitch)
        scheduleParseSwitch = rootView.findViewById(R.id.llmScheduleParseSwitch)
        taskParseSwitch = rootView.findViewById(R.id.llmTaskParseSwitch)
        planGenerateSwitch = rootView.findViewById(R.id.llmPlanGenerateSwitch)
        dashboardAdviceSwitch = rootView.findViewById(R.id.llmDashboardAdviceSwitch)
        fileAnalysisSwitch = rootView.findViewById(R.id.llmFileAnalysisSwitch)
        teacherLookupSwitch = rootView.findViewById(R.id.llmTeacherLookupSwitch)
        baseUrlInputLayout = rootView.findViewById(R.id.llmBaseUrlInputLayout)
        baseUrlInput = rootView.findViewById(R.id.llmBaseUrlInput)
        modelInputLayout = rootView.findViewById(R.id.llmModelInputLayout)
        modelInput = rootView.findViewById(R.id.llmModelInput)
        multimodalCapabilityInputLayout = rootView.findViewById(R.id.llmMultimodalCapabilityInputLayout)
        multimodalCapabilityInput = rootView.findViewById(R.id.llmMultimodalCapabilityInput)
        apiKeyInput = rootView.findViewById(R.id.llmApiKeyInput)
        apiKeyStatusText = rootView.findViewById(R.id.llmApiKeyStatusText)
        temperatureInputLayout = rootView.findViewById(R.id.llmTemperatureInputLayout)
        temperatureInput = rootView.findViewById(R.id.llmTemperatureInput)
        timeoutInputLayout = rootView.findViewById(R.id.llmTimeoutInputLayout)
        timeoutInput = rootView.findViewById(R.id.llmTimeoutInput)
        maxTokensInputLayout = rootView.findViewById(R.id.llmMaxTokensInputLayout)
        maxTokensInput = rootView.findViewById(R.id.llmMaxTokensInput)
        presetNotesText = rootView.findViewById(R.id.llmPresetNotesText)
        saveButton = rootView.findViewById(R.id.llmSaveButton)
        testButton = rootView.findViewById(R.id.llmTestButton)
        clearKeyButton = rootView.findViewById(R.id.llmClearKeyButton)
        restorePresetButton = rootView.findViewById(R.id.llmRestorePresetButton)
        advancedToggleButton = rootView.findViewById(R.id.llmAdvancedToggleButton)
        advancedSettingsContainer = rootView.findViewById(R.id.llmAdvancedSettingsContainer)
    }

    private fun setupModelDropdown() {
        modelInput.setAdapter(
            ArrayAdapter(
                fragment.requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                LlmProviderPresets.models.map { it.id }
            )
        )
        modelInput.setOnItemClickListener { _, _, position, _ ->
            val spec = LlmProviderPresets.models[position]
            modelInput.setText(spec.id, false)
            syncCapabilityForModel(spec.id, resetCustomToTextOnly = true)
        }
    }

    private fun setupMultimodalCapabilityDropdown() {
        multimodalCapabilityInput.setAdapter(
            ArrayAdapter(
                fragment.requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                multimodalCapabilityOptions().map { it.first }
            )
        )
        multimodalCapabilityInput.setOnClickListener {
            if (multimodalCapabilityInput.isEnabled) {
                multimodalCapabilityInput.showDropDown()
            }
        }
        multimodalCapabilityInput.setOnItemClickListener { _, _, _, _ ->
            capabilityModel = modelInput.text?.toString()?.trim().orEmpty()
        }
    }

    private fun bindCurrentSettings() {
        val config = repository.getConfig()
        enabledSwitch.isChecked = config.enabled
        scheduleParseSwitch.isChecked = config.scheduleParseEnabled
        taskParseSwitch.isChecked = config.taskParseEnabled
        planGenerateSwitch.isChecked = config.planGenerateEnabled
        dashboardAdviceSwitch.isChecked = config.dashboardAdviceEnabled
        fileAnalysisSwitch.isChecked = config.fileAnalysisEnabled
        teacherLookupSwitch.isChecked = config.teacherLookupEnabled
        baseUrlInput.setText(config.baseUrl)
        modelInput.setText(config.model, false)
        capabilityModel = config.model.trim()
        syncCapabilityForModel(
            modelId = config.model,
            resetCustomToTextOnly = false,
            fallbackCustomCapability = config.multimodalCapability
        )
        temperatureInput.setText(String.format(java.util.Locale.US, "%.2f", config.temperature).trimEnd('0').trimEnd('.'))
        timeoutInput.setText(String.format(java.util.Locale.getDefault(), "%d", config.timeoutMillis))
        maxTokensInput.setText(String.format(java.util.Locale.getDefault(), "%d", config.maxOutputTokens))
        bindApiKeyStatus()
    }

    private fun setupActions() {
        teacherLookupSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                MaterialAlertDialogBuilder(fragment.requireContext())
                    .setTitle(R.string.teacher_lookup_consent_title)
                    .setMessage(R.string.teacher_lookup_consent_message)
                    .setNegativeButton(android.R.string.cancel) { _, _ -> teacherLookupSwitch.isChecked = false }
                    .setPositiveButton(R.string.teacher_lookup_consent_allow, null)
                    .setOnCancelListener { teacherLookupSwitch.isChecked = false }
                    .show()
            }
        }
        apiKeyInput.setOnFocusChangeListener { _, hasFocus ->
            val value = apiKeyInput.text?.toString().orEmpty()
            if (hasFocus && LlmSettingsRepository.hasMaskedShape(value)) {
                apiKeyInput.setText("")
            } else if (!hasFocus && value.isBlank() && repository.hasApiKey()) {
                apiKeyInput.setText(repository.getMaskedApiKey())
            }
        }
        modelInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val currentModel = modelInput.text?.toString()?.trim().orEmpty()
                val modelChanged = !currentModel.equals(capabilityModel, ignoreCase = true)
                syncCapabilityForModel(
                    modelId = currentModel,
                    resetCustomToTextOnly = modelChanged,
                    fallbackCustomCapability = resolveMultimodalCapability()
                )
            }
        }
        saveButton.setOnClickListener { saveSettings() }
        testButton.setOnClickListener { testConnection() }
        clearKeyButton.setOnClickListener {
            repository.clearApiKey()
            apiKeyInput.setText("")
            bindApiKeyStatus()
            showMessage(fragment.getString(R.string.settings_llm_api_key_cleared))
        }
        restorePresetButton.setOnClickListener {
            restoreDeepSeekDefaults()
            showMessage(
                fragment.getString(
                    R.string.settings_llm_preset_restored,
                    LlmProviderPresets.DISPLAY_NAME_DEEPSEEK
                )
            )
        }
        advancedToggleButton.setOnClickListener {
            advancedExpanded = !advancedExpanded
            advancedSettingsContainer.visibility = if (advancedExpanded) View.VISIBLE else View.GONE
            advancedToggleButton.text = fragment.getString(
                if (advancedExpanded) {
                    R.string.settings_llm_advanced_hide
                } else {
                    R.string.settings_llm_advanced_toggle
                }
            )
        }
    }

    private fun restoreDeepSeekDefaults() {
        val preset = LlmProviderPresets.deepSeek
        baseUrlInput.setText(preset.baseUrl)
        modelInput.setText(preset.defaultModel, false)
        syncCapabilityForModel(preset.defaultModel, resetCustomToTextOnly = true)
        clearInputErrors()
    }

    private fun syncCapabilityForModel(
        modelId: String,
        resetCustomToTextOnly: Boolean,
        fallbackCustomCapability: LlmMultimodalCapability = LlmMultimodalCapability.TEXT_ONLY
    ) {
        val trimmed = modelId.trim()
        capabilityModel = trimmed
        val spec = LlmProviderPresets.findModel(trimmed)
        if (spec != null) {
            multimodalCapabilityInput.setText(multimodalCapabilityLabel(spec.capability), false)
            multimodalCapabilityInput.isEnabled = false
            multimodalCapabilityInputLayout.isEnabled = false
            multimodalCapabilityInputLayout.helperText = spec.summary
            presetNotesText.text = fragment.getString(
                R.string.settings_llm_deepseek_notes,
                spec.id,
                spec.summary
            )
        } else {
            val capability = if (resetCustomToTextOnly) {
                LlmMultimodalCapability.TEXT_ONLY
            } else {
                fallbackCustomCapability
            }
            multimodalCapabilityInput.setText(multimodalCapabilityLabel(capability), false)
            multimodalCapabilityInput.isEnabled = true
            multimodalCapabilityInputLayout.isEnabled = true
            multimodalCapabilityInputLayout.helperText =
                fragment.getString(R.string.settings_llm_multimodal_capability_help)
            presetNotesText.text = LlmProviderPresets.deepSeek.notes
        }
    }

    private fun saveSettings() {
        val config = readConfigFromInputs(requireEndpoint = false) ?: return
        repository.saveConfig(config)
        currentTypedApiKey()?.let(repository::saveApiKey)
        bindApiKeyStatus()
        showMessage(fragment.getString(R.string.settings_llm_saved))
    }

    private fun testConnection() {
        val config = readConfigFromInputs(requireEndpoint = true) ?: return
        val apiKey = currentTypedApiKey() ?: repository.getApiKey()
        if (apiKey.isNullOrBlank()) {
            showMessage(fragment.getString(R.string.settings_llm_api_key_required))
            return
        }

        testButton.isEnabled = false
        testButton.text = fragment.getString(R.string.settings_llm_testing)
        executor.execute {
            val result = LlmClientFactory.create(config).testConnection(config, apiKey)
            rootView.post {
                if (!fragment.isAdded) return@post
                testButton.isEnabled = true
                testButton.text = fragment.getString(R.string.settings_llm_test_connection)
                when (result) {
                    is LlmGenerateResult.Success -> showMessage(
                        fragment.getString(
                            R.string.settings_llm_test_success,
                            result.providerName,
                            result.model
                        )
                    )
                    is LlmGenerateResult.Failure -> showMessage(result.message)
                }
            }
        }
    }

    private fun readConfigFromInputs(requireEndpoint: Boolean): LlmProviderConfig? {
        clearInputErrors()
        val baseUrl = baseUrlInput.text?.toString()?.trim().orEmpty()
        val model = modelInput.text?.toString()?.trim().orEmpty()

        if (requireEndpoint && baseUrl.isBlank()) {
            baseUrlInputLayout.error = fragment.getString(R.string.settings_llm_base_url_required)
            return null
        }
        if (baseUrl.isNotBlank()) {
            LlmHttpUtils.validateHttpsEndpoint(baseUrl)?.let { error ->
                baseUrlInputLayout.error = error
                return null
            }
        }
        if (requireEndpoint && model.isBlank()) {
            modelInputLayout.error = fragment.getString(R.string.settings_llm_model_required)
            return null
        }

        val temperature = readFloat(temperatureInput, temperatureInputLayout, 0f, 2f) ?: return null
        val timeoutMillis = readInt(timeoutInput, timeoutInputLayout, 1_000, 120_000) ?: return null
        val maxTokens = readInt(maxTokensInput, maxTokensInputLayout, 1, 32_768) ?: return null
        val normalizedModel = model.ifBlank { LlmProviderPresets.DEFAULT_MODEL }
        val normalizedBaseUrl = baseUrl.ifBlank { LlmProviderPresets.DEFAULT_BASE_URL }

        return LlmProviderConfig(
            enabled = enabledSwitch.isChecked,
            scheduleParseEnabled = scheduleParseSwitch.isChecked,
            taskParseEnabled = taskParseSwitch.isChecked,
            planGenerateEnabled = planGenerateSwitch.isChecked,
            dashboardAdviceEnabled = dashboardAdviceSwitch.isChecked,
            fileAnalysisEnabled = fileAnalysisSwitch.isChecked,
            teacherLookupEnabled = teacherLookupSwitch.isChecked,
            multimodalCapability = LlmProviderPresets.resolveCapability(
                normalizedModel,
                resolveMultimodalCapability()
            ),
            providerPresetId = LlmProviderPresets.ID_DEEPSEEK,
            providerType = LlmProviderType.OPENAI_COMPATIBLE,
            displayName = LlmProviderPresets.DISPLAY_NAME_DEEPSEEK,
            baseUrl = normalizedBaseUrl,
            model = normalizedModel,
            authHeaderType = LlmAuthHeaderType.BEARER_AUTHORIZATION,
            temperature = temperature,
            timeoutMillis = timeoutMillis,
            maxOutputTokens = maxTokens
        )
    }

    private fun readFloat(
        input: TextInputEditText,
        layout: TextInputLayout,
        min: Float,
        max: Float
    ): Float? {
        val value = input.text?.toString()?.trim()?.toFloatOrNull()
        if (value == null || value !in min..max) {
            layout.error = fragment.getString(R.string.settings_llm_number_invalid)
            return null
        }
        return value
    }

    private fun readInt(
        input: TextInputEditText,
        layout: TextInputLayout,
        min: Int,
        max: Int
    ): Int? {
        val value = input.text?.toString()?.trim()?.toIntOrNull()
        if (value == null || value !in min..max) {
            layout.error = fragment.getString(R.string.settings_llm_number_invalid)
            return null
        }
        return value
    }

    private fun currentTypedApiKey(): String? {
        val value = apiKeyInput.text?.toString()?.trim().orEmpty()
        if (value.isBlank() || LlmSettingsRepository.hasMaskedShape(value)) return null
        return value
    }

    private fun bindApiKeyStatus() {
        val masked = repository.getMaskedApiKey()
        if (masked.isBlank()) {
            apiKeyInput.setText("")
            apiKeyStatusText.text = fragment.getString(R.string.settings_llm_api_key_not_saved)
        } else {
            apiKeyInput.setText(masked)
            apiKeyStatusText.text = fragment.getString(R.string.settings_llm_api_key_saved, masked)
        }
    }

    private fun multimodalCapabilityOptions(): List<Pair<String, LlmMultimodalCapability>> {
        return listOf(
            fragment.getString(R.string.settings_llm_multimodal_text_only) to
                LlmMultimodalCapability.TEXT_ONLY,
            fragment.getString(R.string.settings_llm_multimodal_images) to
                LlmMultimodalCapability.IMAGE_INPUT
        )
    }

    private fun multimodalCapabilityLabel(capability: LlmMultimodalCapability): String {
        return multimodalCapabilityOptions().first { it.second == capability }.first
    }

    private fun resolveMultimodalCapability(): LlmMultimodalCapability {
        val label = multimodalCapabilityInput.text?.toString().orEmpty()
        return multimodalCapabilityOptions()
            .firstOrNull { it.first == label }
            ?.second
            ?: LlmMultimodalCapability.TEXT_ONLY
    }

    private fun clearInputErrors() {
        baseUrlInputLayout.error = null
        modelInputLayout.error = null
        temperatureInputLayout.error = null
        timeoutInputLayout.error = null
        maxTokensInputLayout.error = null
    }
}
