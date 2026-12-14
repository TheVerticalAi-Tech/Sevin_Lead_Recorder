package org.fossify.voicerecorder.helpers

import org.fossify.voicerecorder.models.LeadDraft

/**
 * Turns the text read from a business card into a [LeadDraft].
 *
 * Contact details are found in a fixed order so the rules do not clash: emails first, then
 * websites (on what is left), then phone numbers. Whatever remains is used for the name,
 * company and address.
 */
@Suppress("TooManyFunctions")
object BusinessCardParser {
    private enum class PhoneKind { MOBILE, LANDLINE, FAX, OTHER }

    private data class Phone(val number: String, val kind: PhoneKind)

    private val EMAIL_REGEX = Regex("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)*\\.[A-Za-z]{2,}")
    private val WEBSITE_REGEX = Regex(
        "(?i)^(?:(?:https?://|www\\.)[\\w-]+(?:\\.[\\w-]+)*\\.[a-z]{2,}(?:[/?#]\\S*)?" +
            "|(?:[\\w-]+\\.)+(?:co\\.in|org\\.in|net\\.in|ac\\.in|com|in|org|net|io|co|ai|app|dev|xyz|me|uk|us|" +
            "au|ca|info|biz|edu|gov)(?:/\\S*)?)$"
    )
    private const val TLD_PATTERN = "co\\.in|org\\.in|net\\.in|ac\\.in|com|in|org|net|io|co|ai|app|dev|xyz|me|uk|us|" +
        "au|ca|info|biz|edu|gov"
    private val WWW_SPACING_REGEX = Regex("(?i)\\bwww\\s*\\.\\s+")
    private val AT_SPACING_REGEX = Regex("([\\w.+-])\\s*@\\s*([\\w-])")
    private val SPLIT_WEB_DOMAIN_REGEX = Regex("(?i)(www\\.[\\w-]+(?:\\.[\\w-]+)*)\\s*\\.\\s*($TLD_PATTERN)\\b")
    private val SPLIT_EMAIL_DOMAIN_REGEX = Regex(
        "(?i)([\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)*)\\s*\\.\\s*($TLD_PATTERN)\\b"
    )
    private val ENDS_WITH_TLD_REGEX = Regex("(?i)\\.(?:$TLD_PATTERN)$")
    private val PHONE_REGEX = Regex("\\+?\\d[\\d\\s().-]{6,}\\d")
    private val WEBSITE_LABEL_REGEX = Regex("(?i)^(?:web(?:site)?|url|w)\\s*[:=]\\s*")
    private val FIELD_LABEL_REGEX = Regex(
        "(?i)(?<![\\w])(?:e-?mail|mail|web(?:site)?|mobile|mob|cell|whatsapp|telephone|tel|phone|ph|" +
            "office|off|fax|[metwf])\\s*[:=]"
    )
    private val MOBILE_LABEL_REGEX = Regex("(?i)(?<![\\w])(?:mobile|mob|cell|whatsapp|wa|m)\\s*[:=.\\-]?\\s*$")
    private val FAX_LABEL_REGEX = Regex("(?i)(?<![\\w])(?:fax|f)\\s*[:=.\\-]?\\s*$")
    private val ADDRESS_HINT_REGEX = Regex(
        "(?i)\\b(road|rd\\.?|street|st\\.?|avenue|ave\\.?|lane|nagar|colony|block|sector|district|pincode|\\d{6})\\b"
    )
    // a door number: "No.34", "No 34", "#12", a line starting with a number, or "New No.171" inside a line
    private val DOOR_NUMBER_REGEX = Regex("(?i)^\\s*#?\\s*\\d|\\bno\\s*[.:-]?\\s*\\d")
    private val COMPANY_HINT_REGEX = Regex(
        "(?i)\\b(pvt|ltd|limited|inc|corp|services|solutions|technologies|consulting|finance|group|" +
            "company|studios?|labs|enterprises|agency|media)\\b"
    )
    private val COUNTRY_HINT_REGEX = Regex(
        "(?i)\\b(india|united states|usa|uk|canada|australia|germany|france|singapore|uae|dubai|new zealand)\\b"
    )
    private val SEPARATOR_REGEX = Regex("[|@;:]")
    // a pincode here is 6 digits starting with 6, written as 600026, 600 026 or 600-026
    private val PINCODE_REGEX = Regex("(?<!\\d)6\\d{2}[\\s-]?\\d{3}(?!\\d)")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private const val TRAILING_PUNCTUATION = ".,;:)>"

