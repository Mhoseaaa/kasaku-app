package id.kasaku.app.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

object IndonesianFormatters {
    private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val LOCALE_ID: Locale = Locale("id", "ID")
    private val LOCALE_EN: Locale = Locale.ENGLISH

    fun localeFor(language: AppLanguage): Locale = when (language) {
        AppLanguage.ID -> LOCALE_ID
        AppLanguage.EN -> LOCALE_EN
    }

    fun fullMonthName(
        month: Month,
        language: AppLanguage = AppLanguage.ID,
    ): String = when (language) {
        AppLanguage.ID -> when (month) {
            Month.JANUARY -> "Januari"
            Month.FEBRUARY -> "Februari"
            Month.MARCH -> "Maret"
            Month.APRIL -> "April"
            Month.MAY -> "Mei"
            Month.JUNE -> "Juni"
            Month.JULY -> "Juli"
            Month.AUGUST -> "Agustus"
            Month.SEPTEMBER -> "September"
            Month.OCTOBER -> "Oktober"
            Month.NOVEMBER -> "November"
            Month.DECEMBER -> "Desember"
        }
        AppLanguage.EN -> month.getDisplayName(TextStyle.FULL, localeFor(language))
    }

    fun shortMonthName(
        month: Month,
        language: AppLanguage = AppLanguage.ID,
    ): String = when (language) {
        AppLanguage.ID -> when (month) {
            Month.JANUARY -> "Jan"
            Month.FEBRUARY -> "Feb"
            Month.MARCH -> "Mar"
            Month.APRIL -> "Apr"
            Month.MAY -> "Mei"
            Month.JUNE -> "Jun"
            Month.JULY -> "Jul"
            Month.AUGUST -> "Agu"
            Month.SEPTEMBER -> "Sep"
            Month.OCTOBER -> "Okt"
            Month.NOVEMBER -> "Nov"
            Month.DECEMBER -> "Des"
        }
        AppLanguage.EN -> month.getDisplayName(TextStyle.SHORT, localeFor(language))
    }

    fun shortDayName(
        dayOfWeek: DayOfWeek,
        language: AppLanguage = AppLanguage.ID,
    ): String = when (language) {
        AppLanguage.ID -> when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Sen"
            DayOfWeek.TUESDAY -> "Sel"
            DayOfWeek.WEDNESDAY -> "Rab"
            DayOfWeek.THURSDAY -> "Kam"
            DayOfWeek.FRIDAY -> "Jum"
            DayOfWeek.SATURDAY -> "Sab"
            DayOfWeek.SUNDAY -> "Min"
        }
        AppLanguage.EN -> dayOfWeek.getDisplayName(TextStyle.SHORT, localeFor(language))
    }

    fun formatMonthYear(
        yearMonth: YearMonth,
        language: AppLanguage = AppLanguage.ID,
    ): String = "${fullMonthName(yearMonth.month, language)} ${yearMonth.year}"

    fun formatShortMonthYear(
        yearMonth: YearMonth,
        language: AppLanguage = AppLanguage.ID,
    ): String = "${shortMonthName(yearMonth.month, language)} ${yearMonth.year}"

    fun formatDate(
        date: LocalDate,
        language: AppLanguage = AppLanguage.ID,
    ): String = "${date.dayOfMonth} ${fullMonthName(date.month, language)} ${date.year}"

    fun formatShortDate(
        millis: Long,
        language: AppLanguage = AppLanguage.ID,
    ): String {
        val dt = Instant.ofEpochMilli(millis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
        return "${dt.dayOfMonth} ${shortMonthName(dt.month, language)} ${dt.year}"
    }

    fun formatShortDateTime(
        millis: Long,
        language: AppLanguage = AppLanguage.ID,
    ): String {
        val dt = Instant.ofEpochMilli(millis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
        return "${dt.dayOfMonth} ${shortMonthName(dt.month, language)} · ${TIME_FORMATTER.format(dt)}"
    }

    fun formatCompactRupiah(
        amount: Long,
        language: AppLanguage = AppLanguage.ID,
    ): String {
        val magnitude = abs(amount)
        val millionSuffix = if (language == AppLanguage.EN) "M" else "jt"
        val thousandSuffix = if (language == AppLanguage.EN) "K" else "rb"
        return when {
            magnitude >= 1_000_000L -> {
                val jt = magnitude / 100_000L
                if (jt % 10L == 0L) "${jt / 10}$millionSuffix" else "${jt / 10}.${jt % 10}$millionSuffix"
            }
            magnitude >= 1_000L -> "${magnitude / 1_000L}$thousandSuffix"
            else -> magnitude.toString()
        }
    }
}

/**
 * Formats an integer digit string (with optional leading '-') using Indonesian dot separators.
 * Example: "100000" -> "100.000", "-100000" -> "-2.436.421".
 */
fun formatDigitsWithDots(raw: String): String {
    if (raw.isEmpty()) return ""
    val negative = raw.startsWith('-')
    val digits = raw.filter { it.isDigit() }
    if (digits.isEmpty()) return if (negative) "-" else ""
    val grouped = buildString(digits.length + digits.length / 3) {
        val len = digits.length
        for (i in 0 until len) {
            append(digits[i])
            val remaining = len - i - 1
            if (remaining > 0 && remaining % 3 == 0) append('.')
        }
    }
    return if (negative) "-$grouped" else grouped
}

/**
 * VisualTransformation that renders numeric input with Indonesian thousand dots (100000 -> 100.000)
 * while keeping the underlying state as raw digits.
 */
class RupiahThousandVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        val formatted = formatDigitsWithDots(original)
        val origToTrans = IntArray(original.length + 1)
        val transToOrig = IntArray(formatted.length + 1)

        var origIdx = 0
        var transIdx = 0
        while (origIdx < original.length && transIdx < formatted.length) {
            origToTrans[origIdx] = transIdx
            if (formatted[transIdx] == '.' && original[origIdx] != '.') {
                transToOrig[transIdx] = origIdx
                transIdx++
            } else {
                transToOrig[transIdx] = origIdx
                origIdx++
                transIdx++
            }
        }
        for (i in origIdx..original.length) origToTrans[i] = formatted.length
        for (j in transIdx..formatted.length) transToOrig[j] = original.length

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                origToTrans[offset.coerceIn(0, original.length)]

            override fun transformedToOriginal(offset: Int): Int =
                transToOrig[offset.coerceIn(0, formatted.length)]
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}
