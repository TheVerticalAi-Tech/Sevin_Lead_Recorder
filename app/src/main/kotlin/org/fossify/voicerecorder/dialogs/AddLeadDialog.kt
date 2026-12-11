package org.fossify.voicerecorder.dialogs

import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.viewBinding
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.SimpleActivity
import org.fossify.voicerecorder.databinding.DialogAddLeadBinding
import org.fossify.voicerecorder.helpers.LeadsHelper
import org.fossify.voicerecorder.models.Lead

class AddLeadDialog(private val activity: SimpleActivity, private val callback: (Lead) -> Unit) {
    private val binding by activity.viewBinding(DialogAddLeadBinding::inflate)
    private var dialog: AlertDialog? = null

    init {
        binding.leadNameValue.doAfterTextChanged { validateInputs() }
        binding.leadNumberValue.doAfterTextChanged { validateInputs() }

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                activity.setupDialogStuff(binding.root, this, R.string.add_lead) { alertDialog ->
                    dialog = alertDialog
                    alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        if (!validateInputs()) {
                            return@setOnClickListener
                        }

                        val name = binding.leadNameValue.text.toString().trim()
                        val number = binding.leadNumberValue.text.toString().trim()
                        val lead = LeadsHelper.addLead(activity, name, number)
                        callback(lead)
                        alertDialog.dismiss()
                    }
                }
            }
    }

    private fun validateInputs(): Boolean {
        val name = binding.leadNameValue.text.toString().trim()
        val number = binding.leadNumberValue.text.toString().trim()
        binding.leadNameHint.error = if (name.isEmpty()) {
            activity.getString(R.string.lead_name_required)
        } else {
            null
        }
        binding.leadNumberHint.error = if (number.isEmpty()) {
            activity.getString(R.string.lead_number_required)
        } else {
            null
        }

        val isValid = name.isNotEmpty() && number.isNotEmpty()
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = isValid
        return isValid
    }
}
