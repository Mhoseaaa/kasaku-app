package id.kasaku.app.ingest.ai

import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class ValidatedBatch(
    val candidates: List<CandidateTx>,
    val rejectedCount: Int,
)

object ExtractionValidator {
    private const val MAX_AMOUNT_EXCLUSIVE = 1_000_000_000L
    private const val MAX_PAST_DAYS = 365L
    private const val MAX_FUTURE_DAYS = 1L

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val fencedJsonRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    fun parseAndValidate(
        rawJson: String,
        validCategoryNames: Set<String>,
        fallbackCategory: String,
        now: Instant = Instant.now(),
        zoneId: ZoneId = DefaultLedgerCalculator.JAKARTA_ZONE,
    ): ValidatedBatch {
        val cleaned = extractJsonPayload(rawJson)
        if (cleaned.isBlank()) return ValidatedBatch(emptyList(), 0)

        val root = runCatching { json.parseToJsonElement(cleaned) }.getOrNull()
            ?: return ValidatedBatch(emptyList(), 0)

        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> root["candidates"]?.jsonArray
                ?: root["transactions"]?.jsonArray
                ?: JsonArray(listOf(root))
            else -> return ValidatedBatch(emptyList(), 0)
        }

        val validCandidates = mutableListOf<CandidateTx>()
        var rejected = 0

        for (element in array) {
            val obj = element as? JsonObject
            if (obj == null) {
                rejected++
                continue
            }
            val parsed = validateCandidateObject(obj, validCategoryNames, fallbackCategory, now, zoneId)
            if (parsed == null) {
                rejected++
            } else {
                validCandidates += parsed
            }
        }

