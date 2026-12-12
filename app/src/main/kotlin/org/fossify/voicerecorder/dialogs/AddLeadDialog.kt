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
import org.fossify.voicerecorder.models.LeadDraft

class AddLeadDialog(
    private val activity: SimpleActivity,
    private val callback: (Lead) -> Unit,
    private val prefill: LeadDraft? = null
) {
    private val binding by activity.viewBinding(DialogAddLeadBinding::inflate)
    private var dialog: AlertDialog? = null

    init {
        applyPrefill()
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

                        callback(saveLead())
                        alertDialog.dismiss()
                    }
                }
            }
    }

    private fun applyPrefill() {
        val draft = prefill ?: return
        binding.leadNameValue.setText(draft.name)
        binding.leadNumberValue.setText(draft.number)
        binding.leadEmailValue.setText(draft.email)
        binding.leadWebsiteValue.setText(draft.website)
        binding.leadCompanyValue.setText(draft.company)
        binding.leadLocationValue.setText(draft.location)
        binding.leadAddressValue.setText(draft.address)
    }

    private fun saveLead(): Lead {
        val draft = LeadDraft(
            name = binding.leadNameValue.text.toString().trim(),
            number = binding.leadNumberValue.text.toString().trim(),
            email = binding.leadEmailValue.text.toString().trim(),
            website = binding.leadWebsiteValue.text.toString().trim(),
            company = binding.leadCompanyValue.text.toString().trim(),
            location = binding.leadLocationValue.text.toString().trim(),
            address = binding.leadAddressValue.text.toString().trim(),
            cardImageUri = prefill?.cardImageUri
        )
        return LeadsHelper.addLead(activity, draft)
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
