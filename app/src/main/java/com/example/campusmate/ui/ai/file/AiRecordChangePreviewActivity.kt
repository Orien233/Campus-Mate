package com.example.campusmate.ui.ai.file

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.campusmate.R
import com.example.campusmate.domain.ai.command.AiRecordChangeApplier
import com.example.campusmate.domain.ai.command.AiRecordCommandEnvelope
import com.example.campusmate.domain.ai.command.AiRecordOperation
import com.example.campusmate.domain.ai.command.RepositoryAiRecordChangeGateway
import com.example.campusmate.domain.calendar.CalendarEventPayload
import com.example.campusmate.domain.calendar.CalendarExportIntentFactory
import com.example.campusmate.ui.buddy.TeacherContactLookupLauncher
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiRecordChangePreviewActivity : AppCompatActivity() {
    private lateinit var root: View
    private lateinit var adapter: AiRecordChangeAdapter
    private lateinit var applyButton: MaterialButton
    private var envelope: AiRecordCommandEnvelope? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_record_change_preview)
        root = findViewById(R.id.recordChangePreviewRoot)
        findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.recordChangePreviewToolbar)
            .setNavigationOnClickListener { finish() }
        adapter = AiRecordChangeAdapter(::refreshSummary)
        findViewById<RecyclerView>(R.id.recordChangeRecycler).apply {
            layoutManager = LinearLayoutManager(this@AiRecordChangePreviewActivity)
            adapter = this@AiRecordChangePreviewActivity.adapter
        }
        applyButton = findViewById(R.id.recordChangeApplyButton)
        applyButton.setOnClickListener { confirmSelection() }
        loadEnvelope()
    }

    @Suppress("DEPRECATION")
    private fun loadEnvelope() {
        envelope = intent.getSerializableExtra(EXTRA_ENVELOPE) as? AiRecordCommandEnvelope
        val value = envelope
        if (value == null || value.changes.isEmpty()) {
            Toast.makeText(this, R.string.ai_record_preview_missing, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        adapter.submit(value.changes)
        findViewById<TextView>(R.id.recordChangeProvenance).text = getString(
            R.string.ai_file_provenance, value.providerName, value.model, value.promptTag
        )
        findViewById<TextView>(R.id.recordChangeWarnings).apply {
            visibility = if (value.warnings.isEmpty()) View.GONE else View.VISIBLE
            text = value.warnings.joinToString("\n") { "• $it" }
        }
        refreshSummary()
    }

    private fun refreshSummary() {
        val total = envelope?.changes?.size ?: 0
        val selected = adapter.selectedChanges().size
        findViewById<TextView>(R.id.recordChangeSummary).text =
            getString(R.string.ai_record_preview_summary, total, selected)
        applyButton.isEnabled = selected > 0
    }

    private fun confirmSelection() {
        val selected = adapter.selectedChanges()
        if (selected.isEmpty()) {
            Snackbar.make(root, R.string.ai_record_none_selected, Snackbar.LENGTH_SHORT).show()
            return
        }
        val deletes = selected.filter { it.operation == AiRecordOperation.DELETE }
        if (deletes.isEmpty()) {
            applySelected(selected)
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ai_record_delete_confirm_title)
            .setMessage(
                deletes.joinToString("\n") {
                    getString(R.string.ai_record_delete_confirm_line, it.displayName)
                }
            )
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.ai_record_delete_confirm_action) { _, _ -> applySelected(selected) }
            .show()
    }

    private fun applySelected(selected: List<com.example.campusmate.domain.ai.command.AiRecordChange>) {
        applyButton.isEnabled = false
        lifecycleScope.launch {
            val report = withContext(Dispatchers.IO) {
                AiRecordChangeApplier(RepositoryAiRecordChangeGateway(applicationContext)).apply(selected)
            }
            val message = buildString {
                append(getString(R.string.ai_record_apply_success, report.successCount))
                if (report.failures.isNotEmpty()) {
                    append("\n")
                    append(getString(R.string.ai_record_apply_failed, report.failures.size))
                    report.failures.take(8).forEach { append("\n• ${it.displayName}：${it.reason}") }
                }
            }
            val failedIds = report.failures.map { it.changeId }.toSet()
            val succeededChanges = selected.filter { it.changeId !in failedIds }
            val calendarEvents = CalendarExportIntentFactory.fromAppliedChanges(succeededChanges)

            val dialogBuilder = MaterialAlertDialogBuilder(this@AiRecordChangePreviewActivity)
                .setTitle(R.string.ai_record_apply_report_title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    setResult(RESULT_OK)
                    TeacherContactLookupLauncher.launchIfEnabled(
                        this@AiRecordChangePreviewActivity, report.createdCourseIds
                    )
                    finish()
                }
                .setCancelable(false)

            if (calendarEvents.isNotEmpty()) {
                dialogBuilder.setNeutralButton(R.string.calendar_export_action) { _, _ ->
                    setResult(RESULT_OK)
                    openCalendarExportChooser(calendarEvents, report.createdCourseIds)
                }
            }
            dialogBuilder.show()
        }
    }

    private fun openCalendarExportChooser(
        events: List<CalendarEventPayload>,
        createdCourseIds: List<Long>
    ) {
        if (events.size == 1) {
            launchCalendarEvent(events.first())
            TeacherContactLookupLauncher.launchIfEnabled(this, createdCourseIds)
            finish()
            return
        }
        val labels = events.map { it.title }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.calendar_export_pick_title)
            .setItems(labels) { _, which ->
                launchCalendarEvent(events[which])
                TeacherContactLookupLauncher.launchIfEnabled(this, createdCourseIds)
                finish()
            }
            .setNegativeButton(R.string.action_close) { _, _ ->
                TeacherContactLookupLauncher.launchIfEnabled(this, createdCourseIds)
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun launchCalendarEvent(payload: CalendarEventPayload) {
        try {
            startActivity(CalendarExportIntentFactory.buildInsertIntent(payload))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.calendar_export_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val EXTRA_ENVELOPE = "extra_ai_record_command_envelope"

        fun intentFor(context: Context, envelope: AiRecordCommandEnvelope): Intent =
            Intent(context, AiRecordChangePreviewActivity::class.java)
                .putExtra(EXTRA_ENVELOPE, envelope)
    }
}
