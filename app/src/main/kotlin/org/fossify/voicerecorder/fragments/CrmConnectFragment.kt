package org.fossify.voicerecorder.fragments

import android.app.Activity
import android.content.Context
import android.util.AttributeSet
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.setDebouncedClickListener
import org.fossify.commons.extensions.toast
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.databinding.FragmentCrmConnectBinding
import org.fossify.voicerecorder.extensions.config

/** CRM connect tab: lets the user set the API endpoint that recordings are posted to. */
class CrmConnectFragment(context: Context, attributeSet: AttributeSet) :
    MyViewPagerFragment(context, attributeSet) {

    private lateinit var binding: FragmentCrmConnectBinding

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FragmentCrmConnectBinding.bind(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val topInset = ViewCompat.getRootWindowInsets(this)
            ?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        binding.crmHeader.updatePadding(top = binding.crmHeader.paddingTop + topInset)
        binding.crmEndpointValue.setText(context.config.uploadApiUrl)
        binding.crmEndpointValue.doAfterTextChanged { validate() }
        binding.crmSaveButton.setDebouncedClickListener { save() }
        setupColors()
    }

    override fun onResume() {
        setupColors()
    }

    override fun onDestroy() {
        // nothing to release
    }

    private fun setupColors() {
        val textColor = context.getProperTextColor()
        binding.crmTitle.setTextColor(textColor)
        binding.crmDescription.setTextColor(textColor)
        binding.crmEndpointValue.setTextColor(textColor)
        binding.crmSaveButton.setBackgroundColor(context.getProperPrimaryColor())
    }

    private fun validate(): Boolean {
        val endpoint = binding.crmEndpointValue.text.toString().trim()
        val isValid = endpoint.isEmpty() || endpoint.startsWith("http://") || endpoint.startsWith("https://")
        binding.crmEndpointHint.error = if (isValid) null else context.getString(R.string.api_endpoint_invalid)
        return isValid
    }

    private fun save() {
        if (!validate()) {
            return
        }

        context.config.uploadApiUrl = binding.crmEndpointValue.text.toString().trim()
        binding.crmEndpointValue.clearFocus()
        (context as? Activity)?.hideKeyboard(binding.crmEndpointValue)
        context.toast(R.string.crm_connect_saved)
    }
}
