package com.example.campusmate.ui.study

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.campusmate.R
import com.example.campusmate.domain.ai.study.CourseStudyChatTurn
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

class CourseStudyChatAdapter(
    private val onFollowUpClick: (String) -> Unit
) : ListAdapter<CourseStudyChatTurn, CourseStudyChatAdapter.TurnViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TurnViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_study_chat_turn, parent, false)
        return TurnViewHolder(view)
    }

    override fun onBindViewHolder(holder: TurnViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TurnViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val card: MaterialCardView = itemView.findViewById(R.id.chatTurnCard)
        private val roleText: TextView = itemView.findViewById(R.id.chatTurnRoleText)
        private val bodyText: TextView = itemView.findViewById(R.id.chatTurnBodyText)
        private val citationsText: TextView = itemView.findViewById(R.id.chatTurnCitationsText)
        private val checkBox: View = itemView.findViewById(R.id.chatTurnCheckBox)
        private val checkQuestionText: TextView = itemView.findViewById(R.id.chatTurnCheckQuestionText)
        private val followUpGroup: ChipGroup = itemView.findViewById(R.id.chatTurnFollowUpGroup)

        fun bind(turn: CourseStudyChatTurn) {
            val context = itemView.context
            roleText.text = context.getString(
                if (turn.isUser) R.string.study_chat_role_user else R.string.study_chat_role_ai
            )
            card.setCardBackgroundColor(
                context.getColor(
                    if (turn.isUser) R.color.campus_primary_light else R.color.campus_surface
                )
            )
            bodyText.text = turn.text

            if (!turn.isUser && turn.citations.isNotEmpty()) {
                citationsText.visibility = View.VISIBLE
                citationsText.text = context.getString(
                    R.string.study_tutor_citations,
                    turn.citations.joinToString(" · ")
                )
            } else {
                citationsText.visibility = View.GONE
            }

            if (!turn.isUser && !turn.checkQuestion.isNullOrBlank()) {
                checkBox.visibility = View.VISIBLE
                checkQuestionText.text = turn.checkQuestion
            } else {
                checkBox.visibility = View.GONE
            }

            followUpGroup.removeAllViews()
            if (!turn.isUser && turn.followUpSuggestions.isNotEmpty()) {
                followUpGroup.visibility = View.VISIBLE
                turn.followUpSuggestions.forEach { suggestion ->
                    val chip = Chip(context).apply {
                        text = suggestion
                        isCheckable = false
                        setOnClickListener { onFollowUpClick(suggestion) }
                    }
                    followUpGroup.addView(chip)
                }
            } else {
                followUpGroup.visibility = View.GONE
            }
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<CourseStudyChatTurn>() {
            override fun areItemsTheSame(oldItem: CourseStudyChatTurn, newItem: CourseStudyChatTurn): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: CourseStudyChatTurn, newItem: CourseStudyChatTurn): Boolean =
                oldItem == newItem
        }
    }
}
