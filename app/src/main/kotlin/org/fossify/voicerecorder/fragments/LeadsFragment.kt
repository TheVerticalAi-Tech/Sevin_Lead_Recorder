package org.fossify.voicerecorder.fragments

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.util.AttributeSet
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.core.net.toUri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.fossify.commons.compose.extensions.getActivity
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.openNotificationSettings
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.LeadDetailActivity
import org.fossify.voicerecorder.activities.SimpleActivity
import org.fossify.voicerecorder.adapters.LeadsAdapter
import org.fossify.voicerecorder.databinding.FragmentLeadsBinding
import org.fossify.voicerecorder.dialogs.AddLeadDialog
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.extensions.ensureStoragePermission
import org.fossify.voicerecorder.helpers.ApiUploader
import org.fossify.voicerecorder.helpers.BusinessCardParser
import org.fossify.voicerecorder.helpers.EXTRA_LEAD_ID
import org.fossify.voicerecorder.helpers.LeadsHelper
import org.fossify.voicerecorder.helpers.NO_LEAD_ID
import org.fossify.voicerecorder.helpers.RECORDING_STOPPED
import org.fossify.voicerecorder.models.Events
import org.fossify.voicerecorder.models.Lead
import org.fossify.voicerecorder.models.LeadDraft
import org.fossify.voicerecorder.services.RecorderService
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

