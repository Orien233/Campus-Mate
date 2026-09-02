package com.example.campusmate.ui.profile

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.campusmate.R
import com.example.campusmate.data.model.UserProfile
import com.example.campusmate.data.repository.UserProfileRepository
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Generates a QR bitmap from the public profile JSON. */
class StudyCardActivity : AppCompatActivity() {
    private lateinit var repository: UserProfileRepository
    private lateinit var rootView: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_study_card)
        repository = UserProfileRepository(this)
        rootView = findViewById(R.id.studyCardRoot)

        setupToolbar()
        bindQrCard()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun setupToolbar() {
        val toolbar = findViewById<MaterialToolbar>(R.id.studyCardToolbar)
        toolbar.title = getString(R.string.profile_card_title)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    private fun bindQrCard() {
        lifecycleScope.launch {
            val payload = withContext(Dispatchers.IO) {
                val profile = repository.getProfile() ?: return@withContext null
                val json = runCatching { repository.buildPublicProfileJson() }.getOrNull()
                    ?: return@withContext null
                profile to json
            }
            if (payload == null) {
                Snackbar.make(rootView, R.string.profile_qr_generate_failed, Snackbar.LENGTH_SHORT).show()
                finish()
                return@launch
            }
            val (profile, json) = payload
            val qrBitmap = withContext(Dispatchers.Default) { createQrBitmap(json) }
            findViewById<TextView>(R.id.studyCardNameText).text = profile.nickname
            findViewById<TextView>(R.id.studyCardSchoolText).text =
                ProfileUiFormatter.schoolLine(profile.school, profile.major, profile.grade)
            findViewById<TextView>(R.id.publicScopeText).text = publicScope(profile)
            findViewById<TextView>(R.id.publicJsonText).text = prettyJson(json)
            findViewById<ImageView>(R.id.qrImageView).setImageBitmap(qrBitmap)
        }
    }

    private fun publicScope(profile: UserProfile): String {
        return buildString {
            append(getString(R.string.profile_public_scope_body))
            append("\n\n")
            append(listOf(
                ProfileUiFormatter.field(this@StudyCardActivity, R.string.profile_nickname, profile.nickname),
                ProfileUiFormatter.field(this@StudyCardActivity, R.string.profile_school, profile.school),
                ProfileUiFormatter.field(this@StudyCardActivity, R.string.profile_major, profile.major),
                ProfileUiFormatter.field(this@StudyCardActivity, R.string.profile_grade, profile.grade),
                ProfileUiFormatter.field(this@StudyCardActivity, R.string.profile_url, profile.url),
                ProfileUiFormatter.field(this@StudyCardActivity, R.string.profile_email,
                    if (profile.showEmail) profile.email else getString(R.string.profile_public_contact_hidden)),
                ProfileUiFormatter.field(this@StudyCardActivity, R.string.profile_phone,
                    if (profile.showPhone) profile.phone else getString(R.string.profile_public_contact_hidden))
            ).joinToString("\n"))
        }
    }

    private fun prettyJson(json: String): String {
        return runCatching { JSONObject(json).toString(2) }.getOrDefault(json)
    }

    private fun createQrBitmap(content: String): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1
        )
        val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE, hints)
        val pixels = IntArray(QR_SIZE * QR_SIZE)
        for (y in 0 until QR_SIZE) {
            for (x in 0 until QR_SIZE) {
                pixels[y * QR_SIZE + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(QR_SIZE, QR_SIZE, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, QR_SIZE, 0, 0, QR_SIZE, QR_SIZE)
        }
    }

    companion object {
        private const val QR_SIZE = 800
    }
}
