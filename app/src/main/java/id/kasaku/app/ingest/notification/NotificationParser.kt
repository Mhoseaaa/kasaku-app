package id.kasaku.app.ingest.notification

import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.TxType
import java.security.MessageDigest
import java.time.Instant

data class ParsedNotification(
    val type: TxType,
    val amount: Long,
    val merchant: String?,
    val accountMask: String?,
    val postedAt: Instant,
    val sourceRef: String,
    val rawText: String,
)

interface NotificationParser {
    val packages: Set<String>
    fun parse(
        packageName: String,
        title: String?,
        text: String?,
        postedAt: Instant,
    ): ParsedNotification?
}

object NotificationParserRegistry {
    private val ignoreKeywords = Regex(
        "\\b(OTP|KODE\\s+VERIFIKASI|VERIFIKASI|PROMO|DISKON|VOUCHER|CASHBACK\\s+HINGGA|KLAIM|UP\\s+TO)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val amountRegex = Regex(
        "(?:Rp|IDR)\\.?\\s*(\\d{1,3}(?:[.,]\\d{3})*(?:,\\d{2})?|\\d{3,9})\\b",
        RegexOption.IGNORE_CASE,
    )
    private val maskRegex = Regex(
        "(?:Rek\\.?|Rekening|\\*{2,}|No\\.?)\\s*(\\d{4})\\b",
        RegexOption.IGNORE_CASE,
    )
    private val incomeRegex = Regex(
        "\\b(MASUK|DANA\\s+MASUK|UANG\\s+MASUK|BERTAMBAH|TERIMA|MENERIMA|DITERIMA|TRANSFER\\s+MASUK|KREDIT|CREDIT|CR|TOP\\s*UP\\s+MASUK)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val expenseRegex = Regex(
        "\\b(PEMBAYARAN|BAYAR|BELI|KELUAR|DEBIT|DB|QRIS|TRANSFER\\s+KE|DANA\\s+KELUAR|BERHASIL\\s+KE|TARIK)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val merchantAfterKeywordRegex = Regex(
        "(?:\\b(?:di|ke|dari)\\s+)([A-Za-z0-9][A-Za-z0-9 .&'\\-]{1,48}?)(?=\\s+(?:dari|ke|pakai|menggunakan|via|sebesar|berhasil|pada|rek)\\b|[.,!]|$)",
        RegexOption.IGNORE_CASE,
    )

    val supportedPackages: List<Pair<String, String>> = listOf(
        "com.bca.mybca.omni.android" to "myBCA",
        "com.bca" to "BCA mobile",
        "com.gojek.app" to "GoPay / Gojek",
        "id.dana" to "DANA",
        "ovo.id" to "OVO",
        "com.shopeepay.id" to "ShopeePay",
        "com.shopee.id" to "Shopee",
    )

    fun parse(
        packageName: String,
        title: String?,
        text: String?,
        postedAt: Instant,
    ): ParsedNotification? {
        val cleanTitle = title.orEmpty().trim()
        val cleanText = text.orEmpty().trim()
        val combined = listOf(cleanTitle, cleanText).filter { it.isNotEmpty() }.joinToString(" - ")
        if (combined.isBlank() || ignoreKeywords.containsMatchIn(combined)) {
            return null
        }

        val amount = amountRegex.findAll(combined)
            .mapNotNull { Rupiah.parse(it.groupValues[1]) }
            .firstOrNull { it in 100L until 1_000_000_000L }
            ?: return null

        val hasIncome = incomeRegex.containsMatchIn(combined)
        val hasExpense = expenseRegex.containsMatchIn(combined)
        val type = when {
            hasIncome && !hasExpense -> TxType.INCOME
            hasExpense && !hasIncome -> TxType.EXPENSE
            hasIncome && incomeRegex.containsMatchIn(cleanTitle) -> TxType.INCOME
            hasExpense -> TxType.EXPENSE
            else -> return null
        }

        val mask = maskRegex.find(combined)?.groupValues?.getOrNull(1)
        val merchant = extractMerchant(cleanText, cleanTitle, packageName)
        val sourceRef = computeSourceRef(packageName, postedAt.toEpochMilli(), cleanTitle, cleanText)

        return ParsedNotification(
            type = type,
            amount = amount,
            merchant = merchant,
            accountMask = mask,
            postedAt = postedAt,
            sourceRef = sourceRef,
            rawText = combined.take(500),
        )
    }

    fun computeSourceRef(
        packageName: String,
        postedAtMillis: Long,
        title: String?,
        text: String?,
    ): String {
        val bucket = postedAtMillis / 60_000L
        val raw = "${packageName.trim()}|$bucket|${title.orEmpty().trim()}|${text.orEmpty().trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun extractMerchant(text: String, title: String, packageName: String): String? {
        val match = merchantAfterKeywordRegex.findAll(text)
            .map { it.groupValues[1].trim() }
            .firstOrNull { candidate ->
                !candidate.startsWith("Rek", ignoreCase = true) &&
                    !candidate.startsWith("Rp", ignoreCase = true) &&
                    candidate.any { it.isLetter() }
            }
        if (!match.isNullOrBlank()) return match.take(64)

        val fallbackLabel = supportedPackages.firstOrNull { it.first == packageName }?.second
        return title.takeIf { it.isNotBlank() && !amountRegex.containsMatchIn(it) }?.take(64)
            ?: fallbackLabel
    }
}
