package org.fossify.voicerecorder.activities

import android.os.Bundle
import android.view.View
import androidx.core.net.toUri
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getFormattedDuration
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.views.MyTextView
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.databinding.ActivityLeadDetailBinding
import org.fossify.voicerecorder.helpers.EXTRA_LEAD_ID
import org.fossify.voicerecorder.helpers.LeadsHelper
import org.fossify.voicerecorder.helpers.NO_LEAD_ID
import org.fossify.voicerecorder.models.Lead

class LeadDetailActivity : SimpleActivity() {
    private lateinit var binding: ActivityLeadDetailBinding
    private var leadId = NO_LEAD_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLeadDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(padBottomSystem = listOf(binding.leadDetailScrollview))
        setupMaterialScrollListener(binding.leadDetailScrollview, binding.leadDetailAppbar)
        setupTopAppBar(binding.leadDetailAppbar, NavigationIcon.Arrow)

        leadId = intent.getLongExtra(EXTRA_LEAD_ID, NO_LEAD_ID)
        if (LeadsHelper.getLead(this, leadId) == null) {
            finish()
            return
        }

        tintIcons()
    }

    override fun onResume() {
        super.onResume()
        val lead = LeadsHelper.getLead(this, leadId)
        if (lead == null) {
            finish()
        } else {
            bindLead(lead)
        }
    }

    private fun bindLead(lead: Lead) {
        binding.leadDetailName.text = lead.name
        binding.leadDetailCompanySubtitle.apply {
            beVisibleIf(lead.company.isNotEmpty())
            text = lead.company
        }

        val cardUri = lead.cardImageUri?.toUri()
        binding.leadDetailCardImage.apply {
            beVisibleIf(cardUri != null)
            if (cardUri != null) {
                setImageURI(cardUri)
            }
        }

        val hasContact = bindRow(binding.leadDetailEmailRow, binding.leadDetailEmailValue, lead.email) ||
            bindRow(binding.leadDetailPhoneRow, binding.leadDetailPhoneValue, lead.number) ||
            bindRow(binding.leadDetailWebsiteRow, binding.leadDetailWebsiteValue, lead.website)
        binding.leadDetailContactLabel.beVisibleIf(hasContact)

        val hasCompany = bindRow(binding.leadDetailCompanyRow, binding.leadDetailCompanyValue, lead.company)
        binding.leadDetailCompanyLabel.beVisibleIf(hasCompany)

        val hasLocation = bindRow(binding.leadDetailLocationRow, binding.leadDetailLocationValue, lead.location) ||
            bindRow(binding.leadDetailAddressRow, binding.leadDetailAddressValue, lead.address)
        binding.leadDetailLocationLabel.beVisibleIf(hasLocation)

        bindRow(binding.leadDetailRecordingRow, binding.leadDetailRecordingValue, getRecordingValue(lead))
    }

    private fun bindRow(row: View, valueView: MyTextView, value: String): Boolean {
        val hasValue = value.isNotEmpty()
        row.beVisibleIf(hasValue)
        valueView.text = value
        return hasValue
    }

    private fun getRecordingValue(lead: Lead) = if (lead.lastRecordingUri.isNullOrEmpty()) {
        getString(R.string.no_recording_yet)
    } else {
        lead.lastRecordingDuration.getFormattedDuration()
    }

    private fun tintIcons() {
        val color = getProperTextColor()
        listOf(
            binding.leadDetailEmailIcon,
            binding.leadDetailPhoneIcon,
            binding.leadDetailWebsiteIcon,
            binding.leadDetailCompanyIcon,
            binding.leadDetailLocationIcon,
            binding.leadDetailAddressIcon,
            binding.leadDetailRecordingIcon
        ).forEach {
            it.applyColorFilter(color)
            it.alpha = ICON_ALPHA
        }
        binding.leadDetailName.setTextColor(getProperPrimaryColor())
    }

    private companion object {
        const val ICON_ALPHA = 0.7f
    }
}
