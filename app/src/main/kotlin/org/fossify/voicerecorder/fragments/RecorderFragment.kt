package org.fossify.voicerecorder.fragments

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.util.AttributeSet
import com.google.android.material.button.MaterialButton
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.setDebouncedClickListener
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.SimpleActivity
import org.fossify.voicerecorder.databinding.FragmentRecorderBinding
import org.fossify.voicerecorder.dialogs.EditProfileDialog
import org.fossify.voicerecorder.extensions.config
import org.fossify.voicerecorder.helpers.ProfileCard

/** Home tab: shows the user's own business card with edit and share actions. */
class RecorderFragment(
    context: Context,
    attributeSet: AttributeSet
) : MyViewPagerFragment(context, attributeSet) {

    private lateinit var binding: FragmentRecorderBinding

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FragmentRecorderBinding.bind(this)
    }

    override fun onResume() {
        setupColors()
        updateCard()
    }

    override fun onDestroy() {
        // nothing to release
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setupColors()
        updateCard()
        binding.homeEditButton.setDebouncedClickListener { showEditProfileDialog() }
        binding.homeShareButton.setDebouncedClickListener { shareCard() }
    }

    private fun setupColors() {
        val textColor = context.getProperTextColor()
        binding.homeGreeting.setTextColor(textColor)
        binding.cardName.setTextColor(textColor)
        binding.cardSubtitle.setTextColor(textColor)
        binding.cardQrLabel.setTextColor(textColor)
        binding.homeEditButton.applyButtonColors(textColor)
        binding.homeShareButton.applyButtonColors(textColor)
    }

    private fun MaterialButton.applyButtonColors(color: Int) {
        setTextColor(color)
        iconTint = ColorStateList.valueOf(color)
        strokeColor = ColorStateList.valueOf(color)
    }

    private fun currentCard() = context.config.let {
        ProfileCard(
            name = it.profileName,
            title = it.profileTitle,
            company = it.profileCompany,
            phone = it.profilePhone,
            email = it.profileEmail
        )
    }

    private fun updateCard() {
        val card = currentCard()
        binding.homeGreeting.text = if (card.isSet) {
            context.getString(R.string.home_greeting, card.name)
        } else {
            context.getString(R.string.home_greeting_default)
        }

        binding.cardAvatar.text = card.name.trim().take(1).ifEmpty { "?" }
        binding.cardName.text = card.name.ifBlank { context.getString(R.string.card_placeholder_name) }
        binding.cardSubtitle.text = if (card.isSet) {
            listOf(card.title, card.company).filter { it.isNotBlank() }.joinToString(", ")
        } else {
            context.getString(R.string.card_placeholder_hint)
        }

        binding.cardSubtitle.beVisibleIf(binding.cardSubtitle.text.isNotEmpty())
        binding.cardQr.beVisibleIf(card.isSet)
        binding.homeShareButton.isEnabled = card.isSet
        if (card.isSet) {
            val sizePx = resources.getDimensionPixelSize(R.dimen.card_qr_size)
            binding.cardQr.setImageBitmap(ProfileCard.createQrBitmap(card.toVCard(), sizePx))
        }
    }

    private fun showEditProfileDialog() {
        val activity = context as? SimpleActivity ?: return
        EditProfileDialog(activity) { updateCard() }
    }

    private fun shareCard() {
        val card = currentCard()
        if (!card.isSet) {
            return
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/x-vcard"
            putExtra(Intent.EXTRA_SUBJECT, card.name)
            putExtra(Intent.EXTRA_TEXT, card.toVCard())
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_card)))
    }
}
