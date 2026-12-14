package org.fossify.voicerecorder.helpers

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.StringRes
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.models.Events
import org.fossify.voicerecorder.models.Lead
import org.greenrobot.eventbus.EventBus
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Parsed content of the CRM "connect mobile app" QR code. */
data class CrmQr(val api: String, val code: String, val workspace: String)

sealed class CrmQrResult {
    data class Valid(val qr: CrmQr) : CrmQrResult()
    data class Invalid(@StringRes val messageRes: Int) : CrmQrResult()
}

/** An error from the CRM. [message] is already safe to show to the user. */
class CrmException(val status: Int, override val message: String) : Exception(message)

data class CrmLeadOutcome(val alreadyExisted: Boolean)

/** Client for the CRM mobile API. Tokens and pairing codes are never logged. */
@Suppress("TooManyFunctions")
object CrmApi {
    private const val QR_TYPE = "cleo-mobile-pair"
    private const val QR_VERSION = 1
    private const val CODE_PREFIX = "cleo_pair_"
    private const val CODE_MAX_LENGTH = 200
    private const val DEVICE_NAME_MAX_LENGTH = 120
    private const val CONNECT_TIMEOUT_MS = 15000
    private const val READ_TIMEOUT_MS = 20000
    private const val HTTP_OK_MIN = 200
    private const val HTTP_OK_MAX = 299
    private const val HTTP_BAD_REQUEST = 400
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_TOO_MANY = 429
    private const val VALUE_ERROR_PREFIX = "Value error, "
    private const val SOURCE_KEY_APP = "app"
    private const val UNKNOWN_FIELD_MARKER = "Unknown contact field"

    @Suppress("SwallowedException")
    fun parseQr(text: String): CrmQrResult {
        val json = try {
            JSONObject(text)
        } catch (e: JSONException) {
            return CrmQrResult.Invalid(R.string.crm_qr_not_valid)
        }

        val api = json.optString("api").trim().trimEnd('/')
        val code = json.optString("code")
        return when {
            json.optString("type") != QR_TYPE -> CrmQrResult.Invalid(R.string.crm_qr_not_valid)
            json.optInt("v", -1) != QR_VERSION -> CrmQrResult.Invalid(R.string.crm_qr_unsupported_version)
            !api.startsWith("https://", ignoreCase = true) -> CrmQrResult.Invalid(R.string.crm_qr_not_https)
            !code.startsWith(CODE_PREFIX) || code.length > CODE_MAX_LENGTH ->
                CrmQrResult.Invalid(R.string.crm_qr_not_valid)

            else -> CrmQrResult.Valid(CrmQr(api, code, json.optString("workspace")))
        }
    }

    /** Exchanges the pairing code for a token and stores the connection. */
    fun pair(context: Context, qr: CrmQr, callback: (Result<Unit>) -> Unit) {
        val appContext = context.applicationContext
        runAsync(callback) {
            val body = JSONObject()
                .put("code", qr.code)
                .put("device_name", deviceName(appContext))
            val response = JSONObject(send(appContext, "POST", qr.api + "/mobile/pair", null, body))
            val user = response.optJSONObject("user")
            appContext.config.apply {
                crmApiUrl = qr.api
                crmToken = response.getString("access_token")
                crmWorkspace = qr.workspace
                crmUserName = user?.optString("name").orEmpty()
                crmUserEmail = user?.optString("email").orEmpty()
                crmExpiresAt = response.optString("expires_at")
            }
        }
    }

    /** Revokes this phone's token on the server, then always clears the local connection. */
    fun disconnect(context: Context, callback: () -> Unit) {
        val appContext = context.applicationContext
        val config = appContext.config
        val api = config.crmApiUrl
        val token = config.crmToken
        ensureBackgroundThread {
            if (api.isNotEmpty() && token.isNotEmpty()) {
                runCatching { send(appContext, "POST", "$api/mobile/disconnect", token, null) }
            }

            config.clearCrmConnection()
            Handler(Looper.getMainLooper()).post {
                EventBus.getDefault().post(Events.CrmConnectionChanged())
                callback()
            }
        }
    }

