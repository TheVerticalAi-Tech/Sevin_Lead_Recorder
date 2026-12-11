package org.fossify.voicerecorder.models

data class Lead(
    val id: Long,
    val name: String,
    val number: String,
    val lastRecordingUri: String? = null,
    val lastRecordingDuration: Int = 0
)
