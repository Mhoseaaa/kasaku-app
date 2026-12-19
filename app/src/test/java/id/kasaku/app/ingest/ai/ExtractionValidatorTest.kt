package id.kasaku.app.ingest.ai

import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ExtractionValidatorTest {

    private val referenceNow = Instant.parse("2026-12-18T10:00:00Z")
    private val validCategories = setOf("Makanan & Minuman", "Bahan Baku", "Kemasan", "Lainnya")

    @Test
    fun parseAndValidate_parsesMarkdownFencedJsonArrayWithIncomeAndExpenseAndItems() {
        val raw = """
            ```json
            [
              {
                "type": "EXPENSE",
                "amount": 331200,
                "date": "2026-12-18",
                "merchant": "Toko Kue Jaya",
                "category": "Bahan Baku",
                "walletHint": "5661",
                "confidence": 0.93,
                "items": [
                  { "name": "Wijsman", "qtyLabel": "1 kg", "contentQty": 1000.0, "contentUnit": "gr", "price": 331200 }
                ]
              },
              {
                "type": "INCOME",
                "amount": 250000,
                "date": "2026-12-17",
                "merchant": "Transfer Ibu Guru",
                "category": "Kategori Aneh",
                "walletHint": "5661",
                "confidence": 0.88,
                "items": []
              }
            ]
            ```
        """.trimIndent()

        val result = ExtractionValidator.parseAndValidate(
            rawJson = raw,
            validCategoryNames = validCategories,
            fallbackCategory = "Lainnya",
            now = referenceNow,
        )

        assertEquals(2, result.candidates.size)
        assertEquals(0, result.rejectedCount)

        val first = result.candidates[0]
        assertEquals(TxType.EXPENSE, first.type)
        assertEquals(331_200L, first.amount)
        assertEquals("Toko Kue Jaya", first.merchant)
        assertEquals("Bahan Baku", first.suggestedCategory)
        assertEquals("5661", first.walletHint)
        assertEquals(1, first.items.size)
        assertEquals("Wijsman", first.items[0].nameRaw)
        assertEquals(1000.0, first.items[0].contentQty, 0.01)

        val second = result.candidates[1]
        assertEquals(TxType.INCOME, second.type)
        assertEquals(250_000L, second.amount)
        assertEquals("Lainnya", second.suggestedCategory)
    }

    @Test
    fun parseAndValidate_rejectsOutOfBoundsAmountAndInvalidDates() {
        val raw = """
            {
              "candidates": [
                { "type": "EXPENSE", "amount": 0, "date": "2026-12-18", "merchant": "Zero" },
                { "type": "EXPENSE", "amount": 1500000000, "date": "2026-12-18", "merchant": "Billion" },
                { "type": "EXPENSE", "amount": 50000, "date": "2027-02-01", "merchant": "Future" },
                { "type": "EXPENSE", "amount": 50000, "date": "2024-01-01", "merchant": "TooOld" },
                { "type": "EXPENSE", "amount": 61000, "date": "2026-12-18", "merchant": "Bakso Kota" }
              ]
            }
        """.trimIndent()

        val result = ExtractionValidator.parseAndValidate(
            rawJson = raw,
            validCategoryNames = validCategories,
            fallbackCategory = "Lainnya",
            now = referenceNow,
        )

        assertEquals(1, result.candidates.size)
        assertEquals(4, result.rejectedCount)
        assertEquals("Bakso Kota", result.candidates[0].merchant)
        assertEquals(61_000L, result.candidates[0].amount)
    }

    @Test
    fun parseAndValidate_futureDateBeyondTwoDays_nullsOrRejectsPredictably() {
        val raw = """
            [
              { "type": "EXPENSE", "amount": 45000, "date": "not-a-date", "merchant": "Warung" }
            ]
        """.trimIndent()

        val result = ExtractionValidator.parseAndValidate(
            rawJson = raw,
            validCategoryNames = validCategories,
            fallbackCategory = "Lainnya",
            now = referenceNow,
        )

        assertEquals(1, result.candidates.size)
        assertNull(result.candidates[0].occurredAt)
    }

    @Test
    fun markPossibleDuplicates_flagsMatchingAmountAndWalletWithinOneDay() {
        val wallets = listOf(
            Wallet(
                id = "w-bca",
                bookId = "book-biz",
                name = "Rekening Usaha",
                bankLabel = "BCA",
                accountMask = "5661",
                openingBalance = 0L,
                openingDate = LocalDate.of(2026, 12, 18),
                isArchived = false,
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        val existing = listOf(
            Transaction(
                id = "tx-1",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                source = TxSource.MANUAL,
                walletId = "w-bca",
                bookId = "book-biz",
                amount = 61_000L,
                occurredAtMillis = Instant.parse("2026-12-17T08:00:00Z").toEpochMilli(),
                merchant = "Bakso Kota",
                capitalEffect = CapitalEffect.NONE,
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        val candidates = listOf(
            CandidateTx(
                type = TxType.EXPENSE,
                amount = 61_000L,
                occurredAt = Instant.parse("2026-12-18T08:00:00Z"),
                merchant = "BAKSO KOTA",
                suggestedCategory = "Makanan & Minuman",
                walletHint = "5661",
                confidence = 0.9f,
            ),
            CandidateTx(
                type = TxType.INCOME,
                amount = 150_000L,
                occurredAt = Instant.parse("2026-12-18T09:00:00Z"),
                merchant = "Koh Daniel",
                suggestedCategory = "Lainnya",
                walletHint = "5661",
                confidence = 0.9f,
            ),
        )

        val marked = ExtractionValidator.markPossibleDuplicates(
            candidates = candidates,
            existingTxs = existing,
            wallets = wallets,
            now = referenceNow,
        )

        assertTrue(marked[0].isPossibleDuplicate)
        assertFalse(marked[1].isPossibleDuplicate)
    }
}
