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
import org.fossify.voicerecorder.models.Events
import org.fossify.voicerecorder.models.Lead
import org.greenrobot.eventbus.EventBus
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

@Suppress("TooManyFunctions")
object ApiUploader {
    private const val CONNECT_TIMEOUT_MS = 15000
    private const val READ_TIMEOUT_MS = 30000
    private const val BUFFER_SIZE = 8192
    private const val HTTP_SUCCESS_MIN = 200
    private const val HTTP_SUCCESS_MAX = 299
    private const val HTTP_UNAUTHORIZED = 401
    private const val CRM_LEADS_PATH = "/mobile/leads"
    private const val CRM_SOURCE_KEY = "app"
    private const val FIELD_SOURCE_KEY = "source_key"
    private const val BOUNDARY = "FossifyVoiceRecorderBoundary"
    private const val FIELD_NAME = "name"
    private const val FIELD_NUMBER = "number"
    private const val FIELD_EMAIL = "email"
    private const val FIELD_WEBSITE = "website"
    private const val FIELD_COMPANY = "company"
    private const val FIELD_LOCATION = "location"
    private const val FIELD_ADDRESS = "address"
    private const val FIELD_ALTERNATE_NUMBER = "alternate_number"
    private const val FIELD_PINCODE = "pincode"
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
        // A paired CRM takes precedence over the legacy custom upload URL.
        val config = context.config
        val endpoint = if (config.isCrmConnected) config.crmApiUrl + CRM_LEADS_PATH else config.uploadApiUrl
        if (endpoint.isBlank()) {
            callback?.invoke(false)
            return
        }

        val leadId = lead?.id ?: NO_LEAD_ID
        if (leadId != NO_LEAD_ID) {
            LeadsHelper.setSendStatus(context, leadId, SEND_SENDING)
        }

        ensureBackgroundThread {
            var error = ""
            val success = try {
                postRecording(context, endpoint, uri, recordingPath, lead)
                true
            } catch (e: Exception) {
                context.showErrorToast(e)
                error = e.message.orEmpty()
                false
            }
            if (leadId != NO_LEAD_ID) {
                LeadsHelper.setSendStatus(context, leadId, if (success) SEND_SENT else SEND_FAILED, error)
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
            val crmToken = if (endpoint.endsWith(CRM_LEADS_PATH)) context.config.crmToken else ""
            if (crmToken.isNotEmpty()) {
                connection.setRequestProperty("Authorization", "Bearer $crmToken")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("ngrok-skip-browser-warning", "1")
            }

            connection.outputStream.use { output ->
                writeBody(context, output, uri, recordingPath, lead, crmToken.isNotEmpty())
            }
            checkResponse(context, connection, crmToken.isNotEmpty())
        } finally {
            connection.disconnect()
        }
    }

    private fun writeBody(
        context: Context,
        output: OutputStream,
        uri: Uri?,
        recordingPath: String?,
        lead: Lead?,
        toCrm: Boolean
    ) {
        val fileName = recordingPath?.getFilenameFromPath()?.replace("\"", "_")
            ?: uri?.let { context.getFilenameFromUri(it) }?.replace("\"", "_")
            ?: DEFAULT_FILE_NAME
        val mimeType = uri?.let { context.contentResolver.getType(it) }
            ?: recordingPath?.getMimeType()
            ?: DEFAULT_MIME_TYPE

        if (lead != null) {
            writeTextField(output, FIELD_NAME, lead.name)
            writeTextField(output, FIELD_NUMBER, lead.number)
            writeOptionalTextField(output, FIELD_EMAIL, lead.email)
            writeOptionalTextField(output, FIELD_WEBSITE, lead.website)
            writeOptionalTextField(output, FIELD_COMPANY, lead.company)
            writeOptionalTextField(output, FIELD_LOCATION, lead.location)
            writeOptionalTextField(output, FIELD_ADDRESS, lead.address)
            if (!toCrm) {
                writeOptionalTextField(output, FIELD_ALTERNATE_NUMBER, lead.alternateNumber)
                writeOptionalTextField(output, FIELD_PINCODE, lead.pincode)
            }
            if (toCrm) {
                writeTextField(output, FIELD_SOURCE_KEY, CRM_SOURCE_KEY)
            }
        }

        val audioField = if (lead != null) FIELD_AUDIO else FIELD_FILE
        writeFilePart(output, audioField, fileName, mimeType, openRecordingStream(context, uri, recordingPath))
        writeCardImage(context, output, lead)
        output.write("--$BOUNDARY--\r\n".toByteArray())
    }

    /** Throws an [IOException] with a message the user can act on, if the upload did not fully succeed. */
    private fun checkResponse(context: Context, connection: HttpURLConnection, toCrm: Boolean) {
        val responseCode = connection.responseCode
        val ok = responseCode in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX
        val text = (if (ok) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        val problem = when {
            toCrm && responseCode == HTTP_UNAUTHORIZED -> {
                // Token expired or the phone was disconnected on the website.
                context.config.clearCrmConnection()
                Handler(Looper.getMainLooper()).post { EventBus.getDefault().post(Events.CrmConnectionChanged()) }
                "CRM session expired. Scan a new QR code in CRM connect."
            }

            !ok -> serverDetail(text) ?: "Upload failed with HTTP $responseCode"
            toCrm -> rejectedFiles(text)?.let { "Lead saved, but some files were not: $it" }
            else -> null
        }
        problem?.let { throw IOException(it) }
    }

    /** The CRM's `detail` is a string or a list of validation errors. */
    @Suppress("SwallowedException")
    private fun serverDetail(body: String): String? {
        val detail = try {
            JSONObject(body).opt("detail")
        } catch (e: JSONException) {
            return null
        }
        return when (detail) {
            is String -> detail
            is JSONArray -> (0 until detail.length()).mapNotNull { index ->
                val item = detail.optJSONObject(index) ?: return@mapNotNull null
                val loc = item.optJSONArray("loc")
                val field = if (loc != null && loc.length() > 1) loc.optString(1) + ": " else ""
                field + item.optString("msg").removePrefix("Value error, ")
            }.joinToString("\n").ifEmpty { null }

            else -> null
        }
    }

    /** Files the CRM refused (wrong type, too large), as "name: reason", or null if all were stored. */
    @Suppress("SwallowedException")
    private fun rejectedFiles(body: String): String? {
        val files = try {
            JSONObject(body).optJSONArray("files")
        } catch (e: JSONException) {
            return null
        } ?: return null
        return (0 until files.length()).mapNotNull { index ->
            val file = files.optJSONObject(index)
            val rejected = file?.optString("status") == "rejected"
            if (rejected) "${file.optString("name")}: ${file.optString("error")}" else null
        }.joinToString("; ").ifEmpty { null }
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
        val extension = when (mimeType.lowercase()) {
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            "image/gif" -> ".gif"
            else -> ".jpg"
        }
        writeFilePart(output, fieldName, fileName.substringBeforeLast('.') + extension, mimeType, input)
    }

    private fun openRecordingStream(context: Context, uri: Uri?, recordingPath: String?): InputStream =
        uri?.let { context.contentResolver.openInputStream(it) }
            ?: File(recordingPath ?: throw IOException("No audio file selected")).inputStream()
}
