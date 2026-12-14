package org.fossify.voicerecorder.helpers

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.models.Events
import org.fossify.voicerecorder.models.Lead
import org.fossify.voicerecorder.models.LeadDraft
import org.greenrobot.eventbus.EventBus
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object LeadsHelper {
    private const val ID = "id"
    private const val NAME = "name"
    private const val NUMBER = "number"
    private const val EMAIL = "email"
    private const val WEBSITE = "website"
    private const val LOCATION = "location"
    private const val ADDRESS = "address"
    private const val COMPANY = "company"
    private const val ALTERNATE_NUMBER = "alternate_number"
    private const val PINCODE = "pincode"
    private const val CARD_IMAGE_URI = "card_image_uri"
    private const val CARD_BACK_IMAGE_URI = "card_back_image_uri"
    private const val LAST_RECORDING_URI = "last_recording_uri"
    private const val LAST_RECORDING_DURATION = "last_recording_duration"
    private const val SEND_STATUS = "send_status"
    private const val SEND_ERROR = "send_error"

    fun getLeads(context: Context): ArrayList<Lead> {
        val leads = ArrayList<Lead>()
        try {
            val array = JSONArray(context.config.leadsJson)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString(NAME)
                if (name.isNotEmpty()) {
                    leads.add(
                        Lead(
                            id = item.optLong(ID),
                            name = name,
                            number = item.optString(NUMBER),
                            email = item.optString(EMAIL),
                            website = item.optString(WEBSITE),
                            location = item.optString(LOCATION),
                            address = item.optString(ADDRESS),
                            company = item.optString(COMPANY),
                            alternateNumber = item.optString(ALTERNATE_NUMBER),
                            pincode = item.optString(PINCODE),
                            cardImageUri = item.optString(CARD_IMAGE_URI).takeIf { it.isNotEmpty() },
                            cardBackImageUri = item.optString(CARD_BACK_IMAGE_URI).takeIf { it.isNotEmpty() },
                            lastRecordingUri = item.optString(LAST_RECORDING_URI).takeIf { it.isNotEmpty() },
                            lastRecordingDuration = item.optInt(LAST_RECORDING_DURATION),
                            sendStatus = item.optInt(SEND_STATUS),
                            sendError = item.optString(SEND_ERROR)
                        )
                    )
                }
            }
        } catch (ignored: JSONException) {
        }
        return leads
    }

    fun saveLeads(context: Context, leads: List<Lead>) {
        val array = JSONArray()
        leads.forEach { lead ->
            val item = JSONObject().apply {
                put(ID, lead.id)
                put(NAME, lead.name)
                put(NUMBER, lead.number)
                put(EMAIL, lead.email)
                put(WEBSITE, lead.website)
                put(LOCATION, lead.location)
                put(ADDRESS, lead.address)
                put(COMPANY, lead.company)
                put(ALTERNATE_NUMBER, lead.alternateNumber)
                put(PINCODE, lead.pincode)
                put(CARD_IMAGE_URI, lead.cardImageUri ?: "")
                put(CARD_BACK_IMAGE_URI, lead.cardBackImageUri ?: "")
                put(LAST_RECORDING_URI, lead.lastRecordingUri ?: "")
                put(LAST_RECORDING_DURATION, lead.lastRecordingDuration)
                put(SEND_STATUS, lead.sendStatus)
                put(SEND_ERROR, lead.sendError)
            }
            array.put(item)
        }
        context.config.leadsJson = array.toString()
    }

    fun addLead(context: Context, draft: LeadDraft): Lead {
        val leads = getLeads(context)
        val lead = Lead(
            id = System.currentTimeMillis(),
            name = draft.name,
            number = draft.number,
            email = draft.email,
            website = draft.website,
            location = draft.location,
            address = draft.address,
            company = draft.company,
            alternateNumber = draft.alternateNumber,
            pincode = draft.pincode,
            cardImageUri = draft.cardImageUri,
            cardBackImageUri = draft.cardBackImageUri
        )
        leads.add(lead)
        saveLeads(context, leads)
        return lead
    }

    fun getLead(context: Context, leadId: Long): Lead? {
        return getLeads(context).firstOrNull { it.id == leadId }
    }

    fun updateLead(context: Context, lead: Lead) {
        val leads = getLeads(context)
        val index = leads.indexOfFirst { it.id == lead.id }
        if (index == -1) {
            return
        }

        leads[index] = lead
        saveLeads(context, leads)
    }

    fun getActiveLead(context: Context): Lead? {
        val activeLeadId = context.config.activeLeadId
        if (activeLeadId == NO_LEAD_ID) {
            return null
        }
        return getLead(context, activeLeadId)
    }

    fun setActiveLead(context: Context, lead: Lead?) {
        context.config.activeLeadId = lead?.id ?: NO_LEAD_ID
    }

    fun setLastRecording(context: Context, leadId: Long, uri: String, duration: Int) {
        val leads = getLeads(context)
        val index = leads.indexOfFirst { it.id == leadId }
        if (index == -1) {
            return
        }

        // new audio has not been sent yet
        leads[index] = leads[index].copy(
            lastRecordingUri = uri,
            lastRecordingDuration = duration,
            sendStatus = SEND_NOT_SENT,
            sendError = ""
        )
        saveLeads(context, leads)
    }

    /** Saves the send state of a lead and tells the screens to refresh. Safe to call from any thread. */
    @Synchronized
    fun setSendStatus(context: Context, leadId: Long, status: Int, error: String = "") {
        val leads = getLeads(context)
        val index = leads.indexOfFirst { it.id == leadId }
        if (index == -1) {
            return
        }

        leads[index] = leads[index].copy(sendStatus = status, sendError = error)
        saveLeads(context, leads)
        Handler(Looper.getMainLooper()).post { EventBus.getDefault().post(Events.LeadSendStatusChanged(leadId)) }
    }

    /** A send that was running when the app closed can no longer finish, so it is marked as failed. */
    @Synchronized
    fun failInterruptedSends(context: Context, error: String) {
        val leads = getLeads(context)
        if (leads.none { it.sendStatus == SEND_SENDING }) {
            return
        }

        saveLeads(
            context,
            leads.map {
                if (it.sendStatus == SEND_SENDING) it.copy(sendStatus = SEND_FAILED, sendError = error) else it
            }
        )
    }
}
