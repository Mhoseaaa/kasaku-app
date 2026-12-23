package id.kasaku.app.ui.home

import id.kasaku.app.data.local.KasakuSeedBundle
import id.kasaku.app.data.local.SeedData
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.testing.FakeKasakuRepository
import id.kasaku.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val jakartaZone = DefaultLedgerCalculator.JAKARTA_ZONE
    private val fixedInstant: Instant = LocalDateTime.of(2026, 12, 18, 14, 0)
        .atZone(jakartaZone)
        .toInstant()
    private val fixedClock: Clock = Clock.fixed(fixedInstant, jakartaZone)

    private fun jakartaMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 10,
        minute: Int = 0,
    ): Long = LocalDateTime.of(year, month, day, hour, minute)
        .atZone(jakartaZone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun switchingBookKind_updatesSelectedKindAndBusinessAvailability() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))

        val viewModel = HomeViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
        )

        assertEquals(BookKind.PERSONAL, viewModel.uiState.value.selectedBookKind)
        assertEquals("Desember 2026", viewModel.uiState.value.monthLabel)
        assertTrue(viewModel.uiState.value.hasBusinessBook)

        viewModel.selectBookKind(BookKind.BUSINESS)

        val state = viewModel.uiState.value
        assertEquals(BookKind.BUSINESS, state.selectedBookKind)
        assertNotNull(state.businessSummary)
        assertEquals(0L, state.businessSummary?.cashTotal)
        assertEquals(0L, state.businessSummary?.totalCapitalRight)
        assertEquals(0L, state.businessSummary?.surplus)
        assertEquals(2, state.partnerSplits.size)
        assertEquals(0L, state.partnerSplits.first { it.isSelf }.profitShare)
        assertEquals(0L, state.partnerSplits.first { !it.isSelf }.profitShare)
    }

    @Test
    fun aggregatesPersonalSummary7DayBarsTopCategoriesRecentAndDraftCountInJakarta() = runTest {
        val repo = FakeKasakuRepository()
        val base = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())

        val txs = listOf(
            // Confirmed expense on Dec 18 (today)
            Transaction(
                id = "tx-1",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "wallet-xpresi",
                bookId = "book-personal",
                amount = 65_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 9, 0),
                merchant = "Warteg",
                categoryId = "cat-pers-makan",
            ),
            // Confirmed expense on Dec 18 (today) in another category
            Transaction(
                id = "tx-2",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "wallet-xpresi",
                bookId = "book-personal",
                amount = 35_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 12, 30),
                merchant = "Grab",
                categoryId = "cat-pers-transport",
            ),
            // Confirmed expense on Dec 13 (within 7-day window Dec 12..Dec 18)
            Transaction(
                id = "tx-3",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "wallet-xpresi",
                bookId = "book-personal",
                amount = 120_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 13, 19, 0),
                merchant = "Minimarket",
                categoryId = "cat-pers-belanja",
            ),
            // Confirmed personal income on Dec 18
            Transaction(
                id = "tx-4",
                type = TxType.INCOME,
                status = TxStatus.CONFIRMED,
                walletId = "wallet-xpresi",
                bookId = "book-personal",
                amount = 500_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 8, 0),
                merchant = "Gaji",
                categoryId = "cat-pers-pemasukan",
            ),
            // Expense outside 7-day window (Dec 10) -> still in monthlySummary, NOT in 7-day bars
            Transaction(
                id = "tx-old-dec",
                type = TxType.EXPENSE,
                status = TxStatus.CONFIRMED,
                walletId = "wallet-xpresi",
                bookId = "book-personal",
                amount = 40_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 10, 10, 0),
                merchant = "Apotek",
                categoryId = "cat-pers-kesehatan",
            ),
            // Two drafts -> counted in draftCount, excluded from summary & recent confirmed
            Transaction(
                id = "tx-draft-1",
                type = TxType.EXPENSE,
                status = TxStatus.DRAFT,
                walletId = "wallet-xpresi",
                bookId = "book-personal",
                amount = 25_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 13, 0),
                merchant = "Kopi",
            ),
            Transaction(
                id = "tx-draft-2",
                type = TxType.EXPENSE,
                status = TxStatus.DRAFT,
                walletId = "wallet-tahapan",
                bookId = "book-business",
                amount = 50_000L,
                occurredAtMillis = jakartaMillis(2026, 12, 18, 13, 30),
                merchant = "Toko Bahan",
            ),
        )
        val orders = listOf(
            Order(
                id = "ord-unpaid",
                bookId = "book-business",
                occurredAtMillis = jakartaMillis(2026, 12, 18, 11, 0),
                buyer = "Ibu Sari",
                variantId = "var-lapis-utuh",
                qty = 2,
                unitPrice = 250_000L,
                isPaid = false,
            ),
        )
        repo.setSeed(base.copy(transactions = txs, orders = orders))

        val viewModel = HomeViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
        )

        val state = viewModel.uiState.value
        assertEquals(2, state.draftCount)
        assertEquals(YearMonth.of(2026, 12), state.currentMonth)

        val personalSummary = state.personalSummary
        assertNotNull(personalSummary)
        assertEquals(260_000L, personalSummary?.totalExpense)
        assertEquals(500_000L, personalSummary?.totalIncome)

        // 7-day bars cover Dec 12 .. Dec 18 in Asia/Jakarta
        assertEquals(7, state.dailyExpenseBars.size)
        assertEquals(LocalDate.of(2026, 12, 12), state.dailyExpenseBars.first().date)
        assertEquals(LocalDate.of(2026, 12, 18), state.dailyExpenseBars.last().date)
        assertEquals(120_000L, state.dailyExpenseBars.first { it.date == LocalDate.of(2026, 12, 13) }.amount)
        assertEquals(100_000L, state.dailyExpenseBars.first { it.date == LocalDate.of(2026, 12, 18) }.amount)
        assertTrue(state.dailyExpenseBars.last().isToday)

        // Top categories sorted descending: Belanja (120k), Makan & Minum (65k), Kesehatan (40k), Transportasi (35k)
        assertEquals("Belanja", state.topPersonalCategories.first().categoryName)
        assertEquals(120_000L, state.topPersonalCategories.first().total)

        // Recent personal transactions exclude drafts
        assertTrue(state.recentPersonalTransactions.none { it.status == TxStatus.DRAFT })
        assertEquals("tx-2", state.recentPersonalTransactions.first().id)

        // Business unpaid receivables surfaced when switching to Usaha
        viewModel.selectBookKind(BookKind.BUSINESS)
        assertEquals(500_000L, viewModel.uiState.value.businessSummary?.unpaidReceivables)
    }

    @Test
    fun whenNoBusinessBookConfigured_reportsHasBusinessBookFalseWithoutHardcodedFallback() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(
            KasakuSeedBundle(
                books = listOf(
                    Book(id = "book-p", name = "Pribadi", kind = BookKind.PERSONAL),
                ),
                wallets = emptyList(),
                partners = emptyList(),
                categories = emptyList(),
            ),
        )

        val viewModel = HomeViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
        )

        viewModel.selectBookKind(BookKind.BUSINESS)
        val state = viewModel.uiState.value
        assertFalse(state.hasBusinessBook)
        assertNull(state.businessSummary)
        assertTrue(state.partnerSplits.isEmpty())
    }

    @Test
    fun personalWalletBadge_formatsMultiWalletConsistently() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val secondPersonalWallet = Wallet(
            id = "wallet-cash-p",
            bookId = "book-personal",
            name = "Tunai",
            bankLabel = "Tunai",
            openingDate = LocalDate.of(2026, 12, 18),
        )
        repo.setSeed(preset.copy(wallets = preset.wallets + secondPersonalWallet))

        val viewModel = HomeViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
        )

        assertEquals("Rekening Pribadi +1", viewModel.uiState.value.primaryPersonalWalletName)
    }

    @Test
    fun recordProfitWithdrawal_updatesBusinessCashPartnerWithdrawnAndRemainingWithoutTouchingOwnerOrPersonalWallet() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        repo.setSeed(preset)

        val viewModel = HomeViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
        )
        viewModel.selectBookKind(BookKind.BUSINESS)

        val before = viewModel.uiState.value
        val personalBefore = before.totalPersonalBalance
        val bizCashBefore = before.businessSummary!!.cashTotal
        val selfBefore = before.partnerSplits.first { it.isSelf }
        val partnerBefore = before.partnerSplits.first { !it.isSelf }
        assertEquals(0L, selfBefore.profitShare)
        assertEquals(0L, partnerBefore.profitShare)

        // Partner withdraws Rp 100.000 to external bank (destWalletId = null)
        viewModel.recordProfitWithdrawal(
            partnerId = partnerBefore.partnerId,
            amount = 100_000L,
            sourceWalletId = before.businessWallets.first().id,
            destWalletId = null,
            note = "Tarik sebagian",
        )

        val after = viewModel.uiState.value
        assertEquals(personalBefore, after.totalPersonalBalance)
        assertEquals(bizCashBefore - 100_000L, after.businessSummary!!.cashTotal)
        assertEquals(0L, after.businessSummary!!.totalCapitalRight)
        assertEquals(323_621L, after.businessSummary!!.surplus)

        val selfAfter = after.partnerSplits.first { it.isSelf }
        val partnerAfter = after.partnerSplits.first { !it.isSelf }
        assertEquals(0L, selfAfter.profitWithdrawn)
        assertEquals(0L, selfAfter.profitShare)
        assertEquals(0L, partnerAfter.profitEarned)
        assertEquals(100_000L, partnerAfter.profitWithdrawn)
        assertEquals(111_810L, partnerAfter.profitShare)
    }
}
