package org.fossify.voicerecorder.helpers

import org.fossify.voicerecorder.models.LeadDraft

object BusinessCardParser {
    private val EMAIL_REGEX = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.-]+")
    private val PHONE_REGEX = Regex("\\+?[\\d][\\d\\s().-]{6,}\\d")
    private val WEBSITE_REGEX = Regex(
        "(?:https?://|www\\.)[\\w.-]+\\.[\\w]{2,}[^\\s]*" +
            "|(?:[\\w-]+\\.)+(?:com|in|net|org|io|co|ai|app|dev|xyz|me|uk|us|au|ca|info|biz)" +
            "(?:/[^\\s]*)?",
        RegexOption.IGNORE_CASE
    )
    private val ADDRESS_HINT_REGEX = Regex(
        "(?i)\\b(road|rd\\.?|street|st\\.?|avenue|ave\\.?|lane|nagar|colony|block|sector|district|pincode|\\d{6})\\b"
    )
    private val COMPANY_HINT_REGEX = Regex(
        "(?i)\\b(pvt|ltd|limited|inc|corp|services|solutions|technologies|consulting|finance|group|" +
            "company|studios?|labs|enterprises|agency|media)\\b"
    )
    private val COUNTRY_HINT_REGEX = Regex(
        "(?i)\\b(india|united states|usa|uk|canada|australia|germany|france|singapore|uae|dubai|new zealand)\\b"
    )
    private val SEPARATOR_REGEX = Regex("[|@,;:]")

    fun parse(text: String): LeadDraft {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val email = EMAIL_REGEX.find(text)?.value.orEmpty()
        val website = WEBSITE_REGEX.find(text)?.value.orEmpty()
        val phone = PHONE_REGEX.find(text)?.value.orEmpty()

        val leftover = lines
            .map { line ->
                line.replace(EMAIL_REGEX, "")
                    .replace(WEBSITE_REGEX, "")
                    .replace(PHONE_REGEX, "")
                    .replace(SEPARATOR_REGEX, " ")
                    .trim()
            }
            .filter { it.isNotBlank() }

        val company = leftover.firstOrNull { COMPANY_HINT_REGEX.containsMatchIn(it) }.orEmpty()
        val addressLines = leftover.filter { ADDRESS_HINT_REGEX.containsMatchIn(it) && it != company }
        val address = addressLines.joinToString(", ")
        val location = leftover.firstOrNull { COUNTRY_HINT_REGEX.containsMatchIn(it) }
            ?: addressLines.firstOrNull { it.length <= SHORT_LOCATION_LENGTH && !it.any { char -> char.isDigit() } }
            ?: ""
        val name = leftover.firstOrNull {
            it != company && !ADDRESS_HINT_REGEX.containsMatchIn(it) && looksLikePersonName(it)
        }.orEmpty()

        return LeadDraft(
            name = name,
            number = phone,
            email = email,
            website = website,
            location = location,
            address = address,
            company = company
        )
    }

    private fun looksLikePersonName(line: String): Boolean {
        if (line.length > MAX_NAME_LENGTH) {
            return false
        }

        val tokens = line.split(WHITESPACE_REGEX)
        if (tokens.size > MAX_NAME_TOKENS) {
            return false
        }

        return tokens.all { token -> token.firstOrNull()?.isLetter() == true }
    }

    private const val MAX_NAME_LENGTH = 40
    private const val MAX_NAME_TOKENS = 4
    private const val SHORT_LOCATION_LENGTH = 30
    private val WHITESPACE_REGEX = Regex("\\s+")
}
