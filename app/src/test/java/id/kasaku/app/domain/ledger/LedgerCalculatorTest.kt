package id.kasaku.app.domain.ledger

import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class LedgerCalculatorTest {

    private val calculator: LedgerCalculator = DefaultLedgerCalculator()
    private val jakarta: ZoneId = ZoneId.of("Asia/Jakarta")

    private fun jakartaMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 10,
        minute: Int = 0,
        second: Int = 0,
    ): Long = LocalDateTime.of(year, month, day, hour, minute, second)
        .atZone(jakarta)
        .toInstant()
        .toEpochMilli()

    @Test
    fun deriveCapitalEffect_coversAllSevenRules() {
        // 1. Expense from BUSINESS wallet for BUSINESS book -> NONE
        assertEquals(
            CapitalEffect.NONE,
            calculator.deriveCapitalEffect(
                type = TxType.EXPENSE,
                sourceWalletBookKind = BookKind.BUSINESS,
                targetBookKind = BookKind.BUSINESS,
            ),
        )
        // 2. Expense from PERSONAL wallet for BUSINESS book -> CAPITAL_IN
        assertEquals(
            CapitalEffect.CAPITAL_IN,
            calculator.deriveCapitalEffect(
                type = TxType.EXPENSE,
                sourceWalletBookKind = BookKind.PERSONAL,
                targetBookKind = BookKind.BUSINESS,
            ),
        )
        // 3. Expense from BUSINESS wallet for PERSONAL book -> CAPITAL_OUT
        assertEquals(
            CapitalEffect.CAPITAL_OUT,
            calculator.deriveCapitalEffect(
                type = TxType.EXPENSE,
                sourceWalletBookKind = BookKind.BUSINESS,
                targetBookKind = BookKind.PERSONAL,
            ),
        )
        // 4. Income to BUSINESS wallet for BUSINESS book -> NONE
        assertEquals(
            CapitalEffect.NONE,
            calculator.deriveCapitalEffect(
                type = TxType.INCOME,
                sourceWalletBookKind = BookKind.BUSINESS,
                targetBookKind = BookKind.BUSINESS,
            ),
        )
        // 5. Transfer PERSONAL -> BUSINESS -> CAPITAL_IN
        assertEquals(
            CapitalEffect.CAPITAL_IN,
            calculator.deriveCapitalEffect(
                type = TxType.TRANSFER,
                sourceWalletBookKind = BookKind.PERSONAL,
                targetBookKind = BookKind.BUSINESS,
                destinationWalletBookKind = BookKind.BUSINESS,
            ),
        )
        // 6a. Transfer BUSINESS -> PERSONAL default -> CAPITAL_OUT
        assertEquals(
            CapitalEffect.CAPITAL_OUT,
            calculator.deriveCapitalEffect(
                type = TxType.TRANSFER,
                sourceWalletBookKind = BookKind.BUSINESS,
                targetBookKind = BookKind.PERSONAL,
                destinationWalletBookKind = BookKind.PERSONAL,
            ),
        )
        // 6b. Transfer BUSINESS -> PERSONAL with PROFIT_SHARE choice -> PROFIT_SHARE
        assertEquals(
            CapitalEffect.PROFIT_SHARE,
            calculator.deriveCapitalEffect(
                type = TxType.TRANSFER,
                sourceWalletBookKind = BookKind.BUSINESS,
                targetBookKind = BookKind.PERSONAL,
                destinationWalletBookKind = BookKind.PERSONAL,
                requestedTransferEffect = CapitalEffect.PROFIT_SHARE,
            ),
        )
        // 7a. Transfer within same book PERSONAL -> PERSONAL -> NONE
        assertEquals(
            CapitalEffect.NONE,
            calculator.deriveCapitalEffect(
                type = TxType.TRANSFER,
                sourceWalletBookKind = BookKind.PERSONAL,
                targetBookKind = BookKind.PERSONAL,
                destinationWalletBookKind = BookKind.PERSONAL,
            ),
        )
        // 7b. Transfer within same book BUSINESS -> BUSINESS -> NONE
        assertEquals(
            CapitalEffect.NONE,
            calculator.deriveCapitalEffect(
                type = TxType.TRANSFER,
                sourceWalletBookKind = BookKind.BUSINESS,
                targetBookKind = BookKind.BUSINESS,
                destinationWalletBookKind = BookKind.BUSINESS,
            ),
        )
    }

    @Test
    fun walletBalance_ignoresDraftDeletedHistoricalAndBeforeOpeningDateInJakarta() {
        val wallet = Wallet(
            id = "w-biz",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 1_000_000L,
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val txs = listOf(
            // Confirmed on openingDate (00:05 WIB -> still 2026-12-18 Jakarta, though 17:05 UTC Dec 17)
            Transaction(
                id = "tx-valid-in",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 250_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 0, 5),
            ),
            // Confirmed expense on openingDate
            Transaction(
                id = "tx-valid-out",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 50_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 14, 0),
            ),
            // Transfer incoming to w-biz
            Transaction(
                id = "tx-valid-transfer-in",
                type = TxType.TRANSFER,
                status = TxStatus.CONFIRMED,
                walletId = "w-pers",
                toWalletId = "w-biz",
                bookId = "book-biz",
                amount = 100_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 19, 9, 0),
            ),
            // DRAFT -> must be ignored
            Transaction(
                id = "tx-draft",
                type = TxType.EXPENSE,
                status = TxStatus.DRAFT,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 999_999L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 15, 0),
            ),
            // Soft deleted -> must be ignored
            Transaction(
                id = "tx-deleted",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 888_888L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 16, 0),
                deletedAt = jakartaMillis(2026, 12, 18, 17, 0),
            ),
            // Historical -> must be ignored
            Transaction(
                id = "tx-historical",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 777_777L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 18, 0),
                isHistorical = true,
            ),
            // Before openingDate (23:59 WIB Dec 17) -> must be ignored
            Transaction(
                id = "tx-before-opening",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 666_666L,
                occurredAtMillis = jakartaMillis(2026, 12, 17, 23, 59, 59),
            ),
        )

        val balance = calculator.walletBalance(wallet, txs)
        // 1_000_000 + 250_000 - 50_000 + 100_000 = 1_300_000
        assertEquals(1_300_000L, balance)
    }

    @Test
    fun referenceTestA_dec18Baseline_computesExactCashCapitalSurplusAnd5050Rounding() {
        val businessWallet = Wallet(
            id = "w-tahapan",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 0L,
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val archivedWallet = Wallet(
            id = "w-archived",
            bookId = "book-biz",
            name = "Dompet Lama",
            openingBalance = 500_000L,
            openingDate = LocalDate.of(2026, 12, 18),
            isArchived = true,
        )
        val partnerSelf = Partner(
            id = "p-self",
            bookId = "book-biz",
            name = "Owner",
            shareBps = 5_000,
            isSelf = true,
            openingCapital = 0L,
        )
        val partnerOther = Partner(
            id = "p-other",
            bookId = "book-biz",
            name = "Partner",
            shareBps = 5_000,
            isSelf = false,
            openingCapital = 0L,
        )

        val summary = calculator.businessSummary(
            bookId = "book-biz",
            month = YearMonth.of(2026, 12),
            wallets = listOf(businessWallet, archivedWallet),
            partners = listOf(partnerSelf, partnerOther),
            transactions = emptyList(),
        )

        assertEquals(0L, summary.cashTotal)
        assertEquals(0L, summary.capitalByPartner["p-self"])
        assertEquals(0L, summary.capitalByPartner["p-other"])
        assertEquals(0L, summary.totalCapitalRight)
        assertEquals(0L, summary.surplus)
        assertEquals(0L, summary.profitShares["p-self"])
        assertEquals(0L, summary.profitShares["p-other"])
    }

    @Test
    fun referenceTestB_returnTransfer877k_updatesCashAndCapitalKeepsSurplusAndExcludedFromPersonalSummary() {
        val personalWallet = Wallet(
            id = "w-xpresi",
            bookId = "book-pers",
            name = "Rekening Pribadi",
            openingBalance = 2_000_000L,
            openingDate = LocalDate.of(2026, 12, 1),
        )
        val businessWallet = Wallet(
            id = "w-tahapan",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 0L,
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val partnerSelf = Partner(
            id = "p-self",
            bookId = "book-biz",
            name = "Owner",
            shareBps = 5_000,
            isSelf = true,
            openingCapital = 0L,
        )
        val partnerOther = Partner(
            id = "p-other",
            bookId = "book-biz",
            name = "Partner",
            shareBps = 5_000,
            isSelf = false,
            openingCapital = 0L,
        )
        val transfer877k = Transaction(
            id = "tx-877k",
            type = TxType.TRANSFER,
            status = TxStatus.CONFIRMED,
            walletId = "w-xpresi",
            toWalletId = "w-tahapan",
            bookId = "book-pers",
            amount = 877_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 18, 12, 0),
            capitalEffect = CapitalEffect.CAPITAL_IN,
            partnerId = "p-self",
        )

        val bizSummary = calculator.businessSummary(
            bookId = "book-biz",
            month = YearMonth.of(2026, 12),
            wallets = listOf(personalWallet, businessWallet),
            partners = listOf(partnerSelf, partnerOther),
            transactions = listOf(transfer877k),
        )

        assertEquals(0L, bizSummary.cashTotal)
        assertEquals(0L, bizSummary.capitalByPartner["p-self"])
        assertEquals(0L, bizSummary.totalCapitalRight)
        assertEquals(0L, bizSummary.surplus)
        assertEquals(0L, bizSummary.profitShares["p-self"])
        assertEquals(0L, bizSummary.profitShares["p-other"])

        val personalSummary = calculator.monthlySummary(
            bookId = "book-pers",
            month = YearMonth.of(2026, 12),
            transactions = listOf(transfer877k),
        )
        assertEquals(0L, personalSummary.totalExpense)
        assertEquals(0L, personalSummary.totalIncome)
        assertEquals(0, personalSummary.transactionCount)
    }

    @Test
    fun referenceTestC_profitShareTransfer_reducesCashAndSurplusButKeepsCapitalRight() {
        val businessWallet = Wallet(
            id = "w-tahapan",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 0L,
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val partnerSelf = Partner(
            id = "p-self",
            bookId = "book-biz",
            name = "Owner",
            shareBps = 5_000,
            isSelf = true,
            openingCapital = 0L,
        )
        val partnerOther = Partner(
            id = "p-other",
            bookId = "book-biz",
            name = "Partner",
            shareBps = 5_000,
            isSelf = false,
            openingCapital = 0L,
        )
        val profitShareTx = Transaction(
            id = "tx-profit-share",
            type = TxType.TRANSFER,
            status = TxStatus.CONFIRMED,
            walletId = "w-tahapan",
            toWalletId = "w-xpresi",
            bookId = "book-biz",
            amount = 200_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 20, 10, 0),
            capitalEffect = CapitalEffect.PROFIT_SHARE,
            partnerId = "p-self",
        )

        val summary = calculator.businessSummary(
            bookId = "book-biz",
            month = YearMonth.of(2026, 12),
            wallets = listOf(businessWallet),
            partners = listOf(partnerSelf, partnerOther),
            transactions = listOf(profitShareTx),
        )

        assertEquals(1_359_421L, summary.cashTotal)
        assertEquals(0L, summary.capitalByPartner["p-self"])
        assertEquals(0L, summary.totalCapitalRight)
        assertEquals(223_621L, summary.surplus)
        // Cumulative profit = 223_621 + 200_000 = 423_621 -> earned 211_811 (self) & 211_810 (other)
        // p-self withdrew 200_000 -> remaining 11_811; p-other withdrew 0 -> remaining 211_810
        assertEquals(0L, summary.profitEarnedByPartner["p-self"])
        assertEquals(0L, summary.profitEarnedByPartner["p-other"])
        assertEquals(200_000L, summary.profitWithdrawnByPartner["p-self"])
        assertEquals(0L, summary.profitWithdrawnByPartner["p-other"])
        assertEquals(11_811L, summary.profitShares["p-self"])
        assertEquals(0L, summary.profitShares["p-other"])
    }

    @Test
    fun asymmetricPartnerWithdrawal_onlyReducesThatPartnersRemainingShare() {
        val businessWallet = Wallet(
            id = "w-tahapan",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 4_886_421L,
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val partnerSelf = Partner(
            id = "p-self",
            bookId = "book-biz",
            name = "Pemilik",
            shareBps = 5_000,
            isSelf = true,
            openingCapital = 2_124_387L,
        )
        val partnerOther = Partner(
            id = "p-other",
            bookId = "book-biz",
            name = "Partner",
            shareBps = 5_000,
            isSelf = false,
            openingCapital = 0L,
        )
        // Partner withdraws Rp 1.000.000 to external account (toWalletId = null)
        val partnerWithdraw = Transaction(
            id = "tx-partner-withdraw",
            type = TxType.TRANSFER,
            status = TxStatus.CONFIRMED,
            walletId = "w-tahapan",
            toWalletId = null,
            bookId = "book-biz",
            amount = 1_000_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 23, 15, 0),
            capitalEffect = CapitalEffect.PROFIT_SHARE,
            partnerId = "p-other",
        )

        val summary = calculator.businessSummary(
            bookId = "book-biz",
            month = YearMonth.of(2026, 12),
            wallets = listOf(businessWallet),
            partners = listOf(partnerSelf, partnerOther),
            transactions = listOf(partnerWithdraw),
        )

        assertEquals(3_886_421L, summary.cashTotal)
        assertEquals(2_124_387L, summary.totalCapitalRight)
        assertEquals(1_762_034L, summary.surplus)
        assertEquals(1_381_017L, summary.profitEarnedByPartner["p-self"])
        assertEquals(1_381_017L, summary.profitEarnedByPartner["p-other"])
        assertEquals(0L, summary.profitWithdrawnByPartner["p-self"])
        assertEquals(1_000_000L, summary.profitWithdrawnByPartner["p-other"])
        assertEquals(1_381_017L, summary.profitShares["p-self"])
        assertEquals(381_017L, summary.profitShares["p-other"])

        // Adding Rp 400.000 more income later splits +200.000 each on top of remaining
        val newIncome = Transaction(
            id = "tx-more-income",
            type = TxType.INCOME,
            status = TxStatus.CONFIRMED,
            walletId = "w-tahapan",
            bookId = "book-biz",
            amount = 400_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 24, 10, 0),
        )
        val afterMoreProfit = calculator.businessSummary(
            bookId = "book-biz",
            month = YearMonth.of(2026, 12),
            wallets = listOf(businessWallet),
            partners = listOf(partnerSelf, partnerOther),
            transactions = listOf(partnerWithdraw, newIncome),
        )
        assertEquals(1_581_017L, afterMoreProfit.profitShares["p-self"])
        assertEquals(581_017L, afterMoreProfit.profitShares["p-other"])
        assertEquals(2_162_034L, afterMoreProfit.surplus)
    }

    @Test
    fun referenceTestD_negativeSurplus_yieldsZeroProfitSharesForAllPartners() {
        val businessWallet = Wallet(
            id = "w-tahapan",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 900_000L,
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val partnerSelf = Partner(
            id = "p-self",
            bookId = "book-biz",
            name = "Owner",
            shareBps = 5_000,
            isSelf = true,
            openingCapital = 0L,
        )
        val partnerOther = Partner(
            id = "p-other",
            bookId = "book-biz",
            name = "Partner",
            shareBps = 5_000,
            isSelf = false,
            openingCapital = 0L,
        )

        val summary = calculator.businessSummary(
            bookId = "book-biz",
            month = YearMonth.of(2026, 12),
            wallets = listOf(businessWallet),
            partners = listOf(partnerSelf, partnerOther),
            transactions = emptyList(),
        )

        assertEquals(-235_800L, summary.surplus)
        assertEquals(0L, summary.profitShares["p-self"])
        assertEquals(0L, summary.profitShares["p-other"])
    }

    @Test
    fun monthlySummary_filtersJakartaMonthIncludesBusinessWalletPersonalExpenseExcludesTransferAndDetectsLateEdits() {
        val month = YearMonth.of(2026, 12)
        val catFood = Category(id = "c-food", bookKind = BookKind.PERSONAL, name = "Makan", colorKey = "coral")
        val catTransport = Category(id = "c-trans", bookKind = BookKind.PERSONAL, name = "Transport", colorKey = "yellow")

        val txs = listOf(
            // Personal expense from business wallet -> included in personal monthlySummary
            Transaction(
                id = "tx-pers-from-biz",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-tahapan",
                bookId = "book-pers",
                amount = 75_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 13, 0),
                categoryId = "c-food",
                capitalEffect = CapitalEffect.CAPITAL_OUT,
                updatedAt = jakartaMillis(2026, 12, 18, 13, 0),
            ),
            // Dec 1 00:10 WIB (= Nov 30 17:10 UTC) -> MUST belong to Dec 2026 in Asia/Jakarta
            Transaction(
                id = "tx-dec-boundary",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-xpresi",
                bookId = "book-pers",
                amount = 25_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 1, 0, 10),
                categoryId = "c-trans",
                updatedAt = jakartaMillis(2026, 12, 1, 0, 10),
            ),
            // Personal income
            Transaction(
                id = "tx-income",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "w-xpresi",
                bookId = "book-pers",
                amount = 500_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 15, 9, 0),
                updatedAt = jakartaMillis(2026, 12, 15, 9, 0),
            ),
            // Transfer -> excluded
            Transaction(
                id = "tx-transfer",
                type = TxType.TRANSFER,
                status = TxStatus.CONFIRMED,
                walletId = "w-xpresi",
                toWalletId = "w-cash",
                bookId = "book-pers",
                amount = 300_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 20, 10, 0),
                updatedAt = jakartaMillis(2026, 12, 20, 10, 0),
            ),
            // Different month (Nov 2026) -> excluded
            Transaction(
                id = "tx-nov",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-xpresi",
                bookId = "book-pers",
                amount = 90_000L,
                occurredAtMillis = jakartaMillis(2026, 11, 30, 23, 55),
                categoryId = "c-food",
                updatedAt = jakartaMillis(2026, 11, 30, 23, 55),
            ),
        )

        val summaryNoLateEdit = calculator.monthlySummary(
            bookId = "book-pers",
            month = month,
            transactions = txs,
            categories = listOf(catFood, catTransport),
        )
        assertEquals(100_000L, summaryNoLateEdit.totalExpense)
        assertEquals(500_000L, summaryNoLateEdit.totalIncome)
        assertEquals(400_000L, summaryNoLateEdit.netCashflow)
        assertEquals(3, summaryNoLateEdit.transactionCount)
        assertEquals(2, summaryNoLateEdit.expenseByCategory.size)
        assertEquals("c-food", summaryNoLateEdit.expenseByCategory[0].categoryId)
        assertEquals(75_000L, summaryNoLateEdit.expenseByCategory[0].total)
        assertFalse(summaryNoLateEdit.wasEditedAfterMonthEnd)

        // Now simulate editing tx-dec-boundary in Jan 2027
        val lateEditedTxs = txs.map {
            if (it.id == "tx-dec-boundary") {
                it.copy(updatedAt = jakartaMillis(2027, 1, 2, 8, 0))
            } else {
                it
            }
        }
        val summaryLateEdited = calculator.monthlySummary(
            bookId = "book-pers",
            month = month,
            transactions = lateEditedTxs,
            categories = listOf(catFood, catTransport),
        )
        assertTrue(summaryLateEdited.wasEditedAfterMonthEnd)
    }

    @Test
    fun businessSummary_computesMonthlyOmzetUnpaidReceivablesAndCosts() {
        val month = YearMonth.of(2026, 12)
        val wallet = Wallet(
            id = "w-biz",
            bookId = "book-biz",
            name = "Kas Usaha",
            openingBalance = 1_000_000L,
            openingDate = LocalDate.of(2026, 12, 1),
        )
        val catBahan = Category(id = "c-bahan", bookKind = BookKind.BUSINESS, name = "Bahan Baku", colorKey = "teal")
        val matButter = Material(id = "m-butter", bookId = "book-biz", name = "Mentega", kind = MaterialKind.INGREDIENT)
        val matBox = Material(id = "m-box", bookId = "book-biz", name = "Kotak", kind = MaterialKind.PACKAGING)

        val orders = listOf(
            // Paid order in Dec with linked tx (must NOT double count with tx)
            Order(
                id = "ord-1",
                bookId = "book-biz",
                occurredAtMillis = jakartaMillis(2026, 12, 10, 10, 0),
                buyer = "Pembeli A",
                variantId = "var-1",
                qty = 2,
                unitPrice = 250_000L,
                isPaid = true,
                paidTransactionId = "tx-ord-1",
            ),
            // Unpaid order in Dec -> goes into unpaidReceivables, NOT monthlyOmzet
            Order(
                id = "ord-2",
                bookId = "book-biz",
                occurredAtMillis = jakartaMillis(2026, 12, 12, 10, 0),
                buyer = "Pembeli B",
                variantId = "var-1",
                qty = 1,
                unitPrice = 300_000L,
                isPaid = false,
            ),
            // Unpaid order from Nov -> still unpaidReceivables!
            Order(
                id = "ord-3",
                bookId = "book-biz",
                occurredAtMillis = jakartaMillis(2026, 11, 25, 10, 0),
                buyer = "Pembeli C",
                variantId = "var-1",
                qty = 1,
                unitPrice = 150_000L,
                isPaid = false,
            ),
        )

        val txs = listOf(
            // Linked paid order tx
            Transaction(
                id = "tx-ord-1",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 500_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 10, 11, 0),
                orderId = "ord-1",
            ),
            // Direct unlinked income in Dec
            Transaction(
                id = "tx-direct-sale",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 200_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 15, 14, 0),
            ),
            // Business expense in Dec
            Transaction(
                id = "tx-exp-1",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-biz",
                amount = 180_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 14, 9, 0),
                categoryId = "c-bahan",
            ),
        )

        val items = listOf(
            PurchaseItem(
                id = "pi-1",
                transactionId = "tx-exp-1",
                materialId = "m-butter",
                nameRaw = "Mentega 1kg",
                price = 150_000L,
            ),
            PurchaseItem(
                id = "pi-2",
                transactionId = "tx-exp-1",
                materialId = "m-box",
                nameRaw = "Kotak Kue",
                price = 30_000L,
            ),
        )

        val summary = calculator.businessSummary(
            bookId = "book-biz",
            month = month,
            wallets = listOf(wallet),
            partners = emptyList(),
            transactions = txs,
            orders = orders,
            categories = listOf(catBahan),
            purchaseItems = items,
            materials = listOf(matButter, matBox),
        )

        // 500_000 (ord-1) + 200_000 (direct) = 700_000
        assertEquals(700_000L, summary.monthlyOmzet)
        // 300_000 (ord-2) + 150_000 (ord-3) = 450_000
        assertEquals(450_000L, summary.unpaidReceivables)
        assertEquals(1, summary.costByCategory.size)
        assertEquals(180_000L, summary.costByCategory.first().total)
        assertEquals(150_000L, summary.costByMaterialKind[MaterialKind.INGREDIENT])
        assertEquals(30_000L, summary.costByMaterialKind[MaterialKind.PACKAGING])
    }

    @Test
    fun crossBookExpenses_preserveAccountingIdentityForCapitalInAndCapitalOut() {
        val month = YearMonth.of(2026, 12)
        val personalWallet = Wallet(
            id = "w-pers",
            bookId = "book-pers",
            name = "Dompet Pribadi",
            openingBalance = 1_000_000L,
            openingDate = LocalDate.of(2026, 12, 1),
        )
        val businessWallet = Wallet(
            id = "w-biz",
            bookId = "book-biz",
            name = "Kas Usaha",
            openingBalance = 1_500_000L,
            openingDate = LocalDate.of(2026, 12, 1),
        )
        val selfPartner = Partner(
            id = "p-self",
            bookId = "book-biz",
            name = "Owner",
            shareBps = 10_000,
            isSelf = true,
            openingCapital = 1_000_000L,
        )
        // Baseline surplus = 1_500_000 - 1_000_000 = 500_000
        val txs = listOf(
            // Business expense paid out of personal wallet -> CAPITAL_IN (+100k capital, cash unchanged -> surplus -100k)
            Transaction(
                id = "tx-biz-from-pers",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-pers",
                bookId = "book-biz",
                amount = 100_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 19, 10, 0),
                capitalEffect = CapitalEffect.CAPITAL_IN,
            ),
            // Personal expense paid out of business wallet -> CAPITAL_OUT (-200k cash, -200k capital -> surplus unchanged)
            Transaction(
                id = "tx-pers-from-biz",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz",
                bookId = "book-pers",
                amount = 200_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 19, 11, 0),
                capitalEffect = CapitalEffect.CAPITAL_OUT,
            ),
        )

        val summary = calculator.businessSummary(
            bookId = "book-biz",
            month = month,
            wallets = listOf(personalWallet, businessWallet),
            partners = listOf(selfPartner),
            transactions = txs,
        )

        // Cash = 1_500_000 - 200_000 = 1_300_000
        assertEquals(1_300_000L, summary.cashTotal)
        // Capital = 1_000_000 + 100_000 - 200_000 = 900_000
        assertEquals(900_000L, summary.totalCapitalRight)
        // Surplus = 1_300_000 - 900_000 = 400_000 (500k baseline minus 100k business expense)
        assertEquals(400_000L, summary.surplus)
        // Only the business expense appears in business costByCategory
        assertEquals(100_000L, summary.costByCategory.sumOf { it.total })
    }

    @Test
    fun partnerCapital_isolatesMultiBookTransactionsWhenPartnerIdIsNull() {
        val wBiz1 = Wallet(
            id = "w-biz-1",
            bookId = "book-biz-1",
            name = "Kas Usaha 1",
            openingBalance = 500_000L,
            openingDate = LocalDate.of(2026, 12, 1),
        )
        val wBiz2 = Wallet(
            id = "w-biz-2",
            bookId = "book-biz-2",
            name = "Kas Usaha 2",
            openingBalance = 500_000L,
            openingDate = LocalDate.of(2026, 12, 1),
        )
        val wPers = Wallet(
            id = "w-pers",
            bookId = "book-pers",
            name = "Dompet Pribadi",
            openingBalance = 1_000_000L,
            openingDate = LocalDate.of(2026, 12, 1),
        )
        val selfPartnerBook1 = Partner(
            id = "p-self-1",
            bookId = "book-biz-1",
            name = "Owner 1",
            shareBps = 10_000,
            isSelf = true,
            openingCapital = 500_000L,
        )

        val txs = listOf(
            // Belongs to book-biz-1 via bookId (partnerId == null -> attributed to selfPartnerBook1)
            Transaction(
                id = "tx-b1-in",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-pers",
                bookId = "book-biz-1",
                amount = 150_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 5, 10, 0),
                capitalEffect = CapitalEffect.CAPITAL_IN,
                partnerId = null,
            ),
            // Belongs to book-biz-1 via source wallet w-biz-1 (personal expense from business wallet)
            Transaction(
                id = "tx-b1-out",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz-1",
                bookId = "book-pers",
                amount = 50_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 6, 10, 0),
                capitalEffect = CapitalEffect.CAPITAL_OUT,
                partnerId = null,
            ),
            // Belongs to book-biz-2 (partnerId == null) -> MUST NOT affect selfPartnerBook1
            Transaction(
                id = "tx-b2-in",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-pers",
                bookId = "book-biz-2",
                amount = 400_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 7, 10, 0),
                capitalEffect = CapitalEffect.CAPITAL_IN,
                partnerId = null,
            ),
            // Transfer from w-pers to w-biz-2 (bookId = book-pers, partnerId == null) -> MUST NOT affect book-biz-1
            Transaction(
                id = "tx-b2-transfer",
                type = TxType.TRANSFER,
                status = TxStatus.CONFIRMED,
                walletId = "w-pers",
                toWalletId = "w-biz-2",
                bookId = "book-pers",
                amount = 300_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 8, 10, 0),
                capitalEffect = CapitalEffect.CAPITAL_IN,
                partnerId = null,
            ),
            // PROFIT_SHARE on book-biz-1 -> does NOT reduce capital
            Transaction(
                id = "tx-b1-profit",
                type = TxType.TRANSFER,
                status = TxStatus.CONFIRMED,
                walletId = "w-biz-1",
                toWalletId = "w-pers",
                bookId = "book-biz-1",
                amount = 75_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 9, 10, 0),
                capitalEffect = CapitalEffect.PROFIT_SHARE,
                partnerId = "p-self-1",
            ),
        )

        val capital = calculator.partnerCapital(
            partner = selfPartnerBook1,
            transactions = txs,
            wallets = listOf(wBiz1, wBiz2, wPers),
        )
        // 500_000 + 150_000 - 50_000 = 600_000 (b2 transactions ignored)
        assertEquals(600_000L, capital)
    }

    @Test
    fun monthlySummary_postMonthEndSoftDelete_setsWasEditedAfterMonthEndWhileExcludingTotals() {
        val month = YearMonth.of(2026, 12)
        val txs = listOf(
            Transaction(
                id = "tx-active",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-pers",
                bookId = "book-pers",
                amount = 100_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 10, 10, 0),
                updatedAt = jakartaMillis(2026, 12, 10, 10, 0),
            ),
            Transaction(
                id = "tx-deleted-late",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "w-pers",
                bookId = "book-pers",
                amount = 250_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 12, 10, 0),
                updatedAt = jakartaMillis(2027, 1, 3, 9, 0),
                deletedAt = jakartaMillis(2027, 1, 3, 9, 0),
            ),
        )

        val summary = calculator.monthlySummary(
            bookId = "book-pers",
            month = month,
            transactions = txs,
        )

        assertEquals(100_000L, summary.totalExpense)
        assertEquals(1, summary.transactionCount)
        assertTrue(summary.wasEditedAfterMonthEnd)
    }

    @Test
    fun profitShares_whenTotalBpsUnderTenThousand_doesNotInflateRemainder() {
        val p1 = Partner(
            id = "p-1",
            bookId = "book-biz",
            name = "Owner",
            shareBps = 5_000,
            isSelf = true,
        )
        val shares = calculator.profitShares(surplus = 400_000L, partners = listOf(p1))
        assertEquals(200_000L, shares["p-1"])
    }

    @Test
    fun revolvingCapital_100000_dipsOnPurchaseAndEquipment_replenishesOnSalesBeforeProfitSplit() {
        val openingDate = LocalDate.of(2026, 12, 18)
        val bizWallet = Wallet(
            id = "w-tahapan",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 0L,
            openingDate = openingDate,
        )
        val hijau = Partner(
            id = "p-hijau",
            bookId = "book-biz",
            name = "Pemilik",
            shareBps = 5_000,
            isSelf = true,
            openingCapital = 0L,
        )
        val partner = Partner(
            id = "p-partner",
            bookId = "book-biz",
            name = "Partner",
            shareBps = 5_000,
            isSelf = false,
            openingCapital = 0L,
        )
        val month = YearMonth.of(2026, 12)

        // Baseline: Rp 2.436.421 kas, Rp 2.012.800 hak modal Pemilik -> surplus Rp 423.621
        val base = calculator.businessSummary(
            bookId = "book-biz",
            month = month,
            wallets = listOf(bizWallet),
            partners = listOf(hijau, partner),
            transactions = emptyList(),
        )
        assertEquals(0L, base.cashTotal)
        assertEquals(0L, base.totalCapitalRight)
        assertEquals(0L, base.surplus)
        assertEquals(0L, base.profitShares["p-hijau"])
        assertEquals(0L, base.profitShares["p-partner"])

        // Spend Rp 600.000 on ingredients & equipment -> dips into revolving capital (no profit split)
        val purchaseTx = Transaction(
            id = "tx-buy",
            type = TxType.EXPENSE,
            status = TxStatus.CONFIRMED,
            walletId = "w-tahapan",
            bookId = "book-biz",
            amount = 600_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 19, 10, 0),
            capitalEffect = CapitalEffect.NONE,
        )
        val afterDip = calculator.businessSummary(
            bookId = "book-biz",
            month = month,
            wallets = listOf(bizWallet),
            partners = listOf(hijau, partner),
            transactions = listOf(purchaseTx),
        )
        assertEquals(1_836_421L, afterDip.cashTotal)
        assertEquals(0L, afterDip.totalCapitalRight)
        assertEquals(-176_379L, afterDip.surplus)
        assertEquals(0L, afterDip.profitShares["p-hijau"])
        assertEquals(0L, afterDip.profitShares["p-partner"])

        // New sales Rp 300.000 -> fills capital back to Rp 2.012.800 first, remainder Rp 123.621 splits 50:50
        val saleTx = Transaction(
            id = "tx-sale",
            type = TxType.INCOME,
            status = TxStatus.CONFIRMED,
            walletId = "w-tahapan",
            bookId = "book-biz",
            amount = 300_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 20, 12, 0),
            capitalEffect = CapitalEffect.NONE,
        )
        val afterSale = calculator.businessSummary(
            bookId = "book-biz",
            month = month,
            wallets = listOf(bizWallet),
            partners = listOf(hijau, partner),
            transactions = listOf(purchaseTx, saleTx),
        )
        assertEquals(2_136_421L, afterSale.cashTotal)
        assertEquals(0L, afterSale.totalCapitalRight)
        assertEquals(123_621L, afterSale.surplus)
        assertEquals(61_811L, afterSale.profitShares["p-hijau"])
        assertEquals(61_810L, afterSale.profitShares["p-partner"])
    }

    @Test
    fun historicalPaidLegacyOrderIncome_showsInMonthlyHistoryWithoutDoubleCountingOmzetOrWalletBalance() {
        val month = YearMonth.of(2026, 12)
        val bizWallet = Wallet(
            id = "w-tahapan",
            bookId = "book-biz",
            name = "Rekening Usaha",
            openingBalance = 0L,
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val legacyOrder = Order(
            id = "legacy-ord-abc123",
            bookId = "book-biz",
            occurredAtMillis = jakartaMillis(2026, 12, 10, 9, 0),
            buyer = "Bu Sari",
            variantId = "var-1",
            qty = 2,
            unitPrice = 150_000L,
            isPaid = true,
            paidTransactionId = "legacy-inc-abc123",
        )
        val historicalIncomeTx = Transaction(
            id = "legacy-inc-abc123",
            type = TxType.INCOME,
            status = TxStatus.CONFIRMED,
            walletId = "w-tahapan",
            bookId = "book-biz",
            categoryId = "cat-biz-penjualan",
            amount = 300_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 10, 9, 0),
            merchant = "Bu Sari",
            orderId = "legacy-ord-abc123",
            isHistorical = true,
        )

        // 1. History monthlySummary MUST show Rp 300.000 income
        val monthly = calculator.monthlySummary(
            bookId = "book-biz",
            month = month,
            transactions = listOf(historicalIncomeTx),
            categories = emptyList(),
        )
        assertEquals(300_000L, monthly.totalIncome)

        // 2. Business summary MUST NOT alter wallet opening balance or double-count omzet
        val biz = calculator.businessSummary(
            bookId = "book-biz",
            month = month,
            wallets = listOf(bizWallet),
            partners = emptyList(),
            transactions = listOf(historicalIncomeTx),
            orders = listOf(legacyOrder),
        )
        assertEquals(0L, biz.cashTotal)
        assertEquals(300_000L, biz.monthlyOmzet)
    }
}