@Suppress("TooManyFunctions")
class LeadsFragment(context: Context, attributeSet: AttributeSet) :
    MyViewPagerFragment(context, attributeSet) {
    private companion object {
        const val HINT_ALPHA = 0.5f
    }

    private lateinit var binding: FragmentLeadsBinding
    private var adapter: LeadsAdapter? = null
    private var bus: EventBus? = null
    private var mediaPlayer: MediaPlayer? = null
    private var playingLeadId = NO_LEAD_ID
    private var textRecognizer: TextRecognizer? = null
    private var searchQuery = ""

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FragmentLeadsBinding.bind(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()

        bus = EventBus.getDefault()
        bus?.register(this)

        adapter = LeadsAdapter(
            context = context,
            onLeadClick = { lead -> openLeadDetails(lead) },
            onRecordClick = { lead -> toggleLeadRecording(lead) },
            onSendClick = { lead -> sendLeadAudio(lead) },
            onPlayClick = { lead -> toggleLeadPlayback(lead) },
            onSelectionChanged = { count -> updateSelectionBar(count) }
        )
        binding.leadsList.adapter = adapter
        binding.selectionClear.setOnClickListener {
            adapter?.clearSelection()
        }
        binding.selectionSend.setOnClickListener {
            sendSelectedLeads()
        }
        setupHeader()

        refreshLeads()
    }

    override fun onResume() {
        setupHeaderColors()
        refreshLeads()
        val recordingLeadId = if (RecorderService.isRunning) RecorderService.recordingLeadId else NO_LEAD_ID
        adapter?.setRecordingLeadId(recordingLeadId)
    }

    override fun onDestroy() {
        releaseLeadPlayer()
        textRecognizer?.close()
        textRecognizer = null
        bus?.unregister(this)
    }

    private fun setupHeader() {
        val topInset = ViewCompat.getRootWindowInsets(this)?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        binding.leadsHeader.updatePadding(top = binding.leadsHeader.paddingTop + topInset)
        binding.addLeadButton.setOnClickListener { openAddLeadDialog() }
        binding.leadsSearch.doAfterTextChanged {
            searchQuery = it?.toString().orEmpty().trim()
            refreshLeads()
        }
        setupHeaderColors()
    }

    private fun setupHeaderColors() {
        val textColor = context.getProperTextColor()
        binding.leadsTitle.setTextColor(textColor)
        binding.addLeadButton.applyColorFilter(textColor)
        binding.leadsSearchIcon.applyColorFilter(textColor)
        binding.leadsSearch.setTextColor(textColor)
        binding.leadsSearch.setHintTextColor(textColor.adjustAlpha(HINT_ALPHA))
    }

    private fun Lead.matches(query: String) = listOf(name, company, email, number, website)
        .any { it.contains(query, ignoreCase = true) }

    private fun openLeadDetails(lead: Lead) {
        val activity = context.getActivity() as? SimpleActivity ?: return
        LeadsHelper.setActiveLead(activity, lead)
        EventBus.getDefault().post(Events.ActiveLeadChanged())
        Intent(activity, LeadDetailActivity::class.java).apply {
            putExtra(EXTRA_LEAD_ID, lead.id)
            activity.startActivity(this)
        }
    }

    private fun openAddLeadDialog(prefill: LeadDraft? = null) {
        val activity = context.getActivity() as? SimpleActivity ?: return
        AddLeadDialog(
            activity = activity,
            callback = { lead ->
                LeadsHelper.setActiveLead(activity, lead)
                EventBus.getDefault().post(Events.ActiveLeadChanged())
                refreshLeads()
            },
            prefill = prefill
        )
    }

    private fun refreshLeads() {
        val allLeads = LeadsHelper.getLeads(context)
        val leads = if (searchQuery.isEmpty()) allLeads else allLeads.filter { it.matches(searchQuery) }
        adapter?.updateItems(leads)
        binding.leadsPlaceholder.setText(if (allLeads.isEmpty()) R.string.no_leads_yet else R.string.no_leads_match)
        binding.leadsPlaceholder.beVisibleIf(leads.isEmpty())
        binding.leadsList.beVisibleIf(leads.isNotEmpty())
        updateSelectionBar(adapter?.getSelectedCount() ?: 0)
    }

    private fun updateSelectionBar(count: Int) {
        binding.selectionBar.beVisibleIf(count > 0)
        binding.selectionCount.text = context.getString(R.string.leads_selected, count)
    }

    private fun sendSelectedLeads() {
        val activity = context.getActivity() as? SimpleActivity ?: return
        val selectedLeads = adapter?.getSelectedLeads().orEmpty()
        if (selectedLeads.isEmpty()) {
            return
        }

        if (activity.config.uploadApiUrl.isBlank()) {
            activity.toast(R.string.api_endpoint_not_configured)
            return
        }

        val leadsWithRecording = selectedLeads.filter { !it.lastRecordingUri.isNullOrEmpty() }
        if (leadsWithRecording.isEmpty()) {
            activity.toast(R.string.no_recordings_in_selection)
            return
        }

        activity.toast(R.string.sending_audio)
        var successCount = 0
        var finishedCount = 0
        leadsWithRecording.forEach { lead ->
            ApiUploader.uploadRecording(activity, lead.lastRecordingUri?.toUri(), null, lead) { success ->
                if (success) {
                    successCount++
                }
                finishedCount++
                if (finishedCount == leadsWithRecording.size) {
                    activity.toast(activity.getString(R.string.selection_sent, successCount, leadsWithRecording.size))
                    adapter?.clearSelection()
                }
            }
        }
    }

    private fun recognizeCards(frontUri: Uri, backUri: Uri?) {
        val activity = context.getActivity() as? SimpleActivity ?: return
        activity.toast(R.string.scanning_business_card)
        processCard(frontUri) { frontDraft ->
            if (backUri == null) {
                finishCardScan(frontDraft, frontUri, null)
            } else {
                processCard(backUri) { backDraft ->
                    finishCardScan(mergeDrafts(frontDraft, backDraft), frontUri, backUri)
                }
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun processCard(uri: Uri, callback: (LeadDraft) -> Unit) {
        try {
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = textRecognizer ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                .also { textRecognizer = it }
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    val draft = if (result.text.isBlank()) {
                        LeadDraft()
                    } else {
                        BusinessCardParser.parse(result.text)
                    }
                    callback(draft)
                }
                .addOnFailureListener { callback(LeadDraft()) }
        } catch (e: Exception) {
            context.showErrorToast(e)
            callback(LeadDraft())
        }
    }

    private fun finishCardScan(draft: LeadDraft, frontUri: Uri, backUri: Uri?) {
        val activity = context.getActivity() as? SimpleActivity ?: return
        if (draft.hasNoDetails()) {
            activity.toast(R.string.no_text_found_on_card)
            return
        }

        openAddLeadDialog(
            draft.copy(cardImageUri = frontUri.toString(), cardBackImageUri = backUri?.toString())
        )
    }

    private fun mergeDrafts(front: LeadDraft, back: LeadDraft) = LeadDraft(
        name = front.name.ifEmpty { back.name },
        number = front.number.ifEmpty { back.number },
        email = front.email.ifEmpty { back.email },
        website = front.website.ifEmpty { back.website },
        location = front.location.ifEmpty { back.location },
        address = front.address.ifEmpty { back.address },
        company = front.company.ifEmpty { back.company }
    )

    private fun LeadDraft.hasNoDetails(): Boolean =
        name.isEmpty() && number.isEmpty() && email.isEmpty() && website.isEmpty() &&
            location.isEmpty() && address.isEmpty() && company.isEmpty()

    private fun toggleLeadRecording(lead: Lead) {
        val activity = context.getActivity() as? SimpleActivity ?: return
        if (RecorderService.isRunning) {
            if (RecorderService.recordingLeadId == lead.id) {
                activity.stopService(Intent(activity, RecorderService::class.java))
                adapter?.setRecordingLeadId(NO_LEAD_ID)
            } else {
                activity.toast(R.string.recording_in_progress)
            }
            return
        }

        releaseLeadPlayer()
        activity.ensureStoragePermission { granted ->
            if (!granted) {
                activity.toast(org.fossify.commons.R.string.no_storage_permissions)
                return@ensureStoragePermission
            }

            activity.handleNotificationPermission { notificationGranted ->
                if (!notificationGranted) {
                    PermissionRequiredDialog(
                        activity = activity,
                        textId = org.fossify.commons.R.string.allow_notifications_voice_recorder,
                        positiveActionCallback = { activity.openNotificationSettings() }
                    )
                    return@handleNotificationPermission
                }

                LeadsHelper.setActiveLead(activity, lead)
                EventBus.getDefault().post(Events.ActiveLeadChanged())
                Intent(activity, RecorderService::class.java).apply {
                    putExtra(EXTRA_LEAD_ID, lead.id)
                    activity.startService(this)
                }
                adapter?.setRecordingLeadId(lead.id)
            }
        }
    }

    private fun sendLeadAudio(lead: Lead) {
        val activity = context.getActivity() as? SimpleActivity ?: return
        if (RecorderService.isRunning && RecorderService.recordingLeadId == lead.id) {
            activity.toast(R.string.stop_recording_first)
            return
        }

        val recordingUri = lead.lastRecordingUri
        if (recordingUri.isNullOrEmpty()) {
            activity.toast(R.string.record_audio_first)
            return
        }

        if (activity.config.uploadApiUrl.isBlank()) {
            activity.toast(R.string.api_endpoint_not_configured)
            return
        }

        activity.toast(R.string.sending_audio)
        ApiUploader.uploadRecording(activity, recordingUri.toUri(), null, lead) { success ->
            activity.toast(if (success) R.string.audio_sent_successfully else R.string.audio_send_failed)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun toggleLeadPlayback(lead: Lead) {
        val recordingUri = lead.lastRecordingUri
        if (recordingUri.isNullOrEmpty()) {
            return
        }

        if (playingLeadId == lead.id && mediaPlayer != null) {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.pause()
                    playingLeadId = NO_LEAD_ID
                } else {
                    player.start()
                    playingLeadId = lead.id
                }
                adapter?.setPlayingLeadId(playingLeadId)
            }
            return
        }

        releaseLeadPlayer()
        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setDataSource(context, recordingUri.toUri())
            player.setOnCompletionListener {
                playingLeadId = NO_LEAD_ID
                adapter?.setPlayingLeadId(NO_LEAD_ID)
            }
            player.setOnErrorListener { _, _, _ ->
                releaseLeadPlayer()
                true
            }
            player.prepare()
            player.start()
            playingLeadId = lead.id
            adapter?.setPlayingLeadId(lead.id)
        } catch (e: Exception) {
            releaseLeadPlayer()
            context.showErrorToast(e)
        }
    }

    private fun releaseLeadPlayer() {
        mediaPlayer?.release()
        mediaPlayer = null
        playingLeadId = NO_LEAD_ID
        adapter?.setPlayingLeadId(NO_LEAD_ID)
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotRecordingStatusEvent(event: Events.RecordingStatus) {
        val recordingLeadId = if (event.status == RECORDING_STOPPED) {
            NO_LEAD_ID
        } else {
            RecorderService.recordingLeadId
        }
        adapter?.setRecordingLeadId(recordingLeadId)
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotRecordingSavedEvent(event: Events.RecordingSaved) {
        if (event.leadId != NO_LEAD_ID) {
            releaseLeadPlayer()
            refreshLeads()
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotCardImageCapturedEvent(event: Events.CardImageCaptured) {
        recognizeCards(event.uri, event.backUri)
    }
}