    private const val INDIA_CODE = "91"
    private const val INDIA_NUMBER_LENGTH = 10
    private const val MIN_LOCAL_NUMBER_LENGTH = 6
    private const val MAX_NAME_LENGTH = 40
    private const val MAX_NAME_TOKENS = 4
    private const val SHORT_LOCATION_LENGTH = 30

    fun parse(text: String): LeadDraft {
        val lines = text.lines().map { repairContactSpacing(it.trim()) }.filter { it.isNotEmpty() }

        val email = lines.firstNotNullOfOrNull { EMAIL_REGEX.find(it) }?.value?.lowercase().orEmpty()
        val withoutEmails = lines.map { it.replace(EMAIL_REGEX, " ") }

        val website = normalizeWebsite(findWebsite(withoutEmails))
        val withoutWebsites = withoutEmails.map { removeWebsites(it) }

        val numbers = rankPhones(withoutWebsites.flatMap { findPhones(it) })

        // rows keep their commas so a street address reads naturally; leftover is used to find fields
        val rows = withoutWebsites
            .map { line ->
                line.replace(PHONE_REGEX, " ")
                    .replace(FIELD_LABEL_REGEX, " ")
                    .replace(SEPARATOR_REGEX, " ")
                    .replace(WHITESPACE_REGEX, " ")
                    .trim()
            }
            .filter { it.isNotBlank() }
        val leftover = rows.map { it.replace(',', ' ').replace(WHITESPACE_REGEX, " ").trim() }

        return buildDraft(rows, leftover, email, website, numbers)
    }

    private fun buildDraft(
        rows: List<String>,
        leftover: List<String>,
        email: String,
        website: String,
        numbers: List<String>
    ): LeadDraft {
        val company = leftover.firstOrNull { COMPANY_HINT_REGEX.containsMatchIn(it) }.orEmpty()
        val addressIndexes = leftover.indices.filter { leftover[it] != company && isAddressLine(leftover[it]) }
        val addressLines = addressIndexes.map { leftover[it] }
        val pincode = leftover.firstNotNullOfOrNull { PINCODE_REGEX.find(it) }?.value
            ?.filter { it.isDigit() }.orEmpty()
        val address = addressIndexes.joinToString(", ") { rows[it].trim(',', ' ') }
        val location = leftover.firstOrNull { COUNTRY_HINT_REGEX.containsMatchIn(it) }
            ?: addressLines.firstOrNull { it.length <= SHORT_LOCATION_LENGTH && !it.any { char -> char.isDigit() } }
            ?: ""
        val name = leftover.firstOrNull {
            it != company && it !in addressLines && looksLikePersonName(it)
        }.orEmpty()

        return LeadDraft(
            name = name,
            number = numbers.getOrElse(0) { "" },
            alternateNumber = numbers.getOrElse(1) { "" },
            pincode = pincode,
            email = email,
            website = website,
            location = location,
            address = address,
            company = company
        )
    }

    /** Mobile numbers first, then other numbers, then landlines. Fax numbers and repeats are dropped. */
    private fun rankPhones(phones: List<Phone>): List<String> {
        val usable = phones.filter { it.kind != PhoneKind.FAX }
        return listOf(PhoneKind.MOBILE, PhoneKind.OTHER, PhoneKind.LANDLINE)
            .flatMap { kind -> usable.filter { it.kind == kind } }
            .map { it.number }
            .distinct()
    }

    /**
     * Repairs the spacing that text recognition often adds inside emails and web addresses:
     * "info @ site.com", "www. site.com" and "www.site. com".
     */
    private fun repairContactSpacing(line: String): String {
        var repaired = AT_SPACING_REGEX.replace(line, "$1@$2")
        repaired = WWW_SPACING_REGEX.replace(repaired, "www.")
        repaired = joinSplitDomain(repaired, SPLIT_EMAIL_DOMAIN_REGEX)
        return joinSplitDomain(repaired, SPLIT_WEB_DOMAIN_REGEX)
    }

