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
    private val prefill: LeadDraft? = null,
    private val existingLead: Lead? = null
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
                val titleId = if (existingLead != null) R.string.edit_lead else R.string.add_lead
                activity.setupDialogStuff(binding.root, this, titleId) { alertDialog ->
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
        val draft = prefill ?: existingLead?.let {
            LeadDraft(
                name = it.name,
                number = it.number,
                email = it.email,
                website = it.website,
                location = it.location,
                address = it.address,
                company = it.company,
                alternateNumber = it.alternateNumber,
                pincode = it.pincode,
                cardImageUri = it.cardImageUri,
                cardBackImageUri = it.cardBackImageUri
            )
        } ?: return
        binding.leadNameValue.setText(draft.name)
        binding.leadNumberValue.setText(draft.number)
        binding.leadEmailValue.setText(draft.email)
        binding.leadWebsiteValue.setText(draft.website)
        binding.leadCompanyValue.setText(draft.company)
        binding.leadAlternateNumberValue.setText(draft.alternateNumber)
        binding.leadPincodeValue.setText(draft.pincode)
        binding.leadLocationValue.setText(draft.location)
        binding.leadAddressValue.setText(draft.address)
    }

    private fun saveLead(): Lead {
        val name = binding.leadNameValue.text.toString().trim()
        val number = binding.leadNumberValue.text.toString().trim()
        val email = binding.leadEmailValue.text.toString().trim()
        val website = binding.leadWebsiteValue.text.toString().trim()
        val company = binding.leadCompanyValue.text.toString().trim()
        val location = binding.leadLocationValue.text.toString().trim()
        val address = binding.leadAddressValue.text.toString().trim()
        val alternateNumber = binding.leadAlternateNumberValue.text.toString().trim()
        val pincode = binding.leadPincodeValue.text.toString().trim()

        existingLead?.let {
            val updated = it.copy(
                name = name,
                number = number,
                email = email,
                website = website,
                company = company,
                location = location,
                address = address,
                alternateNumber = alternateNumber,
                pincode = pincode
            )
            LeadsHelper.updateLead(activity, updated)
            return updated
        }

        val draft = LeadDraft(
            name = name,
            number = number,
            email = email,
            website = website,
            company = company,
            location = location,
            address = address,
            alternateNumber = alternateNumber,
            pincode = pincode,
            cardImageUri = prefill?.cardImageUri,
            cardBackImageUri = prefill?.cardBackImageUri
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
