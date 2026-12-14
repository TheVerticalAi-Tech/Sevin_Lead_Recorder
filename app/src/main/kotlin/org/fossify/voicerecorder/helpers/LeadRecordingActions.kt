package org.fossify.voicerecorder.helpers

import android.content.Intent
import androidx.core.net.toUri
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.extensions.openNotificationSettings
import org.fossify.commons.extensions.toast
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.SimpleActivity
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.extensions.ensureStoragePermission
import org.fossify.voicerecorder.models.Events
import org.fossify.voicerecorder.models.Lead
import org.fossify.voicerecorder.services.RecorderService
import org.greenrobot.eventbus.EventBus

/** Recording and sending actions for a lead, shared by the Leads list and the lead detail screen. */
object LeadRecordingActions {
    /** Starts or stops recording for [lead]. [onRecordingLeadChanged] gets the lead being recorded, or NO_LEAD_ID. */
    fun toggleRecording(activity: SimpleActivity, lead: Lead, onRecordingLeadChanged: (Long) -> Unit) {
        if (RecorderService.isRunning) {
            if (RecorderService.recordingLeadId == lead.id) {
                activity.stopService(Intent(activity, RecorderService::class.java))
                onRecordingLeadChanged(NO_LEAD_ID)
            } else {
                activity.toast(R.string.recording_in_progress)
            }
            return
        }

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
                onRecordingLeadChanged(lead.id)
            }
        }
    }

    fun sendAudio(activity: SimpleActivity, lead: Lead) {
        if (RecorderService.isRunning && RecorderService.recordingLeadId == lead.id) {
            activity.toast(R.string.stop_recording_first)
            return
        }

        val recordingUri = lead.lastRecordingUri
        if (recordingUri.isNullOrEmpty()) {
            activity.toast(R.string.record_audio_first)
            return
        }

        if (!activity.config.isCrmConnected && activity.config.uploadApiUrl.isBlank()) {
            activity.toast(R.string.api_endpoint_not_configured)
            return
        }

        activity.toast(R.string.sending_audio)
        ApiUploader.uploadRecording(activity, recordingUri.toUri(), null, lead) { success ->
            activity.toast(if (success) R.string.audio_sent_successfully else R.string.audio_send_failed)
        }
    }

    /** Pauses a running recording, or continues a paused one. */
    fun togglePause(activity: SimpleActivity) {
        if (!RecorderService.isRunning) {
            return
        }

        activity.startService(Intent(activity, RecorderService::class.java).apply { action = TOGGLE_PAUSE })
    }

    /** Asks a running recorder to re-send its status, duration and amplitude updates to the UI. */
    fun requestRecorderInfo(activity: SimpleActivity) {
        if (!RecorderService.isRunning) {
            return
        }

        try {
            activity.startService(Intent(activity, RecorderService::class.java).apply { action = GET_RECORDER_INFO })
        } catch (ignored: IllegalStateException) {
            // the service cannot be started from the background, so there is nothing to refresh
        }
    }
}
