package org.fossify.voicerecorder.adapters

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getFormattedDuration
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.databinding.ItemLeadBinding
import org.fossify.voicerecorder.helpers.LeadsHelper
import org.fossify.voicerecorder.helpers.NO_LEAD_ID
import org.fossify.voicerecorder.models.Events
import org.fossify.voicerecorder.models.Lead
import org.greenrobot.eventbus.EventBus

class LeadsAdapter(
    private val context: Context,
    private val onRecordClick: (Lead) -> Unit,
    private val onSendClick: (Lead) -> Unit,
    private val onPlayClick: (Lead) -> Unit
) : RecyclerView.Adapter<LeadsAdapter.LeadViewHolder>() {
    private companion object {
        const val SEND_BUTTON_DISABLED_ALPHA = 0.4f
    }

    private val leads = ArrayList<Lead>()
    private var activeLeadId = NO_LEAD_ID
    private var recordingLeadId = NO_LEAD_ID
    private var playingLeadId = NO_LEAD_ID

    @SuppressLint("NotifyDataSetChanged")
    fun updateItems(newItems: List<Lead>) {
        leads.clear()
        leads.addAll(newItems)
        activeLeadId = LeadsHelper.getActiveLead(context)?.id ?: NO_LEAD_ID
        notifyDataSetChanged()
    }

    fun setRecordingLeadId(leadId: Long) {
        if (recordingLeadId == leadId) {
            return
        }
        recordingLeadId = leadId
        notifyItemRangeChanged(0, leads.size)
    }

    fun setPlayingLeadId(leadId: Long) {
        if (playingLeadId == leadId) {
            return
        }
        playingLeadId = leadId
        notifyItemRangeChanged(0, leads.size)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LeadViewHolder {
        val binding = ItemLeadBinding.inflate(LayoutInflater.from(context), parent, false)
        return LeadViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LeadViewHolder, position: Int) {
        holder.bind(leads[position])
    }

    override fun getItemCount() = leads.size

    inner class LeadViewHolder(private val binding: ItemLeadBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(lead: Lead) {
            bindSelection(lead)
            bindActions(lead)
            bindRecording(lead)

            binding.root.setOnClickListener {
                val newActiveLead = if (lead.id == activeLeadId) null else lead
                LeadsHelper.setActiveLead(context, newActiveLead)
                activeLeadId = newActiveLead?.id ?: NO_LEAD_ID
                notifyItemRangeChanged(0, leads.size)
                EventBus.getDefault().post(Events.ActiveLeadChanged())
            }
        }

        private fun bindSelection(lead: Lead) {
            val isActive = lead.id == activeLeadId
            binding.leadName.text = lead.name
            binding.leadNumber.text = lead.number
            binding.leadSelectedIcon.beVisibleIf(isActive)
            if (isActive) {
                val icon = AppCompatResources.getDrawable(
                    context,
                    org.fossify.commons.R.drawable.ic_check_circle_vector
                )
                binding.leadSelectedIcon.setImageDrawable(icon)
                binding.leadSelectedIcon.applyColorFilter(context.getProperPrimaryColor())
                binding.leadName.setTextColor(context.getProperPrimaryColor())
            } else {
                binding.leadName.setTextColor(context.getProperTextColor())
            }
        }

        private fun bindActions(lead: Lead) {
            val isRecording = lead.id == recordingLeadId
            val textColor = context.getProperTextColor()
            val recordIcon = if (isRecording) {
                org.fossify.commons.R.drawable.ic_stop_vector
            } else {
                org.fossify.commons.R.drawable.ic_microphone_vector
            }

            binding.leadRecordButton.apply {
                setImageDrawable(AppCompatResources.getDrawable(context, recordIcon))
                contentDescription = context.getString(
                    if (isRecording) R.string.stop_recording else R.string.record_audio
                )
                applyColorFilter(if (isRecording) context.getProperPrimaryColor() else textColor)
                setOnClickListener { onRecordClick(lead) }
            }

            binding.leadSendButton.apply {
                alpha = if (lead.lastRecordingUri.isNullOrEmpty()) SEND_BUTTON_DISABLED_ALPHA else 1f
                applyColorFilter(textColor)
                setOnClickListener { onSendClick(lead) }
            }
        }

        private fun bindRecording(lead: Lead) {
            val hasRecording = !lead.lastRecordingUri.isNullOrEmpty()
            binding.leadRecordingHolder.beVisibleIf(hasRecording)
            if (!hasRecording) {
                return
            }

            binding.leadRecordingDuration.text = lead.lastRecordingDuration.getFormattedDuration()
            val isPlaying = lead.id == playingLeadId
            val playIcon = if (isPlaying) {
                org.fossify.commons.R.drawable.ic_pause_vector
            } else {
                org.fossify.commons.R.drawable.ic_play_vector
            }

            binding.leadPlayButton.apply {
                setImageDrawable(AppCompatResources.getDrawable(context, playIcon))
                contentDescription = context.getString(
                    if (isPlaying) R.string.pause_recording else R.string.play_recording
                )
                applyColorFilter(context.getProperPrimaryColor())
                setOnClickListener { onPlayClick(lead) }
            }
        }
    }
}
