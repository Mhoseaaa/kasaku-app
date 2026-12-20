package id.kasaku.app.ui.ingest

import id.kasaku.app.data.local.KasakuSeedBundle
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ingest.ai.CandidateItem
import id.kasaku.app.ingest.ai.CandidateTx
import id.kasaku.app.ingest.ai.ExtractionProvider
import id.kasaku.app.ingest.ai.ImageHint
import id.kasaku.app.ingest.ai.PendingImportHolder
import id.kasaku.app.ingest.ai.PendingImportPayload
import id.kasaku.app.testing.FakeKasakuRepository
import id.kasaku.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewImportViewModelTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    private val fixedInstant = Instant.parse("2026-12-18T10:00:00Z")
    private val fixedClock = Clock.fixed(fixedInstant, DefaultLedgerCalculator.JAKARTA_ZONE)

    private fun seedRepo(): FakeKasakuRepository {
        val repo = FakeKasakuRepository()
        repo.setSeed(
            KasakuSeedBundle(
                books = listOf(
                    Book(id = "b-pers", name = "Pribadi", kind = BookKind.PERSONAL),
                    Book(id = "b-biz", name = "Produk Demo", kind = BookKind.BUSINESS),
                ),
                wallets = listOf(
                    Wallet(
                        id = "w-xpresi",
                        bookId = "b-pers",
                        name = "BCA Xpresi",
                        accountMask = "1122",
                        openingBalance = 500_000L,
                        openingDate = LocalDate.of(2026, 12, 18),
                    ),
                    Wallet(
                        id = "w-tahapan",
                        bookId = "b-biz",
                        name = "Rekening Usaha",
                        accountMask = "5661",
                        openingBalance = 0L,
                        openingDate = LocalDate.of(2026, 12, 18),
                    ),
                ),
                partners = listOf(
                    Partner(id = "p-self", bookId = "b-biz", name = "Pemilik", shareBps = 5000, isSelf = true),
                ),
                categories = listOf(
                    Category(id = "c-food", bookKind = BookKind.PERSONAL, name = "Makanan & Minuman"),
                    Category(id = "c-ing", bookKind = BookKind.BUSINESS, name = "Bahan Baku"),
                ),
            ),
        )
        return repo
    }

    @Test
    fun loadPayload_unchecksPossibleDuplicatesByDefaultAndMatchesWalletHint() = runTest {
        val repo = seedRepo()
        val holder = PendingImportHolder().apply {
            set(
                PendingImportPayload(
                    candidates = listOf(
                        CandidateTx(
                            type = TxType.EXPENSE,
                            amount = 331_200L,
                            occurredAt = fixedInstant,
                            merchant = "Wijsman Toko",
                            suggestedCategory = "Bahan Baku",
                            walletHint = "5661",
                            isPossibleDuplicate = false,
                        ),
                        CandidateTx(
                            type = TxType.EXPENSE,
                            amount = 61_000L,
                            occurredAt = fixedInstant,
                            merchant = "Bakso Kota",
                            suggestedCategory = "Makanan & Minuman",
                            walletHint = "1122",
                            isPossibleDuplicate = true,
                        ),
                    ),
                    provider = ExtractionProvider.GEMINI_AI,
                    defaultHint = ImageHint.BANK_MUTATION,
                ),
            )
        }

        val vm = ReviewImportViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            pendingImportHolder = holder,
            clock = fixedClock,
            idGenerator = { "id-seq" },
        )
        advanceUntilIdle()

        val rows = vm.uiState.value.rows
        assertEquals(2, rows.size)
        assertTrue(rows[0].isSelected)
        assertEquals("w-tahapan", rows[0].walletId)
        assertEquals("b-biz", rows[0].bookId)

        assertFalse(rows[1].isSelected)
        assertEquals("w-xpresi", rows[1].walletId)
        assertEquals("b-pers", rows[1].bookId)
    }

    @Test
    fun saveSelected_savesExpenseWithItemsAndIncomeWithCorrectStatusAndCapitalEffect() = runTest {
        val repo = seedRepo()
        var seq = 0
        val holder = PendingImportHolder().apply {
            set(
                PendingImportPayload(
                    candidates = listOf(
                        CandidateTx(
                            type = TxType.EXPENSE,
                            amount = 331_200L,
                            occurredAt = fixedInstant,
                            merchant = "Wijsman Toko",
                            suggestedCategory = "Bahan Baku",
                            walletHint = "1122",
                            items = listOf(CandidateItem("Wijsman", "1 kg", 1000.0, "gr", 331_200L)),
                        ),
                        CandidateTx(
                            type = TxType.INCOME,
                            amount = 250_000L,
                            occurredAt = fixedInstant,
                            merchant = "Transfer Ibu Guru",
                            walletHint = "5661",
                        ),
                    ),
                    provider = ExtractionProvider.ON_DEVICE_OCR,
                    defaultHint = ImageHint.RECEIPT,
                ),
            )
        }

        val vm = ReviewImportViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            pendingImportHolder = holder,
            clock = fixedClock,
            idGenerator = { "gen-${++seq}" },
        )
        advanceUntilIdle()

        val row0Id = vm.uiState.value.rows[0].localId
        vm.updateRowBook(row0Id, "b-biz")
        advanceUntilIdle()

        var savedDone = false
        vm.saveSelected(asDraft = false) { savedDone = true }
        advanceUntilIdle()

        assertTrue(savedDone)
        val savedTxs = repo.observeTransactions().first()
        assertEquals(2, savedTxs.size)

        val expTx = savedTxs.first { it.type == TxType.EXPENSE }
        assertEquals(TxStatus.CONFIRMED, expTx.status)
        assertEquals(TxSource.RECEIPT_PHOTO, expTx.source)
        assertEquals(CapitalEffect.CAPITAL_IN, expTx.capitalEffect)
        assertEquals("p-self", expTx.partnerId)
        assertEquals(1, repo.observePurchaseItems().first().size)

        val incTx = savedTxs.first { it.type == TxType.INCOME }
        assertEquals(TxStatus.CONFIRMED, incTx.status)
        assertEquals("w-tahapan", incTx.walletId)
        assertEquals(250_000L, incTx.amount)
    }
}
