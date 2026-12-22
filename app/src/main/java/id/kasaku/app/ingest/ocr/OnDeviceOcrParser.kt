package id.kasaku.app.ingest.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.ingest.ai.CandidateTx
import id.kasaku.app.ingest.ai.ImageHint
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object OnDeviceOcrParser {
    private val maskRegex = Regex("(?:Rek\\.?|BCA|Xpresi|Tahapan|\\*{2,}|No\\.?)\\s*(\\d{4})\\b", RegexOption.IGNORE_CASE)
    private val dateSlashRegex = Regex("\\b(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?\\b")
    private val amountRegex = Regex("(?:(?:Rp|IDR)\\.?\\s*)?(\\d{1,3}(?:[.,]\\d{3})+(?:,\\d{2})?|\\d{4,9})\\b", RegexOption.IGNORE_CASE)
    private val formattedCurrencyRegex = Regex("(?:Rp|IDR)\\.?\\s*\\d|\\d{1,3}(?:[.,]\\d{3})+", RegexOption.IGNORE_CASE)
    private val totalLabelRegex = Regex("\\b(TOTAL|GRAND\\s*TOTAL|TOTAL\\s*BAYAR|TOTAL\\s*BELANJA|NETTO|JUMLAH|BAYAR|TAGIHAN|CARD|QRIS|DEBIT)\\b", RegexOption.IGNORE_CASE)
    private val subtotalLabelRegex = Regex("\\bSUB\\s*TOTAL\\b", RegexOption.IGNORE_CASE)
    private val ignoreReceiptLineRegex = Regex(
        "\\b(KEMBALI|CHANGE|TUNAI|CASH|PPN|TAX|DISKON|TELP|TLP|PHONE|WA|HP|NPWP|NOMER|NOMOR|SERI|UNDIAN|PERIODE|REF|REFF|APPROVAL|TRACE|AUTH|PELANGGAN)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val phoneOrIdLineRegex = Regex(
        "\\b(?:TELP|TLP|WA|HP|NPWP|NOMER|NOMOR|NO\\.?\\s*SERI|UNDIAN|PERIODE|REF|REFF)\\b|08\\d{7,}|\\(\\d{3,4}\\)\\s*\\d{5,}",
        RegexOption.IGNORE_CASE,
    )
    private val incomeHintRegex = Regex("\\b(CR|KREDIT|CREDIT|MASUK|DITERIMA|TERIMA|TOP\\s*UP\\s*DARI|TRANSFER\\s+DARI)\\b", RegexOption.IGNORE_CASE)
    private val expenseHintRegex = Regex("\\b(DB|DEBIT|KELUAR|QRIS|PEMBAYARAN|BAYAR|BELI|TRANSFER\\s+KE|KE\\s+[A-Z])\\b", RegexOption.IGNORE_CASE)
    private val merchantNoiseRegex = Regex(
        "(?:\\b(?:TELP|TLP|PHONE|HP|WA|NPWP|JALAN|STRUK|KASIR|RECEIPT|NOTA|INVOICE)\\b|\\b(?:JL|NO)\\.?\\s)",
        RegexOption.IGNORE_CASE,
    )

    fun parse(
        rawText: String,
        hint: ImageHint,
        now: Instant = Instant.now(),
        zoneId: ZoneId = DefaultLedgerCalculator.JAKARTA_ZONE,
    ): List<CandidateTx> {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        val globalMask = maskRegex.find(rawText)?.groupValues?.getOrNull(1)
        val today = now.atZone(zoneId).toLocalDate()

        if (hint == ImageHint.BANK_MUTATION || hint == ImageHint.EWALLET_HISTORY || looksLikeMutationList(lines)) {
            val rows = parseMutationLines(lines, globalMask, today, zoneId)
            if (rows.isNotEmpty()) return rows
        }

        return parseSingleReceipt(lines, rawText, globalMask, today, zoneId)
    }

    private fun looksLikeMutationList(lines: List<String>): Boolean {
        val mutationSignalLines = lines.count { line ->
            (incomeHintRegex.containsMatchIn(line) || expenseHintRegex.containsMatchIn(line)) &&
                amountRegex.containsMatchIn(line)
        }
        return mutationSignalLines >= 2
    }

    private fun parseMutationLines(
        lines: List<String>,
        globalMask: String?,
        today: LocalDate,
        zoneId: ZoneId,
    ): List<CandidateTx> {
        val out = mutableListOf<CandidateTx>()
        for (line in lines) {
            val hasDb = expenseHintRegex.containsMatchIn(line)
            val hasCr = incomeHintRegex.containsMatchIn(line)
            val hasDate = dateSlashRegex.containsMatchIn(line)
            if (!hasDb && !hasCr && !hasDate) continue

            val amount = extractAmountsFromLine(line).lastOrNull { it in 100L until 1_000_000_000L } ?: continue
            val type = when {
                hasCr && !hasDb -> TxType.INCOME
                hasDb -> TxType.EXPENSE
                else -> TxType.EXPENSE
            }
            val occurredAt = extractDate(line, today, zoneId)
            val merchant = cleanMutationMerchant(line)
            out += CandidateTx(
                type = type,
                amount = amount,
                occurredAt = occurredAt,
                merchant = merchant,
                walletHint = maskRegex.find(line)?.groupValues?.getOrNull(1) ?: globalMask,
                confidence = 0.65f,
                rawText = line,
            )
        }
        return out
    }

    private fun parseSingleReceipt(
        lines: List<String>,
        rawText: String,
        globalMask: String?,
        today: LocalDate,
        zoneId: ZoneId,
    ): List<CandidateTx> {
        val totalAmounts = mutableListOf<Long>()
        val subtotalAmounts = mutableListOf<Long>()
        for (i in lines.indices) {
            val line = lines[i]
            if (phoneOrIdLineRegex.containsMatchIn(line)) continue
            val isSubtotal = subtotalLabelRegex.containsMatchIn(line)
            if (isSubtotal && !ignoreReceiptLineRegex.containsMatchIn(line)) {
                val onLine = extractAmountsFromLine(line, requireCurrencyFormatForLarge = true)
                subtotalAmounts += if (onLine.isNotEmpty()) {
                    onLine
                } else {
                    lines.getOrNull(i + 1)
                        ?.takeUnless { ignoreReceiptLineRegex.containsMatchIn(it) || phoneOrIdLineRegex.containsMatchIn(it) }
                        ?.let { extractAmountsFromLine(it, requireCurrencyFormatForLarge = true) }
                        .orEmpty()
                }
            } else if (totalLabelRegex.containsMatchIn(line) && !ignoreReceiptLineRegex.containsMatchIn(line)) {
                val onLine = extractAmountsFromLine(line, requireCurrencyFormatForLarge = true)
                if (onLine.isNotEmpty()) {
                    totalAmounts += onLine
                } else {
                    val nextLine = lines.getOrNull(i + 1)
                    if (nextLine != null && !ignoreReceiptLineRegex.containsMatchIn(nextLine) && !phoneOrIdLineRegex.containsMatchIn(nextLine)) {
                        totalAmounts += extractAmountsFromLine(nextLine, requireCurrencyFormatForLarge = true)
                    }
                }
            }
        }

        val candidateAmount = totalAmounts.maxOrNull()
            ?: subtotalAmounts.maxOrNull()
            ?: lines
                .filterNot { ignoreReceiptLineRegex.containsMatchIn(it) || phoneOrIdLineRegex.containsMatchIn(it) }
                .flatMap { extractAmountsFromLine(it, requireCurrencyFormatForLarge = true) }
                .filter { it in 500L until 1_000_000_000L }
                .maxOrNull()
            ?: return emptyList()

        val merchant = lines.firstOrNull { line ->
            !dateSlashRegex.containsMatchIn(line) &&
                !amountRegex.matches(line) &&
                !merchantNoiseRegex.containsMatchIn(line) &&
                line.any { it.isLetter() }
        }?.take(80)
            ?: lines.firstOrNull { line ->
                !dateSlashRegex.containsMatchIn(line) &&
                    !amountRegex.matches(line) &&
                    line.any { it.isLetter() }
            }?.take(80)

        val date = lines.firstNotNullOfOrNull { extractDate(it, today, zoneId) }
        val isIncome = incomeHintRegex.containsMatchIn(rawText) && !expenseHintRegex.containsMatchIn(rawText)

        return listOf(
            CandidateTx(
                type = if (isIncome) TxType.INCOME else TxType.EXPENSE,
                amount = candidateAmount,
                occurredAt = date,
                merchant = merchant,
                walletHint = globalMask,
                confidence = 0.6f,
                rawText = rawText.take(500),
            ),
        )
    }

    private fun extractAmountsFromLine(
        line: String,
        requireCurrencyFormatForLarge: Boolean = false,
    ): List<Long> {
        val lineWithoutDates = dateSlashRegex.replace(line, " ")
        return amountRegex.findAll(lineWithoutDates)
            .mapNotNull { match ->
                val raw = match.value
                val parsed = Rupiah.parse(raw) ?: return@mapNotNull null
                if (requireCurrencyFormatForLarge && parsed >= 1_000_000L && !formattedCurrencyRegex.containsMatchIn(raw)) {
                    // Reject unformatted long digit runs (phone numbers, barcode/receipt serials).
                    return@mapNotNull null
                }
                parsed
            }
            .filter { it > 0L }
            .toList()
    }

    private fun extractDate(line: String, today: LocalDate, zoneId: ZoneId): Instant? {
        val m = dateSlashRegex.find(line) ?: return null
        val day = m.groupValues[1].toIntOrNull() ?: return null
        val month = m.groupValues[2].toIntOrNull() ?: return null
        val yearRaw = m.groupValues[3]
        val year = when {
            yearRaw.isEmpty() -> today.year
            yearRaw.length == 2 -> 2000 + (yearRaw.toIntOrNull() ?: return null)
            else -> yearRaw.toIntOrNull() ?: return null
        }
        return runCatching {
            LocalDate.of(year, month, day).atTime(12, 0).atZone(zoneId).toInstant()
        }.getOrNull()
    }

    private fun cleanMutationMerchant(line: String): String? {
        var cleaned = dateSlashRegex.replace(line, " ")
        cleaned = amountRegex.replace(cleaned, " ")
        cleaned = cleaned.replace(Regex("\\b(DB|CR|IDR|RP)\\b", RegexOption.IGNORE_CASE), " ")
        return cleaned.replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }?.take(80)
    }
}

class MlKitTextRecognizer {
    suspend fun recognizeUri(context: Context, uri: Uri): String? {
        return runCatching {
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.use { client ->
                client.process(image).await().text
            }
        }.getOrNull()
    }
}
