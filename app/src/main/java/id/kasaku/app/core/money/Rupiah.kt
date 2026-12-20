package id.kasaku.app.core.money

import java.math.BigInteger
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

/**
 * Formatting and parsing utilities for whole-rupiah [Long] amounts.
 */
object Rupiah {

    private val currencyPrefixRegex = Regex("^(?:rp\\.?|idr)\\s*", RegexOption.IGNORE_CASE)
    private val digitsOnlyRegex = Regex("^\\d+$")
    private val dotThousandsRegex = Regex("^\\d{1,3}(\\.\\d{3})+$")
    private val commaThousandsRegex = Regex("^\\d{1,3}(,\\d{3})+$")
    private val commaDecimalRegex = Regex("^(\\d+),(\\d{1,2})$")
    private val dotDecimalRegex = Regex("^(\\d+)\\.(\\d{1,2})$")
    private val oneOrTwoDigitsRegex = Regex("^\\d{1,2}$")

    private fun newFormatter(): DecimalFormat {
        val symbols = DecimalFormatSymbols().apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        return DecimalFormat("#,##0", symbols)
    }

    /**
     * Formats a whole-rupiah [amount] using Indonesian dot thousands separators (e.g. `Rp 1.559.421`).
     */
    fun format(amount: Long, showSign: Boolean = false): String {
        val absValue = BigInteger.valueOf(amount).abs()
        val formattedDigits = newFormatter().format(absValue)
        val prefix = when {
            amount < 0L -> "-Rp "
            amount > 0L && showSign -> "+Rp "
            else -> "Rp "
        }
        return "$prefix$formattedDigits"
    }

    /**
     * Parses a user-entered or OCR-extracted rupiah string into non-negative whole rupiah.
     * Returns `null` for blank, negative, malformed, or overflowing inputs.
     */
    fun parse(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || '-' in trimmed) return null

        val stripped = trimmed.replace(currencyPrefixRegex, "").trim()
        if (stripped.isEmpty()) return null

        return when {
            digitsOnlyRegex.matches(stripped) -> stripped.toLongOrNull()
            '.' in stripped && ',' in stripped -> parseMixedSeparators(stripped)
            ',' in stripped -> parseCommaOnly(stripped)
            '.' in stripped -> parseDotOnly(stripped)
            else -> null
        }
    }

    private fun parseMixedSeparators(value: String): Long? {
        val lastDot = value.lastIndexOf('.')
        val lastComma = value.lastIndexOf(',')
        return if (lastComma > lastDot) {
            val parts = value.split(',')
            if (parts.size != 2) return null
            val intPart = parts[0]
            val decPart = parts[1]
            if (!oneOrTwoDigitsRegex.matches(decPart)) return null
            if (!dotThousandsRegex.matches(intPart) && !digitsOnlyRegex.matches(intPart)) return null
            intPart.replace(".", "").toLongOrNull()
        } else {
            val parts = value.split('.')
            if (parts.size != 2) return null
            val intPart = parts[0]
            val decPart = parts[1]
            if (!oneOrTwoDigitsRegex.matches(decPart)) return null
            if (!commaThousandsRegex.matches(intPart) && !digitsOnlyRegex.matches(intPart)) return null
            intPart.replace(",", "").toLongOrNull()
        }
    }

    private fun parseCommaOnly(value: String): Long? {
        if (commaThousandsRegex.matches(value)) {
            return value.replace(",", "").toLongOrNull()
        }
        val decimalMatch = commaDecimalRegex.matchEntire(value) ?: return null
        return decimalMatch.groupValues[1].toLongOrNull()
    }

    private fun parseDotOnly(value: String): Long? {
        if (dotThousandsRegex.matches(value)) {
            return value.replace(".", "").toLongOrNull()
        }
        val decimalMatch = dotDecimalRegex.matchEntire(value) ?: return null
        return decimalMatch.groupValues[1].toLongOrNull()
    }
}
