package org.fossify.voicerecorder.dialogs

import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.viewBinding
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.SimpleActivity
import org.fossify.voicerecorder.databinding.DialogApiEndpointBinding
import org.fossify.voicerecorder.extensions.config

class ApiEndpointDialog(private val activity: SimpleActivity, private val callback: (String) -> Unit) {
    private val binding by activity.viewBinding(DialogApiEndpointBinding::inflate)
    private val config = activity.config
    private var dialog: AlertDialog? = null

    init {
        binding.apply {
            apiEndpointValue.setText(config.uploadApiUrl)
            apiEndpointValue.doAfterTextChanged { validateEndpoint(it?.toString().orEmpty().trim()) }
        }

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                activity.setupDialogStuff(binding.root, this, R.string.api_endpoint) { alertDialog ->
                    dialog = alertDialog
                    alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val newEndpoint = binding.apiEndpointValue.text.toString().trim()
                        config.uploadApiUrl = newEndpoint
                        callback(newEndpoint)
                        alertDialog.dismiss()
                    }
                }
            }
    }

    private fun validateEndpoint(endpoint: String) {
        val isValid = endpoint.isEmpty() ||
            endpoint.startsWith("http://") ||
            endpoint.startsWith("https://")
        binding.apiEndpointHint.error = if (isValid) {
            null
        } else {
            activity.getString(R.string.api_endpoint_invalid)
        }
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = isValid
    }
}