    /** Joins "name.tld" back together unless the address already ends with a known ending. */
    private fun joinSplitDomain(line: String, regex: Regex) = regex.replace(line) { match ->
        val start = match.groupValues[1]
        if (ENDS_WITH_TLD_REGEX.containsMatchIn(start)) match.value else start + "." + match.groupValues[2]
    }

    /** Host names are not case sensitive, so they are lower-cased; paths are left as they are. */
    private fun normalizeWebsite(website: String): String {
        val afterScheme = website.substringAfter("://", website)
        val scheme = website.removeSuffix(afterScheme)
        val slash = afterScheme.indexOf('/')
        val host = if (slash == -1) afterScheme else afterScheme.take(slash)
        val path = if (slash == -1) "" else afterScheme.drop(slash)
        return scheme.lowercase() + host.lowercase() + path
    }

    private fun cleanToken(token: String) = token.replace(WEBSITE_LABEL_REGEX, "")
        .trimStart { !it.isLetterOrDigit() }
        .trimEnd { it in TRAILING_PUNCTUATION }

    private fun isAddressLine(line: String) = ADDRESS_HINT_REGEX.containsMatchIn(line) ||
        PINCODE_REGEX.containsMatchIn(line) || DOOR_NUMBER_REGEX.containsMatchIn(line)

    private fun websiteTokens(line: String) = line.split(WHITESPACE_REGEX)
        .map { cleanToken(it) }
        .filter { it.isNotEmpty() && WEBSITE_REGEX.matches(it) }

    private fun findWebsite(lines: List<String>): String =
        lines.firstNotNullOfOrNull { websiteTokens(it).firstOrNull() }.orEmpty()

    private fun removeWebsites(line: String): String = line.split(WHITESPACE_REGEX)
        .filterNot { token ->
            val cleaned = cleanToken(token)
            cleaned.isNotEmpty() && WEBSITE_REGEX.matches(cleaned)
        }
        .joinToString(" ")

    /** Finds every phone number in a line and works out whether it is a mobile, landline or fax number. */
    private fun findPhones(line: String): List<Phone> {
        val phones = mutableListOf<Phone>()
        var previousEnd = 0
        for (match in PHONE_REGEX.findAll(line)) {
            val label = line.substring(previousEnd, match.range.first)
            previousEnd = match.range.last + 1
            val digits = match.value.filter { it.isDigit() }
            if (digits.length < MIN_LOCAL_NUMBER_LENGTH) {
                continue
            }

            val hasPlus = match.value.trimStart().startsWith("+")
            phones += Phone(normalize(digits, hasPlus), classify(digits, hasPlus, label))
        }

        return phones
    }

    private fun classify(digits: String, hasPlus: Boolean, label: String): PhoneKind {
        if (FAX_LABEL_REGEX.containsMatchIn(label)) {
            return PhoneKind.FAX
        }

        if (MOBILE_LABEL_REGEX.containsMatchIn(label)) {
            return PhoneKind.MOBILE
        }

        return when {
            hasPlus && digits.startsWith(INDIA_CODE) -> indianKind(digits.removePrefix(INDIA_CODE))
            hasPlus -> PhoneKind.OTHER
            digits.startsWith("0") -> indianKind(digits.removePrefix("0"))
            else -> indianKind(digits)
        }
    }

    private fun indianKind(national: String) =
        if (national.length == INDIA_NUMBER_LENGTH && national.first() in '6'..'9') {
            PhoneKind.MOBILE
        } else {
            PhoneKind.LANDLINE
        }

    private fun normalize(digits: String, hasPlus: Boolean): String {
        val national = if (hasPlus || !digits.startsWith("0")) digits else digits.removePrefix("0")
        return when {
            hasPlus -> "+$digits"
            national.length == INDIA_NUMBER_LENGTH && national.first() in '6'..'9' -> "+$INDIA_CODE$national"
            else -> digits
        }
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
}
