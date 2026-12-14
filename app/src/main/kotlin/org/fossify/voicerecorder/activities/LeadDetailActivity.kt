package org.fossify.voicerecorder.activities

import android.media.MediaPlayer
import android.os.Bundle
import android.view.View
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.core.view.isVisible
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getFormattedDuration
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.views.MyTextView
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.databinding.ActivityLeadDetailBinding
import org.fossify.voicerecorder.dialogs.AddLeadDialog
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.helpers.CrmApi
import org.fossify.voicerecorder.helpers.CrmException
import org.fossify.voicerecorder.helpers.EXTRA_LEAD_ID
import org.fossify.voicerecorder.helpers.LeadRecordingActions
import org.fossify.voicerecorder.helpers.LeadsHelper
import org.fossify.voicerecorder.helpers.NO_LEAD_ID
import org.fossify.voicerecorder.helpers.RECORDING_PAUSED
import org.fossify.voicerecorder.helpers.SEND_FAILED
import org.fossify.voicerecorder.helpers.SEND_SENDING
import org.fossify.voicerecorder.helpers.SEND_SENT
import org.fossify.voicerecorder.helpers.RECORDING_STOPPED
import org.fossify.voicerecorder.models.Events
import org.fossify.voicerecorder.models.Lead
import org.fossify.voicerecorder.services.RecorderService
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

@Suppress("TooManyFunctions")
class LeadDetailActivity : SimpleActivity() {
    private lateinit var binding: ActivityLeadDetailBinding
    private var leadId = NO_LEAD_ID
    private var lead: Lead? = null
    private var mediaPlayer: MediaPlayer? = null
    private var isPlaying = false
    private var recordingPaused = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLeadDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(padBottomSystem = listOf(binding.leadDetailBottomBar))
        setupMaterialScrollListener(binding.leadDetailScrollview, binding.leadDetailAppbar)
        setupTopAppBar(binding.leadDetailAppbar, NavigationIcon.Arrow)

        leadId = intent.getLongExtra(EXTRA_LEAD_ID, NO_LEAD_ID)
        if (LeadsHelper.getLead(this, leadId) == null) {
            finish()
            return
        }