        return ValidatedBatch(validCandidates, rejected)
    }

    fun markPossibleDuplicates(
        candidates: List<CandidateTx>,
        existingTxs: List<Transaction>,
        wallets: List<Wallet>,
        now: Instant = Instant.now(),
        zoneId: ZoneId = DefaultLedgerCalculator.JAKARTA_ZONE,
    ): List<CandidateTx> {
        val activeTxs = existingTxs.filter { it.deletedAt == null }
        val walletById = wallets.associateBy { it.id }

        return candidates.map { candidate ->
            val candidateDate = (candidate.occurredAt ?: now).atZone(zoneId).toLocalDate()
            val hintedWalletIds = candidate.walletHint
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { hint ->
                    wallets.filter {
                        it.accountMask?.equals(hint, ignoreCase = true) == true ||
                            it.name.contains(hint, ignoreCase = true)
                    }.map { it.id }.toSet()
                }
                .orEmpty()

            val isDup = activeTxs.any { tx ->
                if (tx.amount != candidate.amount) return@any false
                if (tx.type != candidate.type) return@any false
                val txDate = Instant.ofEpochMilli(tx.occurredAtMillis).atZone(zoneId).toLocalDate()
                val dayDiff = kotlin.math.abs(ChronoUnit.DAYS.between(txDate, candidateDate))
                if (dayDiff > 1L) return@any false
                if (hintedWalletIds.isNotEmpty()) {
                    tx.walletId in hintedWalletIds
                } else {
                    walletById.containsKey(tx.walletId)
                }
            }
            candidate.copy(isPossibleDuplicate = isDup)
        }
    }

    private fun extractJsonPayload(raw: String): String {
        val trimmed = raw.trim()
        val match = fencedJsonRegex.find(trimmed)
        return match?.groupValues?.getOrNull(1)?.trim() ?: trimmed
    }

    private fun validateCandidateObject(
        obj: JsonObject,
        validCategoryNames: Set<String>,
        fallbackCategory: String,
        now: Instant,
        zoneId: ZoneId,
    ): CandidateTx? {
        val type = parseTxType(obj["type"]?.primitiveString()) ?: return null
        val amount = parseAmount(obj["amount"]) ?: return null
        if (amount <= 0L || amount >= MAX_AMOUNT_EXCLUSIVE) return null

        val rawDate = obj["date"]?.primitiveString() ?: obj["occurredAt"]?.primitiveString()
        val occurredAt = if (rawDate.isNullOrBlank()) {
            null
        } else {
            val parsedDate = parseDate(rawDate, zoneId)
            if (parsedDate != null) {
                val today = now.atZone(zoneId).toLocalDate()
                val candidateDay = parsedDate.atZone(zoneId).toLocalDate()
                if (candidateDay.isAfter(today.plusDays(MAX_FUTURE_DAYS)) ||
                    candidateDay.isBefore(today.minusDays(MAX_PAST_DAYS))
                ) {
                    return null
                }
            }
            parsedDate
        }

        val merchant = obj["merchant"]?.primitiveString()?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
        val rawCategory = obj["category"]?.primitiveString()?.trim()
            ?: obj["suggestedCategory"]?.primitiveString()?.trim()
        val matchedCategory = validCategoryNames.firstOrNull { it.equals(rawCategory, ignoreCase = true) }
            ?: fallbackCategory
        val walletHint = obj["walletHint"]?.primitiveString()?.trim()?.takeIf { it.isNotEmpty() }?.take(32)
        val confidence = (obj["confidence"] as? JsonPrimitive)?.floatOrNull?.coerceIn(0f, 1f) ?: 0.75f

        val items = (obj["items"] as? JsonArray)
            ?.mapNotNull { parseItem(it as? JsonObject) }
            .orEmpty()

        return CandidateTx(
            type = type,
            amount = amount,
            occurredAt = occurredAt,
            merchant = merchant,
            suggestedCategory = matchedCategory,
            walletHint = walletHint,
            items = items,
            confidence = confidence,
        )
    }

    private fun parseItem(obj: JsonObject?): CandidateItem? {
        obj ?: return null
        val name = obj["name"]?.primitiveString()?.trim()
            ?: obj["nameRaw"]?.primitiveString()?.trim()
            ?: return null
        if (name.isEmpty()) return null
        val qtyLabel = obj["qtyLabel"]?.primitiveString()?.trim().orEmpty()
        val contentQty = (obj["contentQty"] as? JsonPrimitive)?.doubleOrNull?.coerceAtLeast(0.0) ?: 0.0
        val contentUnit = obj["contentUnit"]?.primitiveString()?.trim().orEmpty().ifEmpty { "pcs" }
        val price = parseAmount(obj["price"]) ?: 0L
        return CandidateItem(
            nameRaw = name.take(100),
            qtyLabel = qtyLabel.take(40),
            contentQty = contentQty,
            contentUnit = contentUnit.take(16),
            price = price,
        )
    }

    private fun parseTxType(raw: String?): TxType? = when (raw?.trim()?.uppercase()) {
        "EXPENSE", "KELUAR", "DEBIT", "DB" -> TxType.EXPENSE
        "INCOME", "MASUK", "KREDIT", "CREDIT", "CR" -> TxType.INCOME
        "TRANSFER" -> TxType.TRANSFER
        null, "" -> TxType.EXPENSE
        else -> null
    }

    private fun parseAmount(el: JsonElement?): Long? {
        val prim = el as? JsonPrimitive ?: return null
        prim.longOrNull?.let { return it }
        prim.doubleOrNull?.let { if (it in 0.0..MAX_AMOUNT_EXCLUSIVE.toDouble()) return it.toLong() }
        return prim.contentOrNull?.let { Rupiah.parse(it) }
    }

    private fun parseDate(raw: String, zoneId: ZoneId): Instant? {
        val clean = raw.trim()
        runCatching { return Instant.parse(clean) }
        runCatching { return LocalDateTime.parse(clean).atZone(zoneId).toInstant() }
        runCatching { return LocalDate.parse(clean).atTime(12, 0).atZone(zoneId).toInstant() }
        return null
    }

    private fun JsonElement.primitiveString(): String? = (this as? JsonPrimitive)?.contentOrNull
}
