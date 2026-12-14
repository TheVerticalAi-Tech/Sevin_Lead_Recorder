package org.fossify.voicerecorder.fragments

import android.content.Context
import android.util.AttributeSet
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.setDebouncedClickListener
import org.fossify.commons.extensions.toast
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.MainActivity
import org.fossify.voicerecorder.databinding.FragmentCrmConnectBinding
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.helpers.CrmApi
import org.fossify.voicerecorder.helpers.CrmException
import org.fossify.voicerecorder.helpers.CrmQr
import org.fossify.voicerecorder.helpers.CrmQrResult
import org.fossify.voicerecorder.models.Events
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.DateTimeParseException

@Suppress("TooManyFunctions")
/** CRM connect tab: pair this phone with a CRM workspace by scanning the QR code from the website. */
class CrmConnectFragment(context: Context, attributeSet: AttributeSet) :
    MyViewPagerFragment(context, attributeSet) {

    private lateinit var binding: FragmentCrmConnectBinding
    private var bus: EventBus? = null
    private var isConnecting = false

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FragmentCrmConnectBinding.bind(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        bus = EventBus.getDefault().also {
            if (!it.isRegistered(this)) {
                it.register(this)
            }
        }
        binding.crmScanButton.setDebouncedClickListener {
            (context as? MainActivity)?.launchCrmScan()
        }
        binding.crmDisconnectButton.setDebouncedClickListener { disconnect() }
        setupColors()
        updateState()
    }

    override fun onResume() {
        setupColors()
        updateState()
    }

    override fun onDetachedFromWindow() {
        // the pager rebuilds this page when it is scrolled back to, so a leftover subscriber would
        // handle every scanned QR code once more and connect repeatedly
        unregisterFromBus()
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        unregisterFromBus()
    }

    private fun unregisterFromBus() {
        bus?.takeIf { it.isRegistered(this) }?.unregister(this)
        bus = null
    }

    private fun setupColors() {
        val textColor = context.getProperTextColor()
        binding.crmTitle.setTextColor(textColor)
        binding.crmDescription.setTextColor(textColor)
        binding.crmStatusLabel.setTextColor(textColor)
        binding.crmWorkspace.setTextColor(textColor)
        binding.crmUser.setTextColor(textColor)
        binding.crmExpiry.setTextColor(textColor)
        binding.crmScanButton.setBackgroundColor(context.getProperPrimaryColor())
        binding.crmDisconnectButton.setTextColor(textColor)
    }

    private fun updateState() {
        val config = context.config
        val connected = config.isCrmConnected
        binding.crmDisconnectedGroup.beVisibleIf(!connected)
        binding.crmConnectedGroup.beVisibleIf(connected)
        binding.crmScanButton.isEnabled = !isConnecting
        binding.crmScanButton.setText(if (isConnecting) R.string.crm_connecting_short else R.string.crm_scan_qr)
        if (!connected) {
            return
        }

        binding.crmWorkspace.text = config.crmWorkspace.ifEmpty { config.crmApiUrl }
        binding.crmUser.text = listOf(config.crmUserName, config.crmUserEmail.takeIf { it.isNotEmpty() }
            ?.let { "($it)" }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" ")
        binding.crmUser.beVisibleIf(binding.crmUser.text.isNotEmpty())
        val expiry = formatExpiry(config.crmExpiresAt)
        binding.crmExpiry.text = expiry?.let { context.getString(R.string.crm_token_expires, it) }
        binding.crmExpiry.beVisibleIf(expiry != null)
    }

    @Suppress("SwallowedException")
    private fun formatExpiry(value: String): String? = try {
        OffsetDateTime.parse(value).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    } catch (e: DateTimeParseException) {
        null
    }

    private fun connect(qr: CrmQr) {
        isConnecting = true
        updateState()
        CrmApi.pair(context, qr) { result ->
            isConnecting = false
            updateState()
            result.onSuccess {
                context.toast(context.getString(R.string.crm_connected, context.config.crmWorkspace))
            }.onFailure {
                context.toast(if (it is CrmException) it.message else context.getString(R.string.crm_connect_failed))
            }
        }
    }

    private fun disconnect() {
        CrmApi.disconnect(context) {
            updateState()
            context.toast(R.string.crm_disconnected)
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotCrmQrScanned(event: Events.CrmQrScanned) {
        if (isConnecting) {
            return
        }

        when (val result = CrmApi.parseQr(event.text)) {
            is CrmQrResult.Valid -> connect(result.qr)
            is CrmQrResult.Invalid -> context.toast(result.messageRes)
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun gotCrmConnectionChanged(event: Events.CrmConnectionChanged) {
        updateState()
    }
}
