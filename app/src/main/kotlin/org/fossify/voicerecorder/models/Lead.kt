package org.fossify.voicerecorder.models

data class Lead(
    val id: Long,
    val name: String,
    val number: String,
    val email: String = "",
    val website: String = "",
    val location: String = "",
    val address: String = "",
    val company: String = "",
    val alternateNumber: String = "",
    val pincode: String = "",
    val cardImageUri: String? = null,
    val cardBackImageUri: String? = null,
    val lastRecordingUri: String? = null,
    val lastRecordingDuration: Int = 0,
    val sendStatus: Int = 0,
    val sendError: String = ""
)

data class LeadDraft(
    val name: String = "",
    val number: String = "",
    val email: String = "",
    val website: String = "",
    val location: String = "",
    val address: String = "",
    val company: String = "",
    val alternateNumber: String = "",
    val pincode: String = "",
    val cardImageUri: String? = null,
    val cardBackImageUri: String? = null
)
