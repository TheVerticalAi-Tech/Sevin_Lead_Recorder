package org.fossify.voicerecorder.recorder

import android.content.Context
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import org.fossify.voicerecorder.extensions.config

/** Helpers for the built-in noise reduction switch. */
object NoiseReduction {
    /**
     * The audio source to record from. When noise reduction is on and the user kept the default
     * microphone mode, the voice communication source is used because Android applies noise
     * suppression to it. An explicitly chosen microphone mode is always respected.
     */
    fun audioSource(context: Context): Int {
        val mode = context.config.microphoneMode
        return if (context.config.noiseReduction && mode == MediaRecorder.AudioSource.DEFAULT) {
            MediaRecorder.AudioSource.VOICE_COMMUNICATION
        } else {
            mode
        }
    }

    /** Attaches the available built-in effects to a recording session; the caller must release them. */
    fun attachEffects(context: Context, audioSessionId: Int): List<AudioEffect> {
        if (!context.config.noiseReduction) {
            return emptyList()
        }

        return listOfNotNull(
            if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(audioSessionId) else null,
            if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(audioSessionId) else null,
            if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(audioSessionId) else null
        ).onEach { it.enabled = true }
    }
}
