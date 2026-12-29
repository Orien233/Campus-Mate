package com.example.campusmate.ui.buddy

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.campusmate.R
import com.google.android.material.card.MaterialCardView

/** Selectable teacher contact candidates shown before any local buddy is created. */
class TeacherContactCandidateAdapter(
    private val onSelectionChanged: () -> Unit
) : RecyclerView.Adapter<TeacherContactCandidateAdapter.CandidateViewHolder>() {
    private val items = mutableListOf<TeacherContactCandidateItem>()

    fun submitList(newItems: List<TeacherContactCandidateItem>) {
        val oldItems = items.toList()
        val updated = newItems.toList()
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldItems.size
            override fun getNewListSize(): Int = updated.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
                val old = oldItems[oldPos]
                val next = updated[newPos]
                return old.name == next.name && old.profileUrl == next.profileUrl && old.email == next.email
            }
            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldItems[oldPos] == updated[newPos]
        })
        items.clear()
        items.addAll(updated)
        diff.dispatchUpdatesTo(this)
    }

    fun selectedItems(): List<TeacherContactCandidateItem> = items.filter { it.selected }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CandidateViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_teacher_contact_candidate, parent, false)
        return CandidateViewHolder(view)
    }

    override fun onBindViewHolder(holder: CandidateViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class CandidateViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardView = itemView as MaterialCardView
        private val checkBox: CheckBox = itemView.findViewById(R.id.teacherContactCheckBox)
        private val nameText: TextView = itemView.findViewById(R.id.teacherContactNameText)
        private val organizationText: TextView = itemView.findViewById(R.id.teacherContactOrganizationText)
        private val urlText: TextView = itemView.findViewById(R.id.teacherContactUrlText)
        private val emailText: TextView = itemView.findViewById(R.id.teacherContactEmailText)
        private val phoneText: TextView = itemView.findViewById(R.id.teacherContactPhoneText)
        private val bioText: TextView = itemView.findViewById(R.id.teacherContactBioText)
        private val evidenceText: TextView = itemView.findViewById(R.id.teacherContactEvidenceText)

        fun bind(item: TeacherContactCandidateItem) {
            val context = itemView.context
            checkBox.setOnCheckedChangeListener(null)
            checkBox.isChecked = item.selected
            nameText.text = item.name
            organizationText.text = listOfNotNull(
                item.organization,
                item.department,
                item.title
            ).filter { it.isNotBlank() }.joinToString(" · ").ifBlank {
                context.getString(R.string.teacher_contact_value_unavailable)
            }
            bindOptional(urlText, R.string.teacher_contact_url_format, item.profileUrl)
            bindOptional(emailText, R.string.teacher_contact_email_format, item.email)
            bindOptional(phoneText, R.string.teacher_contact_phone_format, item.phone)
            bioText.text = item.bio.orEmpty()
            bioText.visibility = if (item.bio.isNullOrBlank()) View.GONE else View.VISIBLE
            evidenceText.text = context.getString(
                R.string.teacher_contact_evidence_format,
                item.evidence.filter { it.isNotBlank() }.joinToString("\n") { "• $it" }
                    .ifBlank { context.getString(R.string.teacher_contact_value_unavailable) }
            )
            applySelectedState(item.selected)

            checkBox.setOnCheckedChangeListener { _, checked ->
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    items[position].selected = checked
                    applySelectedState(checked)
                    onSelectionChanged()
                }
            }
            itemView.setOnClickListener { checkBox.isChecked = !checkBox.isChecked }
        }

        private fun bindOptional(view: TextView, formatRes: Int, value: String?) {
            val normalized = value?.trim().orEmpty()
            view.visibility = if (normalized.isBlank()) View.GONE else View.VISIBLE
            if (normalized.isNotBlank()) {
                view.text = itemView.context.getString(formatRes, normalized)
            }
        }

        private fun applySelectedState(selected: Boolean) {
            cardView.setCardBackgroundColor(
                itemView.context.getColor(
                    if (selected) R.color.campus_primary_light else R.color.campus_surface
                )
            )
            val alpha = if (selected) 1.0f else 0.72f
            nameText.alpha = alpha
            organizationText.alpha = alpha
            urlText.alpha = alpha
            emailText.alpha = alpha
            phoneText.alpha = alpha
            bioText.alpha = alpha
            evidenceText.alpha = alpha
        }
    }
}

/** UI-only representation kept independent from the teacher lookup implementation. */
data class TeacherContactCandidateItem(
    val name: String,
    val organization: String? = null,
    val department: String? = null,
    val title: String? = null,
    val profileUrl: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val bio: String? = null,
    val evidence: List<String> = emptyList(),
    val courseNames: List<String> = emptyList(),
    var selected: Boolean = true
)
