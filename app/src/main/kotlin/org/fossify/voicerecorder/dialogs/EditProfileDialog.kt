package org.fossify.voicerecorder.dialogs

import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.viewBinding
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.SimpleActivity
import org.fossify.voicerecorder.databinding.DialogEditProfileBinding
import org.fossify.voicerecorder.extensions.config

class EditProfileDialog(
    private val activity: SimpleActivity,
    private val callback: () -> Unit
) {
    private val binding by activity.viewBinding(DialogEditProfileBinding::inflate)
    private var dialog: AlertDialog? = null

    init {
        activity.config.apply {
            binding.profileNameValue.setText(profileName)
            binding.profileTitleValue.setText(profileTitle)
            binding.profileCompanyValue.setText(profileCompany)
            binding.profilePhoneValue.setText(profilePhone)
            binding.profileEmailValue.setText(profileEmail)
        }

        binding.profileNameValue.doAfterTextChanged { validate() }

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                activity.setupDialogStuff(binding.root, this, R.string.edit_my_card) { alertDialog ->
                    dialog = alertDialog
                    alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        if (validate()) {
                            save()
                            callback()
                            alertDialog.dismiss()
                        }
                    }
                }
            }
    }

    private fun save() {
        activity.config.apply {
            profileName = binding.profileNameValue.text.toString().trim()
            profileTitle = binding.profileTitleValue.text.toString().trim()
            profileCompany = binding.profileCompanyValue.text.toString().trim()
            profilePhone = binding.profilePhoneValue.text.toString().trim()
            profileEmail = binding.profileEmailValue.text.toString().trim()
        }
    }

    private fun validate(): Boolean {
        val isValid = binding.profileNameValue.text.toString().isNotBlank()
        binding.profileNameHint.error = if (isValid) null else activity.getString(R.string.profile_name_required)
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = isValid
        return isValid
    }
}
