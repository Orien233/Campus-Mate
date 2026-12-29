package com.example.campusmate.ui.buddy

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.campusmate.R
import com.example.campusmate.data.model.StudyBuddy

/** RecyclerView adapter for saved contacts. */
class BuddyAdapter(
    private val onBuddyClick: (StudyBuddy) -> Unit
) : ListAdapter<StudyBuddy, BuddyAdapter.BuddyViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BuddyViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_buddy, parent, false)
        return BuddyViewHolder(view)
    }

    override fun onBindViewHolder(holder: BuddyViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class BuddyViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val nameText: TextView = itemView.findViewById(R.id.buddyNameText)
        private val schoolText: TextView = itemView.findViewById(R.id.buddySchoolText)
        private val metaText: TextView = itemView.findViewById(R.id.buddyMetaText)

        fun bind(buddy: StudyBuddy) {
            nameText.text = buddy.nickname
            schoolText.text = BuddyUiFormatter.schoolLine(buddy.school, buddy.major, buddy.grade)
            metaText.text = itemView.context.getString(
                R.string.buddy_added_from,
                BuddyUiFormatter.sourceLabel(itemView.context, buddy.source)
            )
            itemView.setOnClickListener { onBuddyClick(buddy) }
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<StudyBuddy>() {
            override fun areItemsTheSame(oldItem: StudyBuddy, newItem: StudyBuddy): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: StudyBuddy, newItem: StudyBuddy): Boolean =
                oldItem == newItem
        }
    }
}
