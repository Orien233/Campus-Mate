package com.example.campusmate.ui.buddy

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.campusmate.R
import com.example.campusmate.data.model.StudyBuddy
import com.example.campusmate.data.repository.StudyBuddyRepository
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Read-only detail screen for a saved study buddy. */
class BuddyDetailActivity : AppCompatActivity() {
    private lateinit var repository: StudyBuddyRepository
    private lateinit var rootView: View
    private var buddyId: Long = 0L
    private var currentBuddy: StudyBuddy? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_buddy_detail)
        repository = StudyBuddyRepository(this)
        rootView = findViewById(R.id.buddyDetailRoot)
        buddyId = intent.getLongExtra(EXTRA_BUDDY_ID, 0L)

        setupToolbar()
        findViewById<MaterialButton>(R.id.deleteBuddyButton).setOnClickListener {
            currentBuddy?.let { confirmDelete(it) }
        }
    }

    override fun onResume() {
        super.onResume()
        loadBuddy()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun setupToolbar() {
        val toolbar = findViewById<MaterialToolbar>(R.id.buddyDetailToolbar)
        toolbar.title = getString(R.string.buddy_detail_title)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    private fun loadBuddy() {
        lifecycleScope.launch {
            val buddy = withContext(Dispatchers.IO) { repository.getBuddyById(buddyId) }
            if (buddy == null) {
                Snackbar.make(rootView, R.string.buddy_not_found, Snackbar.LENGTH_SHORT).show()
                finish()
                return@launch
            }
            currentBuddy = buddy
            bindBuddy(buddy)
        }
    }

    private fun bindBuddy(buddy: StudyBuddy) {
        findViewById<TextView>(R.id.buddyDetailNameText).text = buddy.nickname
        findViewById<TextView>(R.id.buddyDetailSchoolText).text =
            BuddyUiFormatter.schoolLine(buddy.school, buddy.major, buddy.grade)
        findViewById<TextView>(R.id.buddyDetailBioText).text = BuddyUiFormatter.optional(buddy.bio)
        findViewById<TextView>(R.id.buddyDetailUrlText).text =
            BuddyUiFormatter.field(this, R.string.profile_url, buddy.url)
        findViewById<TextView>(R.id.buddyDetailEmailText).text =
            BuddyUiFormatter.field(this, R.string.profile_email, buddy.email)
        findViewById<TextView>(R.id.buddyDetailPhoneText).text =
            BuddyUiFormatter.field(this, R.string.profile_phone, buddy.phone)
        val source = getString(R.string.buddy_added_from, BuddyUiFormatter.sourceLabel(this, buddy.source))
        findViewById<TextView>(R.id.buddyDetailSourceText).text =
            getString(R.string.buddy_source_and_added_at, source, BuddyUiFormatter.addedAtLabel(this, buddy.addedAt))
    }

    private fun confirmDelete(buddy: StudyBuddy) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.buddy_delete_title)
            .setMessage(getString(R.string.buddy_delete_message, buddy.nickname))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                lifecycleScope.launch {
                    if (withContext(Dispatchers.IO) { repository.deleteBuddy(buddy.id) }) {
                        Snackbar.make(rootView, R.string.buddy_delete_success, Snackbar.LENGTH_SHORT).show()
                        finish()
                    } else {
                        Snackbar.make(rootView, R.string.buddy_delete_failed, Snackbar.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    companion object {
        const val EXTRA_BUDDY_ID = "extra_buddy_id"
    }
}
