package id.kasaku.app.domain.ledger

import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.FundingPocket
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EquipmentCapitalTest {

    private val bizBook = Book(
        id = "book-biz",
        name = "Usaha",
        kind = BookKind.BUSINESS,
        equipmentCapitalTarget = 500_000L,
        capitalRefillBps = 3_000,
    )

    private val bizWallet = Wallet(
        id = "wal-biz",
        bookId = "book-biz",
        name = "Kas Usaha",
        openingDate = LocalDate.of(2026, 12, 1),
    )

    @Test
    fun `equipment over capital borrows from operating and paid orders refill 30 percent of HPP only`() {
        val txs = listOf(
            // 1. Buy oven Rp 700,000 from Capital (exceeds Rp 500,000 -> Rp 200,000 borrowed from operating)
            Transaction(
                id = "tx-1",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "wal-biz",
                bookId = "book-biz",
                amount = 700_000L,
                occurredAtMillis = 1_000L,
                fundingPocket = FundingPocket.CAPITAL,
            ),
            // 2. Paid order income Rp 250,000 with HPP Rp 100,000 -> 30% of Rp 100,000 = Rp 30,000 to Capital (profit Rp 150,000 untouched)
            Transaction(
                id = "tx-2",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "wal-biz",
                bookId = "book-biz",
                amount = 250_000L,
                occurredAtMillis = 2_000L,
                orderId = "ord-1",
            ),
        )

        val summary = DefaultLedgerCalculator.computeEquipmentCapitalSummary(
            book = bizBook,
            wallets = listOf(bizWallet),
            transactions = txs,
            orderHppByOrderId = mapOf("ord-1" to 100_000L),
        )

        assertEquals(500_000L, summary.target)
        assertEquals(30_000L, summary.balance)
        assertEquals(470_000L, summary.deficit)
        assertEquals(170_000L, summary.borrowedFromOperating)
        assertEquals(700_000L, summary.totalEquipmentSpent)
        assertEquals(30_000L, summary.totalRefilledFromSales)
        assertTrue(summary.isRefillActive)
    }

    @Test
    fun `refill caps at 100 percent target and manual top-up restores capital directly`() {
        val txs = listOf(
            Transaction(
                id = "tx-1",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "wal-biz",
                bookId = "book-biz",
                amount = 300_000L,
                occurredAtMillis = 1_000L,
                fundingPocket = FundingPocket.CAPITAL,
            ),
            // Manual top-up Rp 200,000 from Personal -> Business Capital
            Transaction(
                id = "tx-2",
                type = TxType.TRANSFER,
                status = TxStatus.CONFIRMED,
                walletId = "wal-personal",
                toWalletId = "wal-biz",
                bookId = "book-personal",
                amount = 200_000L,
                occurredAtMillis = 2_000L,
                capitalEffect = CapitalEffect.CAPITAL_IN,
                fundingPocket = FundingPocket.CAPITAL,
            ),
            // Sale with HPP Rp 500,000 -> 30% = Rp 150,000, capped at remaining deficit Rp 100,000
            Transaction(
                id = "tx-3",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "wal-biz",
                bookId = "book-biz",
                amount = 800_000L,
                occurredAtMillis = 3_000L,
                orderId = "ord-2",
            ),
        )

        val summary = DefaultLedgerCalculator.computeEquipmentCapitalSummary(
            book = bizBook,
            wallets = listOf(bizWallet),
            transactions = txs,
            orderHppByOrderId = mapOf("ord-2" to 500_000L),
        )

        assertEquals(500_000L, summary.balance)
        assertEquals(0L, summary.deficit)
        assertEquals(0L, summary.borrowedFromOperating)
        assertEquals(100_000L, summary.totalRefilledFromSales)
        assertEquals(200_000L, summary.totalManualTopUp)
        assertFalse(summary.isRefillActive)
    }
}