        setupToolbar()
        tintIcons()
        binding.leadDetailPlayButton.setOnClickListener { togglePlayback() }
        binding.leadDetailRecordButton.setOnClickListener { toggleRecording() }
        binding.leadDetailSendButton.setOnClickListener { sendAudio() }
        binding.leadDetailPauseButton.setOnClickListener { LeadRecordingActions.togglePause(this) }
        EventBus.getDefault().register(this)
    }

    override fun onResume() {
        super.onResume()
        setupBottomBarColor()
        val currentLead = LeadsHelper.getLead(this, leadId)
        if (currentLead == null) {
            finish()
        } else {
            bindLead(currentLead)
            updateRecordingUi(RecorderService.isRunning && RecorderService.recordingLeadId == leadId)
            LeadRecordingActions.requestRecorderInfo(this)
        }
    }

    override fun onDestroy() {
        EventBus.getDefault().unregister(this)
        releasePlayer()
        super.onDestroy()
    }

    private fun setupToolbar() {
        binding.leadDetailToolbar.inflateMenu(R.menu.lead_detail_menu)
        binding.leadDetailToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.lead_detail_edit -> {
                    openEditDialog()
                    true
                }

                R.id.lead_detail_send_crm -> {
                    sendToCrm()
                    true
                }

                else -> false
            }
        }
    }

    /** A solid bar, so the lead details do not show through behind the buttons. */
    private fun setupBottomBarColor() {
        val color = ColorUtils.blendARGB(getProperBackgroundColor(), getProperTextColor(), BOTTOM_BAR_TINT)
        binding.leadDetailBottomBar.setBackgroundColor(color)
    }

    private fun toggleRecording() {
        val currentLead = lead ?: return
        releasePlayer()
        LeadRecordingActions.toggleRecording(this, currentLead) { recordingLeadId ->
            updateRecordingUi(recordingLeadId == leadId)
        }
    }

    private fun sendAudio() {
        val currentLead = LeadsHelper.getLead(this, leadId) ?: return
        LeadRecordingActions.sendAudio(this, currentLead)
    }

    private fun updatePauseButton(isPaused: Boolean) {
        recordingPaused = isPaused
        val icon = if (isPaused) {
            org.fossify.commons.R.drawable.ic_play_vector
        } else {
            org.fossify.commons.R.drawable.ic_pause_vector
        }
        binding.leadDetailPauseButton.apply {
            setImageDrawable(AppCompatResources.getDrawable(context, icon))
            contentDescription = getString(if (isPaused) R.string.resume_recording else R.string.pause_recording)
            applyColorFilter(getProperPrimaryColor())
        }
    }

    private fun updateRecordingUi(isRecording: Boolean) {
        binding.leadDetailWaveHolder.beVisibleIf(isRecording)
        if (!isRecording) {
            updatePauseButton(false)
        }
        binding.leadDetailRecordButton.apply {
            text = getString(if (isRecording) R.string.stop_recording else R.string.record_audio)
            setIconResource(
                if (isRecording) R.drawable.ic_save_recording_vector else R.drawable.ic_start_recording_vector
            )
        }

        if (isRecording) {
            binding.leadDetailWaveView.chunkColor = getProperPrimaryColor()
            binding.leadDetailWaveView.recreate()
            binding.leadDetailWaveTime.setTextColor(getProperTextColor())
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotRecordingStatusEvent(event: Events.RecordingStatus) {
        val isRecording = event.status != RECORDING_STOPPED && RecorderService.recordingLeadId == leadId
        updateRecordingUi(isRecording)
        if (isRecording) {
            updatePauseButton(event.status == RECORDING_PAUSED)
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotRecordingDurationEvent(event: Events.RecordingDuration) {
        binding.leadDetailWaveTime.text = event.duration.getFormattedDuration()
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotRecordingAmplitudeEvent(event: Events.RecordingAmplitude) {
        if (binding.leadDetailWaveHolder.isVisible && !recordingPaused) {
            binding.leadDetailWaveView.update(event.amplitude)
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotRecordingSavedEvent(event: Events.RecordingSaved) {
        if (event.leadId == leadId) {
            LeadsHelper.getLead(this, leadId)?.let { bindLead(it) }
        }
    }

    private fun sendToCrm() {
        val currentLead = lead ?: return
        if (!config.isCrmConnected) {
            toast(R.string.crm_not_connected)
            return
        }

        CrmApi.createLead(this, currentLead) { result ->
            result.onSuccess {
                toast(if (it.alreadyExisted) R.string.crm_lead_exists else R.string.crm_lead_sent)
            }.onFailure {
                toast(if (it is CrmException) it.message else getString(R.string.crm_connect_failed))
            }
        }
    }

    private fun openEditDialog() {
        val currentLead = lead ?: return
        AddLeadDialog(
            activity = this,
            callback = { updated ->
                lead = updated
                bindLead(updated)
                EventBus.getDefault().post(Events.ActiveLeadChanged())
            },
            existingLead = currentLead
        )
    }

    private fun bindLead(currentLead: Lead) {
        lead = currentLead
        binding.leadDetailName.text = currentLead.name
        binding.leadDetailCompanySubtitle.apply {
            beVisibleIf(currentLead.company.isNotEmpty())
            text = currentLead.company
        }

        val cardUri = currentLead.cardImageUri?.toUri()
        binding.leadDetailCardImage.apply {
            beVisibleIf(cardUri != null)
            if (cardUri != null) {
                setImageURI(cardUri)
            }
        }

        val cardBackUri = currentLead.cardBackImageUri?.toUri()
        binding.leadDetailCardBackImage.apply {
            beVisibleIf(cardBackUri != null)
            if (cardBackUri != null) {
                setImageURI(cardBackUri)
            }
        }

        val hasEmail = bindRow(binding.leadDetailEmailRow, binding.leadDetailEmailValue, currentLead.email)
        val hasPhone = bindRow(binding.leadDetailPhoneRow, binding.leadDetailPhoneValue, currentLead.number)
        val hasAltPhone = bindRow(
            binding.leadDetailAltPhoneRow,
            binding.leadDetailAltPhoneValue,
            currentLead.alternateNumber
        )
        val hasWebsite = bindRow(binding.leadDetailWebsiteRow, binding.leadDetailWebsiteValue, currentLead.website)
        binding.leadDetailContactLabel.beVisibleIf(hasEmail || hasPhone || hasAltPhone || hasWebsite)

        val hasCompany = bindRow(binding.leadDetailCompanyRow, binding.leadDetailCompanyValue, currentLead.company)
        binding.leadDetailCompanyLabel.beVisibleIf(hasCompany)

        val hasLocation = bindRow(binding.leadDetailLocationRow, binding.leadDetailLocationValue, currentLead.location)
        val hasAddress = bindRow(binding.leadDetailAddressRow, binding.leadDetailAddressValue, currentLead.address)
        val hasPincode = bindRow(binding.leadDetailPincodeRow, binding.leadDetailPincodeValue, currentLead.pincode)
        binding.leadDetailLocationLabel.beVisibleIf(hasLocation || hasAddress || hasPincode)

        bindRecording(currentLead)
        bindSendStatus(currentLead)
    }

    private fun bindSendStatus(currentLead: Lead) {
        val (textRes, color) = when (currentLead.sendStatus) {
            SEND_SENDING -> R.string.lead_status_sending to SEND_SENDING_COLOR
            SEND_SENT -> R.string.lead_status_sent to SEND_SENT_COLOR
            SEND_FAILED -> R.string.lead_status_failed to SEND_FAILED_COLOR
            else -> R.string.lead_status_not_sent to getProperTextColor()
        }
        binding.leadDetailSendStatus.apply {
            val reason = if (currentLead.sendStatus == SEND_FAILED) currentLead.sendError else ""
            text = if (reason.isEmpty()) getString(textRes) else "${getString(textRes)}\n$reason"
            setTextColor(color)
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotLeadSendStatusChanged(event: Events.LeadSendStatusChanged) {
        if (event.leadId == leadId) {
            LeadsHelper.getLead(this, leadId)?.let { bindLead(it) }
        }
    }

    private fun bindRecording(currentLead: Lead) {
        val hasRecording = !currentLead.lastRecordingUri.isNullOrEmpty()
        binding.leadDetailPlayButton.apply {
            alpha = if (hasRecording) ENABLED_ALPHA else DISABLED_ALPHA
            isClickable = hasRecording
            if (!hasRecording) {
                releasePlayer()
            }
        }
        binding.leadDetailRecordingValue.text = if (hasRecording) {
            currentLead.lastRecordingDuration.getFormattedDuration()
        } else {
            getString(R.string.no_recording_yet)
        }
        if (isPlaying && mediaPlayer?.isPlaying == true) {
            updatePlayButton(true)
        } else {
            updatePlayButton(false)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun togglePlayback() {
        val recordingUri = lead?.lastRecordingUri?.toUri() ?: return
        mediaPlayer?.let { player ->
            if (player.isPlaying) {
                player.pause()
                updatePlayButton(false)
            } else {
                player.start()
                updatePlayButton(true)
            }
            return
        }

        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setDataSource(this, recordingUri)
            player.setOnCompletionListener {
                isPlaying = false
                updatePlayButton(false)
            }
            player.setOnErrorListener { _, _, _ ->
                releasePlayer()
                true
            }
            player.prepare()
            player.start()
            isPlaying = true
            updatePlayButton(true)
        } catch (e: Exception) {
            releasePlayer()
            showErrorToast(e)
        }
    }

    private fun updatePlayButton(playing: Boolean) {
        isPlaying = playing
        val iconId = if (playing) {
            org.fossify.commons.R.drawable.ic_pause_vector
        } else {
            org.fossify.commons.R.drawable.ic_play_vector
        }
        binding.leadDetailPlayButton.apply {
            setImageDrawable(AppCompatResources.getDrawable(this@LeadDetailActivity, iconId))
            applyColorFilter(getProperPrimaryColor())
            contentDescription = getString(
                if (playing) R.string.pause_recording else R.string.play_recording
            )
        }
    }

    private fun releasePlayer() {
        mediaPlayer?.release()
        mediaPlayer = null
        isPlaying = false
        if (::binding.isInitialized) {
            updatePlayButton(false)
        }
    }

    private fun bindRow(row: View, valueView: MyTextView, value: String): Boolean {
        val hasValue = value.isNotEmpty()
        row.beVisibleIf(hasValue)
        valueView.text = value
        return hasValue
    }

    private fun tintIcons() {
        val color = getProperTextColor()
        listOf(
            binding.leadDetailEmailIcon,
            binding.leadDetailPhoneIcon,
            binding.leadDetailAltPhoneIcon,
            binding.leadDetailWebsiteIcon,
            binding.leadDetailCompanyIcon,
            binding.leadDetailLocationIcon,
            binding.leadDetailAddressIcon,
            binding.leadDetailPincodeIcon
        ).forEach {
            it.applyColorFilter(color)
            it.alpha = ICON_ALPHA
        }
        binding.leadDetailName.setTextColor(getProperPrimaryColor())
    }

    private companion object {
        const val ICON_ALPHA = 0.7f
        const val ENABLED_ALPHA = 1f
        const val DISABLED_ALPHA = 0.3f
        const val BOTTOM_BAR_TINT = 0.08f
        const val SEND_SENDING_COLOR = 0xFF2F6BFF.toInt()
        const val SEND_SENT_COLOR = 0xFF1E8E5A.toInt()
        const val SEND_FAILED_COLOR = 0xFFC62828.toInt()
    }
}
