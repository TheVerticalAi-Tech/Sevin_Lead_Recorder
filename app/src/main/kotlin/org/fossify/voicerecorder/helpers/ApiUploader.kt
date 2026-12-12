package org.fossify.voicerecorder.helpers

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri
import org.fossify.commons.extensions.getFilenameFromPath
import org.fossify.commons.extensions.getFilenameFromUri
import org.fossify.commons.extensions.getMimeType
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.models.Lead
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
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
    private const val FIELD_EMAIL = "email"
    private const val FIELD_WEBSITE = "website"
    private const val FIELD_COMPANY = "company"
    private const val FIELD_LOCATION = "location"
    private const val FIELD_ADDRESS = "address"
    private const val FIELD_AUDIO = "audio"
    private const val FIELD_CARD = "card"
    private const val FIELD_CARD_BACK = "card_back"
    private const val FIELD_FILE = "file"
    private const val DEFAULT_FILE_NAME = "audio.m4a"
    private const val CARD_FILE_NAME = "business_card.jpg"
    private const val CARD_BACK_FILE_NAME = "business_card_back.jpg"
    private const val DEFAULT_MIME_TYPE = "application/octet-stream"
    private const val DEFAULT_IMAGE_MIME_TYPE = "image/jpeg"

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
                    writeOptionalTextField(output, FIELD_EMAIL, lead.email)
                    writeOptionalTextField(output, FIELD_WEBSITE, lead.website)
                    writeOptionalTextField(output, FIELD_COMPANY, lead.company)
                    writeOptionalTextField(output, FIELD_LOCATION, lead.location)
                    writeOptionalTextField(output, FIELD_ADDRESS, lead.address)
                }

                val audioField = if (lead != null) FIELD_AUDIO else FIELD_FILE
                writeFilePart(output, audioField, fileName, mimeType, openRecordingStream(context, uri, recordingPath))
                writeCardImage(context, output, lead)
                output.write("--$BOUNDARY--\r\n".toByteArray())
            }

            val responseCode = connection.responseCode
            if (responseCode !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                throw IOException("Upload failed with HTTP $responseCode")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun writeTextField(output: OutputStream, name: String, value: String) {
        output.write("--$BOUNDARY\r\n".toByteArray())
        output.write("Content-Disposition: form-data; name=\"$name\"\r\n".toByteArray())
        output.write("Content-Type: text/plain; charset=UTF-8\r\n\r\n".toByteArray())
        output.write(value.toByteArray(Charsets.UTF_8))
        output.write("\r\n".toByteArray())
    }

    private fun writeOptionalTextField(output: OutputStream, name: String, value: String) {
        if (value.isNotBlank()) {
            writeTextField(output, name, value)
        }
    }

    private fun writeFilePart(
        output: OutputStream,
        fieldName: String,
        fileName: String,
        mimeType: String,
        input: InputStream
    ) {
        output.write("--$BOUNDARY\r\n".toByteArray())
        output.write(
            "Content-Disposition: form-data; name=\"$fieldName\"; filename=\"$fileName\"\r\n".toByteArray()
        )
        output.write("Content-Type: $mimeType\r\n\r\n".toByteArray())
        input.use { it.copyTo(output, BUFFER_SIZE) }
        output.write("\r\n".toByteArray())
    }

    private fun writeCardImage(context: Context, output: OutputStream, lead: Lead?) {
        writeCardImagePart(context, output, lead?.cardImageUri, FIELD_CARD, CARD_FILE_NAME)
        writeCardImagePart(context, output, lead?.cardBackImageUri, FIELD_CARD_BACK, CARD_BACK_FILE_NAME)
    }

    private fun writeCardImagePart(
        context: Context,
        output: OutputStream,
        cardImageUri: String?,
        fieldName: String,
        fileName: String
    ) {
        val imageUri = cardImageUri?.takeIf { it.isNotEmpty() } ?: return
        val cardUri = imageUri.toUri()
        val input = context.contentResolver.openInputStream(cardUri)
            ?: throw IOException("Cannot open card image")
        val mimeType = context.contentResolver.getType(cardUri) ?: DEFAULT_IMAGE_MIME_TYPE
        writeFilePart(output, fieldName, fileName, mimeType, input)
    }

    private fun openRecordingStream(context: Context, uri: Uri?, recordingPath: String?): InputStream =
        uri?.let { context.contentResolver.openInputStream(it) }
            ?: File(recordingPath ?: throw IOException("No audio file selected")).inputStream()
}
