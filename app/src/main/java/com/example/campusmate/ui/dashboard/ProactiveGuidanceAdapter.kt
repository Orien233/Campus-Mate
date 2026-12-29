package com.example.campusmate.ui.dashboard

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.campusmate.R
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceItem
import com.example.campusmate.domain.ai.proactive.ProactiveGuidanceKind
import com.google.android.material.button.MaterialButton

class ProactiveGuidanceAdapter(
    private val onActionClick: (ProactiveGuidanceItem) -> Unit
) : ListAdapter<ProactiveGuidanceItem, ProactiveGuidanceAdapter.GuidanceViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GuidanceViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_proactive_guidance, parent, false)
        return GuidanceViewHolder(view)
    }

    override fun onBindViewHolder(holder: GuidanceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class GuidanceViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val badgeText: TextView = itemView.findViewById(R.id.proactiveBadgeText)
        private val titleText: TextView = itemView.findViewById(R.id.proactiveTitleText)
        private val bodyText: TextView = itemView.findViewById(R.id.proactiveBodyText)
        private val actionButton: MaterialButton = itemView.findViewById(R.id.proactiveActionButton)

        fun bind(item: ProactiveGuidanceItem) {
            badgeText.text = item.badge
            badgeText.setTextColor(
                itemView.context.getColor(
                    when (item.kind) {
                        ProactiveGuidanceKind.DDL_URGENT -> R.color.error
                        ProactiveGuidanceKind.FLASHCARDS_DUE -> R.color.warning
                        else -> R.color.campus_primary
                    }
                )
            )
            titleText.text = item.title
            bodyText.text = item.body
            actionButton.text = item.actionLabel
            actionButton.setOnClickListener { onActionClick(item) }
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ProactiveGuidanceItem>() {
            override fun areItemsTheSame(oldItem: ProactiveGuidanceItem, newItem: ProactiveGuidanceItem): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: ProactiveGuidanceItem, newItem: ProactiveGuidanceItem): Boolean =
                oldItem == newItem
        }
    }
}
