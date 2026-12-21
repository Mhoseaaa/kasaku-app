package id.kasaku.app.ui.tx

import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ingest.ai.CandidateItem
import id.kasaku.app.ingest.ai.CandidateTx
import id.kasaku.app.ingest.ai.ExtractionInput
import id.kasaku.app.ingest.ai.ExtractionProvider
import id.kasaku.app.ingest.ai.ExtractionResult
import id.kasaku.app.ingest.ai.ExtractionService
import id.kasaku.app.ingest.ai.GeminiConnectionTestResult
import id.kasaku.app.ingest.ai.ImageHint
import id.kasaku.app.ingest.ai.PendingImportHolder
import id.kasaku.app.testing.FakeKasakuRepository
import id.kasaku.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionFormViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val jakartaZone = DefaultLedgerCalculator.JAKARTA_ZONE
    private val fixedInstant: Instant = LocalDateTime.of(2026, 12, 18, 15, 0)
        .atZone(jakartaZone)
        .toInstant()
    private val fixedClock: Clock = Clock.fixed(fixedInstant, jakartaZone)

    private fun createViewModel(
        repo: KasakuRepository,
        idGenerator: () -> String = { "generated-tx-id" },
    ): TransactionFormViewModel =
        TransactionFormViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
            idGenerator = idGenerator,
        )

    @Test
    fun liveCapitalEffectPreview_updatesWhenTogglingTypeWalletsTargetBookAndTransferSubtype() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))

        val vm = createViewModel(repo)
        vm.initialize(txId = null, initialBookKind = BookKind.PERSONAL)

        // Personal wallet -> Personal book expense -> NONE
        assertEquals(CapitalEffect.NONE, vm.uiState.value.capitalPreview.effect)

        // Toggle target book to Business while keeping Personal wallet -> CAPITAL_IN
        vm.selectBook("book-business")
        assertEquals(CapitalEffect.CAPITAL_IN, vm.uiState.value.capitalPreview.effect)

        // Switch source wallet to Business wallet for Business book -> NONE
        vm.selectWallet("wallet-tahapan")
        assertEquals(CapitalEffect.NONE, vm.uiState.value.capitalPreview.effect)

        // Toggle target book to Personal while spending from Business wallet -> CAPITAL_OUT
        vm.selectBook("book-personal")
        assertEquals(CapitalEffect.CAPITAL_OUT, vm.uiState.value.capitalPreview.effect)

        // Switch to TRANSFER and test transfer subtypes
        vm.selectType(TxType.TRANSFER)

        vm.selectTransferSubtype(TransferSubtype.SETOR_BALIK_MODAL)
        assertEquals("wallet-xpresi", vm.uiState.value.walletId)
        assertEquals("wallet-tahapan", vm.uiState.value.toWalletId)
        assertEquals(CapitalEffect.CAPITAL_IN, vm.uiState.value.capitalPreview.effect)

        vm.selectTransferSubtype(TransferSubtype.AMBIL_MODAL)
        assertEquals("wallet-tahapan", vm.uiState.value.walletId)
        assertEquals("wallet-xpresi", vm.uiState.value.toWalletId)
        assertEquals(CapitalEffect.CAPITAL_OUT, vm.uiState.value.capitalPreview.effect)

        vm.selectTransferSubtype(TransferSubtype.BAGI_UNTUNG)
        assertEquals("wallet-tahapan", vm.uiState.value.walletId)
        assertEquals("wallet-xpresi", vm.uiState.value.toWalletId)
        assertEquals(CapitalEffect.PROFIT_SHARE, vm.uiState.value.capitalPreview.effect)
    }

    @Test
    fun save_withZeroOrInvalidAmount_setsIndonesianValidationErrorWithoutCallingRepository() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))

        val vm = createViewModel(repo)
        vm.initialize(txId = null, initialBookKind = BookKind.PERSONAL)

        vm.updateAmountInput("0")
        vm.save()

        assertNotNull(vm.uiState.value.amountError)
        assertTrue(repo.savedTransactions.isEmpty())

        vm.updateAmountInput("abc")
        vm.save()

        assertNotNull(vm.uiState.value.amountError)
        assertTrue(repo.savedTransactions.isEmpty())
    }

    @Test
    fun save_valid877kReturnTransfer_callsRepositoryWithCapitalIn() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))

        val vm = createViewModel(repo)
        vm.initialize(txId = null, initialBookKind = BookKind.BUSINESS)

        vm.selectType(TxType.TRANSFER)
        vm.selectWallet("wallet-xpresi")
        vm.selectToWallet("wallet-tahapan")
        vm.updateAmountInput("877.000")
        vm.updateNote("Balik modal")
        vm.save()

        assertNull(vm.uiState.value.amountError)
        assertTrue(vm.uiState.value.isCompleted)
        assertEquals(1, repo.savedTransactions.size)

        val saved = repo.savedTransactions.single()
        assertEquals(TxType.TRANSFER, saved.type)
        assertEquals("wallet-xpresi", saved.walletId)
        assertEquals("wallet-tahapan", saved.toWalletId)
        assertEquals(877_000L, saved.amount)
        assertEquals(CapitalEffect.CAPITAL_IN, saved.capitalEffect)
        assertEquals(TxStatus.CONFIRMED, saved.status)
    }

    @Test
    fun businessExpense_attachesPurchaseItemsAndEditSoftDeletesExistingTransaction() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val existingTx = Transaction(
            id = "tx-existing",
            type = TxType.EXPENSE,
            status = TxStatus.CONFIRMED,
            walletId = "wallet-tahapan",
            bookId = "book-business",
            amount = 150_000L,
            occurredAtMillis = fixedInstant.toEpochMilli(),
            merchant = "Toko Kue",
            categoryId = "cat-biz-bahan",
        )
        val existingItem = PurchaseItem(
            id = "pi-1",
            transactionId = "tx-existing",
            nameRaw = "Mentega Anchor",
            qtyLabel = "1 kg",
            contentQty = 1000.0,
            contentUnit = "gram",
            price = 150_000L,
        )
        repo.setSeed(
            preset.copy(
                transactions = listOf(existingTx),
                purchaseItems = listOf(existingItem),
            ),
        )

        val vm = createViewModel(repo)
        vm.initialize(txId = "tx-existing", initialBookKind = BookKind.BUSINESS)

        assertTrue(vm.uiState.value.isEditMode)
        assertEquals("150000", vm.uiState.value.amountInput)
        assertEquals("Toko Kue", vm.uiState.value.merchant)
        assertEquals(1, vm.uiState.value.purchaseItems.size)

        vm.addPurchaseItemRow()
        val secondRowId = vm.uiState.value.purchaseItems.last().id
        vm.updatePurchaseItem(
            id = secondRowId,
            nameRaw = "Gula Pasir",
            qtyLabel = "2 kg",
            priceInput = "34000",
        )
        vm.updateAmountInput("184000")
        vm.save()

        assertTrue(vm.uiState.value.isCompleted)
        val (_, savedItems) = repo.savedItemsHistory.last()
        assertEquals(2, savedItems.size)
        assertEquals("Gula Pasir", savedItems.last().nameRaw)
        assertEquals(34_000L, savedItems.last().price)

        // Delete existing transaction soft-deletes it
        vm.delete()
        assertEquals(listOf("tx-existing"), repo.softDeletedTransactionIds)
    }

    @Test
    fun selectTransferSubtype_pindahTabunganWithOneWalletPerBook_keepsValidSubtypeAndMatchesCapitalPreview() = runTest {
        val repo = FakeKasakuRepository()
        // Preset has 1 Personal wallet (wallet-xpresi) and 1 Business wallet (wallet-tahapan)
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))

        val vm = createViewModel(repo)
        vm.initialize(txId = null, initialBookKind = BookKind.BUSINESS)
        vm.selectType(TxType.TRANSFER)

        assertFalse(vm.uiState.value.canTransferSameBook)
        assertEquals(TransferSubtype.AMBIL_MODAL, vm.uiState.value.transferSubtype)
        assertEquals(CapitalEffect.CAPITAL_OUT, vm.uiState.value.capitalPreview.effect)

        // Attempting to select PINDAH_TABUNGAN when no book has >= 2 active wallets must not create contradictory state
        vm.selectTransferSubtype(TransferSubtype.PINDAH_TABUNGAN)

        assertNotEquals(TransferSubtype.PINDAH_TABUNGAN, vm.uiState.value.transferSubtype)
        assertEquals(TransferSubtype.AMBIL_MODAL, vm.uiState.value.transferSubtype)
        assertEquals(CapitalEffect.CAPITAL_OUT, vm.uiState.value.capitalPreview.effect)
    }

    @Test
    fun selectTransferSubtype_pindahTabunganWhenAnotherBookHasTwoWallets_switchesWalletsToSameBook() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val extraPersonalWallet = Wallet(
            id = "wallet-cash-personal",
            bookId = "book-personal",
            name = "Tunai Pribadi",
            bankLabel = "Tunai",
            openingDate = LocalDate.of(2026, 12, 18),
        )
        repo.setSeed(preset.copy(wallets = preset.wallets + extraPersonalWallet))

        val vm = createViewModel(repo)
        vm.initialize(txId = null, initialBookKind = BookKind.BUSINESS)
        vm.selectType(TxType.TRANSFER)

        assertTrue(vm.uiState.value.canTransferSameBook)
        assertEquals("wallet-tahapan", vm.uiState.value.walletId)
        assertEquals("wallet-xpresi", vm.uiState.value.toWalletId)
        assertEquals(TransferSubtype.AMBIL_MODAL, vm.uiState.value.transferSubtype)

        vm.selectTransferSubtype(TransferSubtype.PINDAH_TABUNGAN)

        assertEquals(TransferSubtype.PINDAH_TABUNGAN, vm.uiState.value.transferSubtype)
        assertEquals("wallet-xpresi", vm.uiState.value.walletId)
        assertEquals("wallet-cash-personal", vm.uiState.value.toWalletId)
        assertEquals(CapitalEffect.NONE, vm.uiState.value.capitalPreview.effect)
    }

    @Test
    fun addPurchaseItemRow_usesInjectedIdGenerator() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))
        var seq = 0
        val vm = createViewModel(repo) { "gen-${++seq}" }
        vm.initialize(txId = null, initialBookKind = BookKind.BUSINESS)

        vm.addPurchaseItemRow()
        vm.addPurchaseItemRow()

        assertEquals(listOf("gen-1", "gen-2"), vm.uiState.value.purchaseItems.map { it.id })
    }

    @Test
    fun saveAndDelete_whenRepositoryThrows_resetIsSavingAndSurfaceFormError() = runTest {
        val baseRepo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val existingTx = Transaction(
            id = "tx-fail-edit",
            type = TxType.EXPENSE,
            status = TxStatus.CONFIRMED,
            walletId = "wallet-xpresi",
            bookId = "book-personal",
            amount = 50_000L,
            occurredAtMillis = fixedInstant.toEpochMilli(),
            merchant = "Warung",
            categoryId = "cat-pers-makan",
        )
        baseRepo.setSeed(preset.copy(transactions = listOf(existingTx)))
        val failingRepo = object : KasakuRepository by baseRepo {
            override suspend fun saveTransactionWithItems(transaction: Transaction, items: List<PurchaseItem>) {
                error("Disk full")
            }

            override suspend fun softDeleteTransaction(id: String, deletedAt: Long) {
                error("Delete failed")
            }
        }

        val vm = createViewModel(failingRepo)
        vm.initialize(txId = "tx-fail-edit", initialBookKind = BookKind.PERSONAL)

        vm.save()
        assertFalse(vm.uiState.value.isSaving)
        assertFalse(vm.uiState.value.isCompleted)
        assertNotNull(vm.uiState.value.formError)

        vm.delete()
        assertFalse(vm.uiState.value.isSaving)
        assertFalse(vm.uiState.value.isCompleted)
        assertNotNull(vm.uiState.value.formError)
    }

    @Test
    fun syncTransferSubtypeFromWallets_handlesCrossBookSameKindAndPreservesBagiUntung() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val secondPersonalBook = Book(
            id = "book-personal-2",
            name = "Tabungan Keluarga",
            kind = BookKind.PERSONAL,
        )
        val secondPersonalBookWallet = Wallet(
            id = "wallet-keluarga",
            bookId = "book-personal-2",
            name = "Mandiri Keluarga",
            bankLabel = "Mandiri",
            openingDate = LocalDate.of(2026, 12, 18),
        )
        val extraBusinessWallet = Wallet(
            id = "wallet-biz-cash",
            bookId = "book-business",
            name = "Kas Tunai Usaha",
            bankLabel = "Tunai",
            openingDate = LocalDate.of(2026, 12, 18),
        )
        repo.setSeed(
            preset.copy(
                books = preset.books + secondPersonalBook,
                wallets = preset.wallets + secondPersonalBookWallet + extraBusinessWallet,
            ),
        )

        val vm = createViewModel(repo)
        vm.initialize(txId = null, initialBookKind = BookKind.PERSONAL)
        vm.selectType(TxType.TRANSFER)

        // Two distinct PERSONAL books -> never stays PINDAH_TABUNGAN, saves cleanly with NONE
        vm.selectWallet("wallet-xpresi")
        vm.selectToWallet("wallet-keluarga")
        assertNotEquals(TransferSubtype.PINDAH_TABUNGAN, vm.uiState.value.transferSubtype)
        assertEquals(CapitalEffect.NONE, vm.uiState.value.capitalPreview.effect)

        vm.updateAmountInput("50000")
        vm.save()
        assertTrue(vm.uiState.value.isCompleted)
        assertNull(vm.uiState.value.formError)

        // Same book -> PINDAH_TABUNGAN
        vm.selectWallet("wallet-tahapan")
        vm.selectToWallet("wallet-biz-cash")
        assertEquals(TransferSubtype.PINDAH_TABUNGAN, vm.uiState.value.transferSubtype)
        assertEquals(CapitalEffect.NONE, vm.uiState.value.capitalPreview.effect)

        // PERSONAL -> BUSINESS -> SETOR_BALIK_MODAL
        vm.selectWallet("wallet-xpresi")
        vm.selectToWallet("wallet-tahapan")
        assertEquals(TransferSubtype.SETOR_BALIK_MODAL, vm.uiState.value.transferSubtype)
        assertEquals(CapitalEffect.CAPITAL_IN, vm.uiState.value.capitalPreview.effect)

        // BUSINESS -> PERSONAL -> defaults to AMBIL_MODAL, preserves BAGI_UNTUNG if selected
        vm.selectWallet("wallet-tahapan")
        vm.selectToWallet("wallet-xpresi")
        assertEquals(TransferSubtype.AMBIL_MODAL, vm.uiState.value.transferSubtype)
        assertEquals(CapitalEffect.CAPITAL_OUT, vm.uiState.value.capitalPreview.effect)

        vm.selectTransferSubtype(TransferSubtype.BAGI_UNTUNG)
        vm.selectToWallet("wallet-keluarga")
        assertEquals(TransferSubtype.BAGI_UNTUNG, vm.uiState.value.transferSubtype)
        assertEquals(CapitalEffect.PROFIT_SHARE, vm.uiState.value.capitalPreview.effect)
    }

    @Test
    fun directOcrSingleCandidate_prefillsFormAndPersistsReceiptSource() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))
        val holder = PendingImportHolder()
        val fakeService = object : ExtractionService {
            override suspend fun extract(input: ExtractionInput): ExtractionResult {
                return ExtractionResult.Success(
                    provider = ExtractionProvider.ON_DEVICE_OCR,
                    candidates = listOf(
                        CandidateTx(
                            type = TxType.EXPENSE,
                            amount = 85_000L,
                            merchant = "Toko Bahan Kue",
                            walletHint = "Tahapan",
                            suggestedCategory = "Bahan",
                            items = listOf(
                                CandidateItem(
                                    nameRaw = "Mentega Wisman",
                                    qtyLabel = "1 kaleng",
                                    contentQty = 1000.0,
                                    contentUnit = "gram",
                                    price = 85_000L,
                                ),
                            ),
                            confidence = 0.85f,
                            rawText = "TOKO BAHAN KUE 85.000",
                        ),
                    ),
                )
            }

            override suspend fun testConnection(apiKey: String, model: String): GeminiConnectionTestResult {
                return GeminiConnectionTestResult.Success(model)
            }
        }

        val vm = TransactionFormViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
            idGenerator = { "ocr-tx-id" },
            extractionService = fakeService,
            pendingImportHolder = holder,
        )
        vm.initialize(txId = null, initialBookKind = BookKind.PERSONAL)

        var multiCalled = false
        vm.extractWithInput(
            input = ExtractionInput.Text("TOKO BAHAN KUE 85.000"),
            hint = ImageHint.RECEIPT,
            onMultiCandidatesReady = { multiCalled = true },
        )

        assertFalse(multiCalled)
        assertEquals("85000", vm.uiState.value.amountInput)
        assertEquals("Toko Bahan Kue", vm.uiState.value.merchant)
        assertEquals("wallet-tahapan", vm.uiState.value.walletId)
        assertEquals("book-business", vm.uiState.value.bookId)
        assertEquals(ExtractionProvider.ON_DEVICE_OCR, vm.uiState.value.scanResultProvider)
        assertEquals(1, vm.uiState.value.purchaseItems.size)

        vm.save()
        assertTrue(vm.uiState.value.isCompleted)
        val saved = repo.observeTransactions().first().first { it.id == "ocr-tx-id" }
        assertEquals(TxSource.RECEIPT_PHOTO, saved.source)
        assertEquals(85_000L, saved.amount)
        assertEquals("TOKO BAHAN KUE 85.000", saved.rawText)
    }

    @Test
    fun directOcrMultipleCandidates_queuesPendingImportAndTriggersReviewCallback() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))
        val holder = PendingImportHolder()
        val fakeService = object : ExtractionService {
            override suspend fun extract(input: ExtractionInput): ExtractionResult {
                return ExtractionResult.Success(
                    provider = ExtractionProvider.GEMINI_AI,
                    candidates = listOf(
                        CandidateTx(type = TxType.EXPENSE, amount = 25_000L, merchant = "Warung A"),
                        CandidateTx(type = TxType.INCOME, amount = 150_000L, merchant = "Transfer Masuk"),
                    ),
                )
            }

            override suspend fun testConnection(apiKey: String, model: String): GeminiConnectionTestResult {
                return GeminiConnectionTestResult.Success(model)
            }
        }

        val vm = TransactionFormViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
            idGenerator = { "id-gen" },
            extractionService = fakeService,
            pendingImportHolder = holder,
        )
        vm.initialize(txId = null, initialBookKind = BookKind.PERSONAL)

        var multiCalled = false
        vm.extractWithInput(
            input = ExtractionInput.Text("mutasi"),
            hint = ImageHint.BANK_MUTATION,
            onMultiCandidatesReady = { multiCalled = true },
        )

        assertTrue(multiCalled)
        val payload = holder.payload.value
        assertNotNull(payload)
        assertEquals(2, payload!!.candidates.size)
        assertEquals(ExtractionProvider.GEMINI_AI, payload.provider)
    }

    @Test
    fun mixedReceipt_splitsIntoBusinessAndPersonalTransactionsWithCapitalEffect() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val matGula = id.kasaku.app.domain.model.Material(
            id = "mat-gula",
            bookId = "book-business",
            name = "Gula Pasir",
            kind = id.kasaku.app.domain.model.MaterialKind.INGREDIENT,
            baseUnit = "gr",
        )
        val matDancow = id.kasaku.app.domain.model.Material(
            id = "mat-dancow",
            bookId = "book-business",
            name = "Dancow",
            kind = id.kasaku.app.domain.model.MaterialKind.INGREDIENT,
            baseUnit = "pcs",
        )
        repo.setSeed(preset.copy(materials = listOf(matGula, matDancow)))

        var idCounter = 0
        val fakeService = object : ExtractionService {
            override suspend fun extract(input: ExtractionInput): ExtractionResult = ExtractionResult.Success(
                provider = ExtractionProvider.GEMINI_AI,
                candidates = listOf(
                    CandidateTx(
                        type = TxType.EXPENSE,
                        amount = 67_463L,
                        merchant = "MK5",
                        items = listOf(
                            id.kasaku.app.ingest.ai.CandidateItem("LAYS SNCK 105G", "1", 1.0, "pcs", 13_233L),
                            id.kasaku.app.ingest.ai.CandidateItem("MK GULA PASIR MK 1KG", "1", 1.0, "kg", 18_000L),
                            id.kasaku.app.ingest.ai.CandidateItem("DANCOW SB SCH 26gx2s", "5.00 x Rp7246", 5.0, "pcs", 36_230L),
                        ),
                    ),
                ),
            )

            override suspend fun testConnection(apiKey: String, model: String) =
                GeminiConnectionTestResult.Success(model)
        }

        val vm = TransactionFormViewModel(
            repository = repo,
            ledgerCalculator = DefaultLedgerCalculator(),
            clock = fixedClock,
            idGenerator = { "gen-${++idCounter}" },
            extractionService = fakeService,
        )
        vm.initialize(txId = null, initialBookKind = BookKind.PERSONAL)
        vm.extractWithInput(ExtractionInput.Text("mk5"), ImageHint.UNKNOWN) {}

        val st = vm.uiState.value
        assertTrue(st.isSplitMode)
        assertEquals(2, st.splitBusinessCount)
        assertEquals(1, st.splitPersonalCount)
        assertEquals(54_230L, st.splitBusinessTotal)
        assertEquals(13_233L, st.splitPersonalTotal)
        assertEquals(0L, st.splitDiffFromReceipt)

        vm.save()
        assertTrue(vm.uiState.value.isCompleted)
        assertEquals(2, repo.savedItemsHistory.size)

        val savedTxs = repo.observeTransactions().first()
        val bizTx = savedTxs.first { it.bookId == "book-business" }
        val persTx = savedTxs.first { it.bookId == "book-personal" }
        val bizItems = repo.savedItemsHistory.first { it.first == bizTx.id }.second
        val persItems = repo.savedItemsHistory.first { it.first == persTx.id }.second

        assertEquals(54_230L, bizTx.amount)
        assertEquals(CapitalEffect.CAPITAL_IN, bizTx.capitalEffect)
        assertEquals(2, bizItems.size)
        assertEquals("mat-dancow", bizItems.last().materialId)
        assertEquals(10.0, bizItems.last().contentQty, 0.01)

        assertEquals(13_233L, persTx.amount)
        assertEquals(CapitalEffect.NONE, persTx.capitalEffect)
        assertEquals(1, persItems.size)
        assertNull(persItems.first().materialId)
    }
}
