package org.fossify.voicerecorder.helpers

import android.content.Context
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.models.Lead
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object LeadsHelper {
    private const val ID = "id"
    private const val NAME = "name"
    private const val NUMBER = "number"
    private const val LAST_RECORDING_URI = "last_recording_uri"
    private const val LAST_RECORDING_DURATION = "last_recording_duration"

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
                            lastRecordingUri = item.optString(LAST_RECORDING_URI).takeIf { it.isNotEmpty() },
                            lastRecordingDuration = item.optInt(LAST_RECORDING_DURATION)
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
                put(LAST_RECORDING_URI, lead.lastRecordingUri ?: "")
                put(LAST_RECORDING_DURATION, lead.lastRecordingDuration)
            }
            array.put(item)
        }
        context.config.leadsJson = array.toString()
    }

    fun addLead(context: Context, name: String, number: String): Lead {
        val leads = getLeads(context)
        val lead = Lead(System.currentTimeMillis(), name, number)
        leads.add(lead)
        saveLeads(context, leads)
        return lead
    }

    fun getLead(context: Context, leadId: Long): Lead? {
        return getLeads(context).firstOrNull { it.id == leadId }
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

        leads[index] = leads[index].copy(lastRecordingUri = uri, lastRecordingDuration = duration)
        saveLeads(context, leads)
    }
}
