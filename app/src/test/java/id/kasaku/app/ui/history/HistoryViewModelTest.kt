package id.kasaku.app.ui.history

import id.kasaku.app.data.local.SeedData
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.testing.FakeKasakuRepository
import id.kasaku.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val jakartaZone = DefaultLedgerCalculator.JAKARTA_ZONE

    private fun jakartaMillis(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(jakartaZone).toInstant().toEpochMilli()

    @Test
    fun selectBookKind_switchesActiveBookAndMonthlyHistory() = runTest {
        val repo = FakeKasakuRepository()
        val seed = SeedData.buildDemoBusinessPreset(nowMillis = jakartaMillis(2026, 12, 18))
        val personalTx = Transaction(
            id = "tx-pers-dec",
            type = TxType.EXPENSE,
            status = TxStatus.CONFIRMED,
            walletId = "wallet-xpresi",
            bookId = "book-personal",
            amount = 45_000L,
            occurredAtMillis = jakartaMillis(2026, 12, 10),
            categoryId = "cat-pers-makan",
        )
        val businessTx = Transaction(
            id = "tx-biz-nov",
            type = TxType.INCOME,
            status = TxStatus.CONFIRMED,
            walletId = "wallet-bca-biz",
            bookId = "book-business",
            amount = 350_000L,
            occurredAtMillis = jakartaMillis(2026, 11, 25),
            categoryId = "cat-biz-penjualan",
        )
        repo.setSeed(seed.copy(transactions = seed.transactions + listOf(personalTx, businessTx)))

        val viewModel = HistoryViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
        )

        assertEquals(BookKind.PERSONAL, viewModel.uiState.value.selectedBookKind)
        assertEquals("book-personal", viewModel.uiState.value.activeBookId)
        assertEquals(1, viewModel.uiState.value.months.size)
        assertEquals(YearMonth.of(2026, 12), viewModel.uiState.value.months.first().yearMonth)
        assertEquals(45_000L, viewModel.uiState.value.months.first().summary.totalExpense)

        viewModel.selectBookKind(BookKind.BUSINESS)

        val businessState = viewModel.uiState.value
        assertEquals(BookKind.BUSINESS, businessState.selectedBookKind)
        assertEquals("book-business", businessState.activeBookId)
        assertTrue(businessState.hasActiveBook)
        assertEquals(1, businessState.months.size)
        assertEquals(YearMonth.of(2026, 11), businessState.months.first().yearMonth)
        assertEquals(350_000L, businessState.months.first().summary.totalIncome)
    }
}
