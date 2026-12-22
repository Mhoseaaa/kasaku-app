package id.kasaku.app.ui.production

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

internal fun formatQty(value: Double): String {
    val rounded = (value * 100.0).roundToLong() / 100.0
    val safe = if (abs(rounded) < 0.005) 0.0 else rounded
    return if (safe % 1.0 == 0.0) {
        safe.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", safe).trimEnd('0').trimEnd('.')
    }
}

internal fun isGramUnit(unit: String): Boolean {
    val clean = unit.trim()
    return clean.equals("gr", ignoreCase = true) ||
        clean.equals("g", ignoreCase = true) ||
        clean.equals("gram", ignoreCase = true)
}

/**
 * Formats quantities for display, auto-converting gram values >= 1000gr (or <= -1000gr)
 * into kilograms with up to 2 decimal places (e.g. `1040 gr` -> `1.04 kg`, `1000 gr` -> `1 kg`).
 */
internal fun formatQtyWithUnit(value: Double, unit: String): String {
    val cleanUnit = unit.trim()
    if (isGramUnit(cleanUnit) && abs(value) >= 1000.0) {
        return "${formatQty(value / 1000.0)} kg"
    }
    return if (cleanUnit.isEmpty()) formatQty(value) else "${formatQty(value)} $cleanUnit"
}

internal fun formatSignedQtyWithUnit(value: Double, unit: String): String {
    val absFormatted = formatQtyWithUnit(abs(value), unit)
    return when {
        value > 0.0001 -> "+$absFormatted"
        value < -0.0001 -> "-$absFormatted"
        else -> formatQtyWithUnit(0.0, unit)
    }
}
