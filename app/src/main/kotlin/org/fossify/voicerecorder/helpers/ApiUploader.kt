package org.fossify.voicerecorder.helpers

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.fossify.commons.extensions.getFilenameFromPath
import org.fossify.commons.extensions.getFilenameFromUri
import org.fossify.commons.extensions.getMimeType
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.models.Lead
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object ApiUploader {
    private const val CONNECT_TIMEOUT_MS = 15000
    private const val READ_TIMEOUT_MS = 30000
    private const val BUFFER_SIZE = 8192
    private const val HTTP_SUCCESS_MIN = 200
    private const val HTTP_SUCCESS_MAX = 299
    private const val BOUNDARY = "FossifyVoiceRecorderBoundary"
    private const val FIELD_NAME = "name"
    private const val FIELD_NUMBER = "number"
    private const val FIELD_AUDIO = "audio"
    private const val FIELD_FILE = "file"
    private const val DEFAULT_FILE_NAME = "audio.m4a"
    private const val DEFAULT_MIME_TYPE = "application/octet-stream"

    @Suppress("TooGenericExceptionCaught")
    fun uploadRecording(
        context: Context,
        uri: Uri?,
        recordingPath: String?,
        lead: Lead? = LeadsHelper.getActiveLead(context),
        callback: ((Boolean) -> Unit)? = null
    ) {
        val endpoint = context.config.uploadApiUrl
        if (endpoint.isBlank()) {
            callback?.invoke(false)
            return
        }

        ensureBackgroundThread {
            val success = try {
                postRecording(context, endpoint, uri, recordingPath, lead)
                true
            } catch (e: Exception) {
                context.showErrorToast(e)
                false
            }
            callback?.let {
                Handler(Looper.getMainLooper()).post { it(success) }
            }
        }
    }

    private fun postRecording(context: Context, endpoint: String, uri: Uri?, recordingPath: String?, lead: Lead?) {
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$BOUNDARY")

            val fileName = recordingPath?.getFilenameFromPath()?.replace("\"", "_")
                ?: uri?.let { context.getFilenameFromUri(it) }?.replace("\"", "_")
                ?: DEFAULT_FILE_NAME
            val mimeType = uri?.let { context.contentResolver.getType(it) }
                ?: recordingPath?.getMimeType()
                ?: DEFAULT_MIME_TYPE

            connection.outputStream.use { output ->
                if (lead != null) {
                    writeTextField(output, FIELD_NAME, lead.name)
                    writeTextField(output, FIELD_NUMBER, lead.number)
                }

                val audioField = if (lead != null) FIELD_AUDIO else FIELD_FILE
                output.write("--$BOUNDARY\r\n".toByteArray())
                output.write(
                    "Content-Disposition: form-data; name=\"$audioField\"; filename=\"$fileName\"\r\n".toByteArray()
                )
                output.write("Content-Type: $mimeType\r\n\r\n".toByteArray())
                openRecordingStream(context, uri, recordingPath).use { input ->
                    input.copyTo(output, BUFFER_SIZE)
                }
                output.write("\r\n--$BOUNDARY--\r\n".toByteArray())
            }

            val responseCode = connection.responseCode
            if (responseCode !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                throw IOException("Upload failed with HTTP $responseCode")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun writeTextField(output: java.io.OutputStream, name: String, value: String) {
        output.write("--$BOUNDARY\r\n".toByteArray())
        output.write("Content-Disposition: form-data; name=\"$name\"\r\n".toByteArray())
        output.write("Content-Type: text/plain; charset=UTF-8\r\n\r\n".toByteArray())
        output.write(value.toByteArray(Charsets.UTF_8))
        output.write("\r\n".toByteArray())
    }

    private fun openRecordingStream(context: Context, uri: Uri?, recordingPath: String?) =
        uri?.let { context.contentResolver.openInputStream(it) }
            ?: File(recordingPath ?: throw IOException("No audio file selected")).inputStream()
}
