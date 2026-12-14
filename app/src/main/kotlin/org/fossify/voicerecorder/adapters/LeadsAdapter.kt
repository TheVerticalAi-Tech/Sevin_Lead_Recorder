package org.fossify.voicerecorder.adapters

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getFormattedDuration
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.databinding.ItemLeadBinding
import org.fossify.voicerecorder.databinding.ItemLeadsFooterBinding
import org.fossify.voicerecorder.helpers.NO_LEAD_ID
import org.fossify.voicerecorder.helpers.SEND_FAILED
import org.fossify.voicerecorder.helpers.SEND_SENDING
import org.fossify.voicerecorder.helpers.SEND_SENT
import org.fossify.voicerecorder.models.Lead

@Suppress("TooManyFunctions")
class LeadsAdapter(
    private val context: Context,
    private val onLeadClick: (Lead) -> Unit,
    private val onRecordClick: (Lead) -> Unit,
    private val onSendClick: (Lead) -> Unit,
    private val onPauseClick: (Lead) -> Unit,
    private val onSelectionChanged: (Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private companion object {
        const val SEND_BUTTON_DISABLED_ALPHA = 0.4f
        const val STATUS_NOT_SENT_COLOR = 0xFF5A5A5A.toInt()
        const val STATUS_SENDING_COLOR = 0xFF2F6BFF.toInt()
        const val STATUS_SENT_COLOR = 0xFF1E8E5A.toInt()
        const val STATUS_FAILED_COLOR = 0xFFC62828.toInt()
        const val TYPE_LEAD = 0
        const val TYPE_FOOTER = 1
    }

    private val leads = ArrayList<Lead>()
    private val selectedIds = LinkedHashSet<Long>()
    private var recordingLeadId = NO_LEAD_ID
    private var recordingDuration = 0
    private var recordingPaused = false
    private var recyclerView: RecyclerView? = null

    @SuppressLint("NotifyDataSetChanged")
    fun updateItems(newItems: List<Lead>) {
        leads.clear()
        leads.addAll(newItems)
        selectedIds.retainAll { id -> newItems.any { it.id == id } }
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun selectAll() {
        if (leads.isEmpty() || selectedIds.size == leads.size) {
            return
        }

        selectedIds.addAll(leads.map { it.id })
        notifyDataSetChanged()
        onSelectionChanged(selectedIds.size)
    }

    fun getSelectedLeads() = leads.filter { it.id in selectedIds }

    fun getSelectedCount() = selectedIds.size

    @SuppressLint("NotifyDataSetChanged")
    fun clearSelection() {
        if (selectedIds.isEmpty()) {
            return
        }
        selectedIds.clear()
        notifyDataSetChanged()
        onSelectionChanged(0)
    }

    fun setRecordingLeadId(leadId: Long) {
        if (recordingLeadId == leadId) {
            return
        }
        recordingLeadId = leadId
        recordingDuration = 0
        recordingPaused = false
        notifyItemRangeChanged(0, leads.size)
    }

    fun updateRecordingDuration(seconds: Int) {
        recordingDuration = seconds
        recordingHolder()?.updateDuration(seconds)
    }

    fun updateRecordingAmplitude(amplitude: Int) {
        if (!recordingPaused) {
            recordingHolder()?.updateAmplitude(amplitude)
        }
    }

    fun setRecordingPaused(paused: Boolean) {
        if (recordingPaused == paused) {
            return
        }

        recordingPaused = paused
        recordingHolder()?.updatePauseButton()
    }

    private fun recordingHolder(): LeadViewHolder? {
        val index = leads.indexOfFirst { it.id == recordingLeadId }
        if (index == -1) {
            return null
        }

        return recyclerView?.findViewHolderForAdapterPosition(index) as? LeadViewHolder
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        this.recyclerView = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        this.recyclerView = null
    }

    override fun getItemViewType(position: Int) = if (position < leads.size) TYPE_LEAD else TYPE_FOOTER

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(context)
        return if (viewType == TYPE_FOOTER) {
            val footer = ItemLeadsFooterBinding.inflate(inflater, parent, false)
            footer.leadsFooter.setTextColor(context.getProperTextColor())
            object : RecyclerView.ViewHolder(footer.root) {}
        } else {
            LeadViewHolder(ItemLeadBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        (holder as? LeadViewHolder)?.bind(leads[position])
    }

    override fun getItemCount() = if (leads.isEmpty()) 0 else leads.size + 1

    private fun toggleSelection(lead: Lead) {
        if (!selectedIds.remove(lead.id)) {
            selectedIds.add(lead.id)
        }
        val index = leads.indexOfFirst { it.id == lead.id }
        if (index != -1) {
            notifyItemChanged(index)
        }
        onSelectionChanged(selectedIds.size)
    }

    inner class LeadViewHolder(private val binding: ItemLeadBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(lead: Lead) {
            bindSelection(lead)
            bindActions(lead)
            bindWave(lead)
            bindStatus(lead)

            binding.root.setOnClickListener {
                if (selectedIds.isNotEmpty()) {
                    toggleSelection(lead)
                } else {
                    onLeadClick(lead)
                }
            }

            binding.root.setOnLongClickListener {
                toggleSelection(lead)
                true
            }
        }

        private fun bindSelection(lead: Lead) {
            val isSelected = lead.id in selectedIds
            binding.leadName.text = lead.name
            binding.leadNumber.text = lead.number
            binding.leadAvatar.text = lead.name.trim().take(1).uppercase().ifEmpty { "?" }
            binding.leadCompany.text = lead.company
            binding.leadCompany.beVisibleIf(lead.company.isNotEmpty())
            binding.leadEmail.text = lead.email
            binding.leadEmail.beVisibleIf(lead.email.isNotEmpty())
            binding.leadTagNew.beVisibleIf(lead.lastRecordingUri.isNullOrEmpty())
            binding.leadTagCard.beVisibleIf(!lead.cardImageUri.isNullOrEmpty())
            binding.leadTagAudio.beVisibleIf(!lead.lastRecordingUri.isNullOrEmpty())
            binding.leadTags.beVisibleIf(
                binding.leadTagNew.isVisible || binding.leadTagCard.isVisible || binding.leadTagAudio.isVisible
            )
            binding.leadSelectedIcon.beVisibleIf(isSelected)
            if (isSelected) {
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

        fun updateDuration(seconds: Int) {
            binding.leadWaveTime.text = seconds.getFormattedDuration()
        }

        fun updateAmplitude(amplitude: Int) {
            binding.leadWaveView.update(amplitude)
        }

        fun updatePauseButton() {
            val icon = if (recordingPaused) {
                org.fossify.commons.R.drawable.ic_play_vector
            } else {
                org.fossify.commons.R.drawable.ic_pause_vector
            }
            binding.leadWavePause.apply {
                setImageDrawable(AppCompatResources.getDrawable(context, icon))
                contentDescription = context.getString(
                    if (recordingPaused) R.string.resume_recording else R.string.pause_recording
                )
                applyColorFilter(context.getProperPrimaryColor())
            }
        }

        private fun bindStatus(lead: Lead) {
            val (textRes, color) = when (lead.sendStatus) {
                SEND_SENDING -> R.string.lead_status_sending to STATUS_SENDING_COLOR
                SEND_SENT -> R.string.lead_status_sent to STATUS_SENT_COLOR
                SEND_FAILED -> R.string.lead_status_failed to STATUS_FAILED_COLOR
                else -> R.string.lead_status_not_sent to STATUS_NOT_SENT_COLOR
            }
            binding.leadStatus.apply {
                setText(textRes)
                backgroundTintList = ColorStateList.valueOf(color)
                isClickable = lead.sendStatus == SEND_FAILED
                setOnClickListener { if (lead.sendStatus == SEND_FAILED) onSendClick(lead) }
            }
        }

        private fun bindWave(lead: Lead) {
            val isRecording = lead.id == recordingLeadId
            binding.leadWaveHolder.beVisibleIf(isRecording)
            if (!isRecording) {
                return
            }

            binding.leadWaveView.chunkColor = context.getProperPrimaryColor()
            binding.leadWaveView.recreate()
            binding.leadWaveTime.setTextColor(context.getProperTextColor())
            updateDuration(recordingDuration)
            updatePauseButton()
            binding.leadWavePause.setOnClickListener { onPauseClick(lead) }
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
    }
}