    fun createLead(context: Context, lead: Lead, callback: (Result<CrmLeadOutcome>) -> Unit) {
        val appContext = context.applicationContext
        runAsync(callback) {
            val config = appContext.config
            if (!config.isCrmConnected) {
                throw CrmException(0, appContext.getString(R.string.crm_not_connected))
            }

            val url = config.crmApiUrl + "/contacts"
            val response = try {
                send(appContext, "POST", url, config.crmToken, leadBody(lead, includeAttributes = true))
            } catch (e: CrmException) {
                // the workspace may not have the company or pincode field, so retry without them
                if (isUnknownFieldError(e) && (lead.company.isNotEmpty() || lead.pincode.isNotEmpty())) {
                    send(appContext, "POST", url, config.crmToken, leadBody(lead, includeAttributes = false))
                } else {
                    throw e
                }
            }

            CrmLeadOutcome(JSONObject(response).optBoolean("reused", false))
        }
    }

    private fun isUnknownFieldError(e: CrmException) =
        e.status == HTTP_BAD_REQUEST && e.message.contains(UNKNOWN_FIELD_MARKER)

    private fun leadBody(lead: Lead, includeAttributes: Boolean): JSONObject {
        val body = JSONObject().put("name", lead.name.trim()).put("source_key", SOURCE_KEY_APP)
        val phone = lead.number.filterIndexed { i, c -> c.isDigit() || (i == 0 && c == '+') }
        if (phone.isNotEmpty()) {
            body.put("phone", phone)
        }

        if (lead.email.isNotBlank()) {
            body.put("email", lead.email.trim())
        }

        val attributes = JSONObject()
        if (lead.company.isNotBlank()) {
            attributes.put("organization_name", lead.company.trim())
        }

        if (lead.pincode.isNotBlank()) {
            attributes.put("pin_code", lead.pincode.trim())
        }

        if (includeAttributes && attributes.length() > 0) {
            body.put("attributes", attributes)
        }

        return body
    }

    private fun deviceName(context: Context): String {
        val name = Settings.Global.getString(context.contentResolver, "device_name")
        return (if (name.isNullOrBlank()) Build.MODEL else name).trim().take(DEVICE_NAME_MAX_LENGTH)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun <T> runAsync(callback: (Result<T>) -> Unit, block: () -> T) {
        ensureBackgroundThread {
            val result = try {
                Result.success(block())
            } catch (e: CrmException) {
                Result.failure(e)
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: JSONException) {
                Result.failure(e)
            }

            Handler(Looper.getMainLooper()).post { callback(result) }
        }
    }

    /** Sends a JSON request and returns the response body, or throws a [CrmException]. */
    private fun send(context: Context, method: String, url: String, token: String?, body: JSONObject?): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("ngrok-skip-browser-warning", "1")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }

            val status = connection.responseCode
            val stream = if (status in HTTP_OK_MIN..HTTP_OK_MAX) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in HTTP_OK_MIN..HTTP_OK_MAX) {
                throw toException(context, status, text, token != null)
            }

            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun toException(context: Context, status: Int, body: String, authenticated: Boolean): CrmException {
        if (status == HTTP_UNAUTHORIZED && authenticated) {
            context.config.clearCrmConnection()
            Handler(Looper.getMainLooper()).post { EventBus.getDefault().post(Events.CrmConnectionChanged()) }
            return CrmException(status, context.getString(R.string.crm_session_expired))
        }

        if (status == HTTP_TOO_MANY) {
            return CrmException(status, context.getString(R.string.crm_rate_limited))
        }

        return CrmException(status, parseDetail(body) ?: context.getString(R.string.crm_request_failed, status))
    }

    /** The server's `detail` is either a string or a list of validation errors. */
    @Suppress("SwallowedException")
    private fun parseDetail(body: String): String? {
        val detail = try {
            JSONObject(body).opt("detail")
        } catch (e: JSONException) {
            return null
        }

        return when (detail) {
            is String -> detail
            is JSONArray -> (0 until detail.length()).mapNotNull { validationMessage(detail.optJSONObject(it)) }
                .joinToString("\n")
                .ifEmpty { null }

            else -> null
        }
    }

    private fun validationMessage(item: JSONObject?): String? {
        item ?: return null
        val message = item.optString("msg").removePrefix(VALUE_ERROR_PREFIX)
        val loc = item.optJSONArray("loc")
        val field = if (loc != null && loc.length() > 1) loc.optString(1) else ""
        return if (field.isEmpty()) message else "$field: $message"
    }
}
