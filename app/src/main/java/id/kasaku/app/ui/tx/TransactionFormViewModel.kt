package id.kasaku.app.ui.tx

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.FundingPocket
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ingest.ai.CandidateTx
import id.kasaku.app.ingest.ai.ExtractionError
import id.kasaku.app.ingest.ai.ExtractionInput
import id.kasaku.app.ingest.ai.ExtractionProvider
import id.kasaku.app.ingest.ai.ExtractionResult
import id.kasaku.app.ingest.ai.ExtractionService
import id.kasaku.app.ingest.ai.ImageHint
import id.kasaku.app.ingest.ai.PendingImportHolder
import id.kasaku.app.ingest.ai.PendingImportPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

enum class TransferSubtype(val label: String) {
    SETOR_BALIK_MODAL("Setor/Balik Modal"),
    AMBIL_MODAL("Ambil Modal"),
    BAGI_UNTUNG("Bagi Untung"),
    PINDAH_TABUNGAN("Pindah Tabungan"),
}

enum class TxAmountError {
    INVALID_AMOUNT,
    ZERO_AMOUNT,
}

enum class TxFormError {
    SELECT_WALLET,
    SELECT_DEST_WALLET,
    SAME_WALLET,
    SAME_BOOK_ONLY,
    SAVE_FAILED,
    DELETE_FAILED,
}

data class CapitalEffectPreview(
    val effect: CapitalEffect = CapitalEffect.NONE,
    val title: String = "Tidak Mengubah Hak Modal",
    val description: String = "Transaksi internal buku yang sama.",
    val badgeColorKey: String = "neutral",
)

data class PurchaseItemDraft(
    val id: String,
    val materialId: String? = null,
    val nameRaw: String = "",
    val qtyLabel: String = "",
    val contentQtyInput: String = "",
    val contentUnit: String = "",
    val priceInput: String = "",
    val assignedBookKind: BookKind? = null,
    val createdAt: Long = 0L,
)

data class TransactionFormUiState(
    val isEditMode: Boolean = false,
    val editingTxId: String? = null,
    val type: TxType = TxType.EXPENSE,
    val amountInput: String = "",
    val amountError: String? = null,
    val amountErrorCode: TxAmountError? = null,
    val formError: String? = null,
    val formErrorCode: TxFormError? = null,
    val walletId: String = "",
    val toWalletId: String? = null,
    val bookId: String = "",
    val categoryId: String? = null,
    val partnerId: String? = null,
    val fundingPocket: FundingPocket = FundingPocket.OPERATING,
    val transferSubtype: TransferSubtype = TransferSubtype.PINDAH_TABUNGAN,
    val occurredAtMillis: Long = 0L,
    val merchant: String = "",
    val note: String = "",
    val capitalPreview: CapitalEffectPreview = CapitalEffectPreview(),
    val purchaseItems: List<PurchaseItemDraft> = emptyList(),
    val books: List<Book> = emptyList(),
    val wallets: List<Wallet> = emptyList(),
    val categories: List<Category> = emptyList(),
    val partners: List<Partner> = emptyList(),
    val materials: List<Material> = emptyList(),
    val showPurchaseItemsSection: Boolean = false,
    val showPartnerPicker: Boolean = false,
    val canTransferSameBook: Boolean = false,
    val isSplitMode: Boolean = false,
    val splitBusinessCount: Int = 0,
    val splitPersonalCount: Int = 0,
    val splitBusinessTotal: Long = 0L,
    val splitPersonalTotal: Long = 0L,
    val splitDiffFromReceipt: Long = 0L,
    val isExtracting: Boolean = false,
    val scanResultProvider: ExtractionProvider? = null,
    val scanFallbackError: ExtractionError? = null,
    val scanFallbackDetail: String? = null,
    val scanItemCount: Int = 0,
    val scanRawAiSnippet: String? = null,
    val scanError: String? = null,
    val scanEmptyError: Boolean = false,
    val scanSource: TxSource? = null,
    val scanRawText: String? = null,
    val scanAiConfidence: Float? = null,
    val scanMatchedMaterials: List<String> = emptyList(),
    val scanUnmatchedItems: List<String> = emptyList(),
    val isSaving: Boolean = false,
    val isCompleted: Boolean = false,
    val isLoading: Boolean = true,
)

@HiltViewModel
class TransactionFormViewModel(
    private val repository: KasakuRepository,
    private val ledgerCalculator: LedgerCalculator,
    private val clock: Clock,
    private val idGenerator: () -> String,
    private val extractionService: ExtractionService? = null,
    private val pendingImportHolder: PendingImportHolder? = null,
) : ViewModel() {

    @Inject
    constructor(
        repository: KasakuRepository,
        ledgerCalculator: LedgerCalculator,
        extractionService: ExtractionService,
        pendingImportHolder: PendingImportHolder,
    ) : this(
        repository = repository,
        ledgerCalculator = ledgerCalculator,
        clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE),
        idGenerator = { UUID.randomUUID().toString() },
        extractionService = extractionService,
        pendingImportHolder = pendingImportHolder,
    )

    private data class ReferenceBundle(
        val books: List<Book>,
        val wallets: List<Wallet>,
        val categories: List<Category>,
        val partners: List<Partner>,
        val materials: List<Material>,
    )

    private data class DerivedCapitalContext(
        val sourceWallet: Wallet?,
        val destWallet: Wallet?,
        val sourceKind: BookKind,
        val targetBookKind: BookKind,
        val effect: CapitalEffect,
    )

    private val _uiState = MutableStateFlow(
        TransactionFormUiState(occurredAtMillis = clock.millis()),
    )
    val uiState: StateFlow<TransactionFormUiState> = _uiState.asStateFlow()

    private var initializedKey: Pair<String?, BookKind>? = null
    private var existingTx: Transaction? = null
    private var latestReference: ReferenceBundle? = null

    init {
        viewModelScope.launch {
            combine(
                repository.observeBooks(),
                repository.observeWallets(),
                repository.observeCategories(),
                repository.observePartners(),
                repository.observeMaterials(),
            ) { books, wallets, categories, partners, materials ->
                buildReferenceBundle(books, wallets, categories, partners, materials)
            }.collect { bundle ->
                latestReference = bundle
                applyReferenceBundle(bundle)
            }
        }
    }

    fun initialize(txId: String?, initialBookKind: BookKind) {
        val key = txId to initialBookKind
        if (initializedKey == key && !_uiState.value.isLoading) return
        initializedKey = key

        viewModelScope.launch {
            val bundle = latestReference ?: buildReferenceBundle(
                books = repository.observeBooks().first(),
                wallets = repository.observeWallets().first(),
                categories = repository.observeCategories().first(),
                partners = repository.observePartners().first(),
                materials = repository.observeMaterials().first(),
            ).also { latestReference = it }

            if (txId != null) {
                val tx = repository.getTransactionById(txId)
                if (tx != null) {
                    existingTx = tx
                    val items = repository.observePurchaseItems().first()
                        .filter { it.deletedAt == null && it.transactionId == tx.id }
                        .map { item ->
                            PurchaseItemDraft(
                                id = item.id,
                                materialId = item.materialId,
                                nameRaw = item.nameRaw,
                                qtyLabel = item.qtyLabel,
                                contentQtyInput = if (item.contentQty > 0.0) {
                                    item.contentQty.toString().removeSuffix(".0")
                                } else {
                                    ""
                                },
                                contentUnit = item.contentUnit,
                                priceInput = if (item.price > 0L) item.price.toString() else "",
                                createdAt = item.createdAt,
                            )
                        }

                    val subtype = inferTransferSubtype(
                        type = tx.type,
                        walletId = tx.walletId,
                        toWalletId = tx.toWalletId,
                        capitalEffect = tx.capitalEffect,
                        bundle = bundle,
                    )

                    _uiState.update { current ->
                        recomputeDerivedFields(
                            current.copy(
                                isEditMode = true,
                                editingTxId = tx.id,
                                type = tx.type,
                                amountInput = if (tx.amount > 0L) tx.amount.toString() else "",
                                amountError = null,
                                amountErrorCode = null,
                                formError = null,
                                formErrorCode = null,
                                walletId = tx.walletId,
                                toWalletId = tx.toWalletId,
                                bookId = tx.bookId,
                                categoryId = tx.categoryId,
                                partnerId = tx.partnerId ?: defaultPartnerId(bundle.partners),
                                fundingPocket = tx.fundingPocket,
                                transferSubtype = subtype,
                                occurredAtMillis = tx.occurredAtMillis,
                                merchant = tx.merchant,
                                note = tx.note,
                                purchaseItems = items,
                                books = bundle.books,
                                wallets = bundle.wallets,
                                categories = bundle.categories,
                                partners = bundle.partners,
                                materials = bundle.materials,
                                isCompleted = false,
                                isLoading = false,
                            ),
                        )
                    }
                    return@launch
                }
            }

            existingTx = null
            val targetBook = bundle.books.firstOrNull { it.kind == initialBookKind }
                ?: bundle.books.firstOrNull()
            val defaultWallet = targetBook?.let { book ->
                bundle.wallets.firstOrNull { it.bookId == book.id }
            } ?: bundle.wallets.firstOrNull()
            val defaultDestWallet = bundle.wallets.firstOrNull { it.id != defaultWallet?.id }
            val defaultCategory = targetBook?.let { book ->
                bundle.categories.firstOrNull { it.bookKind == book.kind }
            }

            _uiState.update { current ->
                recomputeDerivedFields(
                    current.copy(
                        isEditMode = false,
                        editingTxId = null,
                        type = TxType.EXPENSE,
                        amountInput = "",
                        amountError = null,
                        amountErrorCode = null,
                        formError = null,
                        formErrorCode = null,
                        walletId = defaultWallet?.id.orEmpty(),
                        toWalletId = defaultDestWallet?.id,
                        bookId = targetBook?.id.orEmpty(),
                        categoryId = defaultCategory?.id,
                        partnerId = defaultPartnerId(bundle.partners),
                        transferSubtype = TransferSubtype.PINDAH_TABUNGAN,
                        occurredAtMillis = clock.millis(),
                        merchant = "",
                        note = "",
                        purchaseItems = emptyList(),
                        books = bundle.books,
                        wallets = bundle.wallets,
                        categories = bundle.categories,
                        partners = bundle.partners,
                        materials = bundle.materials,
                        isCompleted = false,
                        isLoading = false,
                    ),
                )
            }
        }
    }

    private fun applyReferenceBundle(bundle: ReferenceBundle) {
        _uiState.update { current ->
            val fallbackBookId = current.bookId.takeIf { id -> bundle.books.any { it.id == id } }
                ?: bundle.books.firstOrNull()?.id.orEmpty()
            val fallbackWalletId = current.walletId.takeIf { id -> bundle.wallets.any { it.id == id } }
                ?: bundle.wallets.firstOrNull { it.bookId == fallbackBookId }?.id
                ?: bundle.wallets.firstOrNull()?.id.orEmpty()
            val fallbackToWalletId = current.toWalletId?.takeIf { id -> bundle.wallets.any { it.id == id } }
                ?: bundle.wallets.firstOrNull { it.id != fallbackWalletId }?.id
            val fallbackPartnerId = current.partnerId?.takeIf { id -> bundle.partners.any { it.id == id } }
                ?: defaultPartnerId(bundle.partners)

            recomputeDerivedFields(
                current.copy(
                    books = bundle.books,
                    wallets = bundle.wallets,
                    categories = bundle.categories,
                    partners = bundle.partners,
                    materials = bundle.materials,
                    bookId = fallbackBookId,
                    walletId = fallbackWalletId,
                    toWalletId = fallbackToWalletId,
                    partnerId = fallbackPartnerId,
                ),
            )
        }
    }

    fun selectType(type: TxType) {
        _uiState.update { current ->
            val bookKind = current.books.firstOrNull { it.id == current.bookId }?.kind ?: BookKind.PERSONAL
            val validCat = current.categoryId?.takeIf { catId ->
                current.categories.any { it.id == catId && it.bookKind == bookKind }
            } ?: current.categories.firstOrNull { it.bookKind == bookKind }?.id

            val nextToWallet = if (type == TxType.TRANSFER) {
                current.toWalletId?.takeIf { it != current.walletId }
                    ?: current.wallets.firstOrNull { it.id != current.walletId }?.id
            } else {
                current.toWalletId
            }

            val updated = current.copy(
                type = type,
                toWalletId = nextToWallet,
                categoryId = if (type == TxType.TRANSFER) null else validCat,
                formError = null,
                formErrorCode = null,
            )
            val syncedSubtype = if (type == TxType.TRANSFER) {
                syncTransferSubtypeFromWallets(updated)
            } else {
                updated.transferSubtype
            }
            recomputeDerivedFields(updated.copy(transferSubtype = syncedSubtype))
        }
    }

    fun updateAmountInput(input: String) {
        _uiState.update { current ->
            recomputeDerivedFields(
                current.copy(
                    amountInput = input,
                    amountError = null,
                    amountErrorCode = null,
                    formError = null,
                    formErrorCode = null,
                ),
            )
        }
    }

    fun addQuickAmount(delta: Long) {
        val currentAmount = Rupiah.parse(_uiState.value.amountInput) ?: 0L
        val next = (currentAmount + delta).coerceAtLeast(0L)
        updateAmountInput(next.toString())
    }

    fun selectWallet(walletId: String) {
        _uiState.update { current ->
            val nextToWallet = if (current.type == TxType.TRANSFER && current.toWalletId == walletId) {
                current.wallets.firstOrNull { it.id != walletId }?.id
            } else {
                current.toWalletId
            }
            val updated = current.copy(
                walletId = walletId,
                toWalletId = nextToWallet,
                formError = null,
                formErrorCode = null,
            )
            val syncedSubtype = if (updated.type == TxType.TRANSFER) {
                syncTransferSubtypeFromWallets(updated)
            } else {
                updated.transferSubtype
            }
            recomputeDerivedFields(updated.copy(transferSubtype = syncedSubtype))
        }
    }

    fun selectToWallet(toWalletId: String) {
        _uiState.update { current ->
            val updated = current.copy(
                toWalletId = toWalletId,
                formError = null,
                formErrorCode = null,
            )
            val syncedSubtype = if (updated.type == TxType.TRANSFER) {
                syncTransferSubtypeFromWallets(updated)
            } else {
                updated.transferSubtype
            }
            recomputeDerivedFields(updated.copy(transferSubtype = syncedSubtype))
        }
    }

    fun selectBook(bookId: String) {
        _uiState.update { current ->
            val targetKind = current.books.firstOrNull { it.id == bookId }?.kind ?: BookKind.PERSONAL
            val validCat = current.categoryId?.takeIf { catId ->
                current.categories.any { it.id == catId && it.bookKind == targetKind }
            } ?: current.categories.firstOrNull { it.bookKind == targetKind }?.id

            recomputeDerivedFields(
                current.copy(
                    bookId = bookId,
                    categoryId = if (current.type == TxType.TRANSFER) null else validCat,
                    formError = null,
                    formErrorCode = null,
                ),
            )
        }
    }

    fun selectTransferSubtype(subtype: TransferSubtype) {
        _uiState.update { current ->
            val booksById = current.books.associateBy { it.id }
            val personalWallets = current.wallets.filter { booksById[it.bookId]?.kind == BookKind.PERSONAL }
            val businessWallets = current.wallets.filter { booksById[it.bookId]?.kind == BookKind.BUSINESS }

            val currentSourceKind = current.wallets.firstOrNull { it.id == current.walletId }
                ?.let { booksById[it.bookId]?.kind }
            val currentDestKind = current.wallets.firstOrNull { it.id == current.toWalletId }
                ?.let { booksById[it.bookId]?.kind }

            var nextWalletId = current.walletId
            var nextToWalletId = current.toWalletId

            when (subtype) {
                TransferSubtype.SETOR_BALIK_MODAL -> {
                    if (currentSourceKind != BookKind.PERSONAL && personalWallets.isNotEmpty()) {
                        nextWalletId = personalWallets.first().id
                    }
                    if (currentDestKind != BookKind.BUSINESS && businessWallets.isNotEmpty()) {
                        nextToWalletId = businessWallets.first().id
                    }
                }
                TransferSubtype.AMBIL_MODAL, TransferSubtype.BAGI_UNTUNG -> {
                    if (currentSourceKind != BookKind.BUSINESS && businessWallets.isNotEmpty()) {
                        nextWalletId = businessWallets.first().id
                    }
                    if (currentDestKind != BookKind.PERSONAL && personalWallets.isNotEmpty()) {
                        nextToWalletId = personalWallets.first().id
                    }
                }
                TransferSubtype.PINDAH_TABUNGAN -> {
                    val sourceBookId = current.wallets.firstOrNull { it.id == nextWalletId }?.bookId
                    val sameBookOther = current.wallets.firstOrNull {
                        it.bookId == sourceBookId && it.id != nextWalletId
                    }
                    if (sameBookOther != null) {
                        nextToWalletId = sameBookOther.id
                    } else {
                        val multiWalletGroup = current.wallets
                            .groupBy { it.bookId }
                            .values
                            .firstOrNull { it.size >= 2 }
                        if (multiWalletGroup != null) {
                            nextWalletId = multiWalletGroup[0].id
                            nextToWalletId = multiWalletGroup[1].id
                        } else {
                            val fallbackSubtype = if (current.transferSubtype == TransferSubtype.PINDAH_TABUNGAN) {
                                syncTransferSubtypeFromWallets(current)
                            } else {
                                current.transferSubtype
                            }
                            return@update recomputeDerivedFields(current.copy(transferSubtype = fallbackSubtype))
                        }
                    }
                }
            }

            recomputeDerivedFields(
                current.copy(
                    transferSubtype = subtype,
                    walletId = nextWalletId,
                    toWalletId = nextToWalletId,
                    formError = null,
                    formErrorCode = null,
                ),
            )
        }
    }

    fun selectCategory(categoryId: String?) {
        _uiState.update { current ->
            val catName = current.categories.firstOrNull { it.id == categoryId }?.name.orEmpty().lowercase()
            val bookKind = current.books.firstOrNull { it.id == current.bookId }?.kind
            val autoCapital = !current.isEditMode &&
                current.type == TxType.EXPENSE &&
                bookKind == BookKind.BUSINESS &&
                (catName.contains("peralatan") || catName.contains("alat"))
            current.copy(
                categoryId = categoryId,
                fundingPocket = if (autoCapital) FundingPocket.CAPITAL else current.fundingPocket,
            )
        }
    }

    fun selectFundingPocket(pocket: FundingPocket) {
        _uiState.update { it.copy(fundingPocket = pocket) }
    }

    fun selectPartner(partnerId: String?) {
        _uiState.update { it.copy(partnerId = partnerId) }
    }

    fun updateOccurredDate(localDate: LocalDate) {
        val currentTime = Instant.ofEpochMilli(_uiState.value.occurredAtMillis)
            .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
            .toLocalTime()
        val updatedMillis = localDate.atTime(currentTime)
            .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
            .toInstant()
            .toEpochMilli()
        _uiState.update { it.copy(occurredAtMillis = updatedMillis) }
    }

    fun shiftOccurredDay(deltaDays: Long) {
        val currentDate = Instant.ofEpochMilli(_uiState.value.occurredAtMillis)
            .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
            .toLocalDate()
        updateOccurredDate(currentDate.plusDays(deltaDays))
    }

    fun updateMerchant(merchant: String) {
        _uiState.update { it.copy(merchant = merchant) }
    }

    fun updateNote(note: String) {
        _uiState.update { it.copy(note = note) }
    }

    fun addPurchaseItemRow() {
        _uiState.update { current ->
            val currentKind = current.books.firstOrNull { it.id == current.bookId }?.kind
            val newRow = PurchaseItemDraft(
                id = idGenerator(),
                assignedBookKind = currentKind,
                createdAt = clock.millis(),
            )
            recomputeDerivedFields(current.copy(purchaseItems = current.purchaseItems + newRow))
        }
    }

    fun setPurchaseItemBookKind(id: String, bookKind: BookKind) {
        _uiState.update { current ->
            val updatedRows = current.purchaseItems.map { row ->
                if (row.id == id) row.copy(assignedBookKind = bookKind) else row
            }
            recomputeDerivedFields(current.copy(purchaseItems = updatedRows))
        }
    }

    fun addSplitDiffToPersonal(label: String = "Selisih / pembulatan struk") {
        _uiState.update { current ->
            if (!current.isSplitMode || current.splitDiffFromReceipt <= 0L) return@update current
            val newRow = PurchaseItemDraft(
                id = idGenerator(),
                nameRaw = label,
                qtyLabel = "1",
                contentQtyInput = "1",
                contentUnit = "pcs",
                priceInput = current.splitDiffFromReceipt.toString(),
                assignedBookKind = BookKind.PERSONAL,
                createdAt = clock.millis(),
            )
            recomputeDerivedFields(current.copy(purchaseItems = current.purchaseItems + newRow))
        }
    }

    fun updatePurchaseItem(
        id: String,
        nameRaw: String? = null,
        qtyLabel: String? = null,
        contentQtyInput: String? = null,
        contentUnit: String? = null,
        priceInput: String? = null,
        materialId: String? = null,
        updateMaterialId: Boolean = false,
    ) {
        _uiState.update { current ->
            val updatedRows = current.purchaseItems.map { row ->
                if (row.id != id) {
                    row
                } else {
                    row.copy(
                        nameRaw = nameRaw ?: row.nameRaw,
                        qtyLabel = qtyLabel ?: row.qtyLabel,
                        contentQtyInput = contentQtyInput ?: row.contentQtyInput,
                        contentUnit = contentUnit ?: row.contentUnit,
                        priceInput = priceInput ?: row.priceInput,
                        materialId = if (updateMaterialId) materialId else row.materialId,
                    )
                }
            }
            recomputeDerivedFields(current.copy(purchaseItems = updatedRows))
        }
    }

    fun removePurchaseItem(id: String) {
        _uiState.update { current ->
            recomputeDerivedFields(current.copy(purchaseItems = current.purchaseItems.filterNot { it.id == id }))
        }
    }

    fun save() {
        val state = _uiState.value
        val parsedAmount = Rupiah.parse(state.amountInput)
        if (parsedAmount == null) {
            _uiState.update {
                it.copy(
                    amountError = "Masukkan nominal rupiah yang valid",
                    amountErrorCode = TxAmountError.INVALID_AMOUNT,
                )
            }
            return
        }
        if (parsedAmount <= 0L) {
            _uiState.update {
                it.copy(
                    amountError = "Nominal harus lebih dari Rp 0",
                    amountErrorCode = TxAmountError.ZERO_AMOUNT,
                )
            }
            return
        }

        if (state.walletId.isBlank()) {
            _uiState.update {
                it.copy(
                    formError = "Pilih dompet terlebih dahulu",
                    formErrorCode = TxFormError.SELECT_WALLET,
                )
            }
            return
        }
        if (state.type == TxType.TRANSFER) {
            val allowExternalProfitShare = state.transferSubtype == TransferSubtype.BAGI_UNTUNG
            if (state.toWalletId.isNullOrBlank() && !allowExternalProfitShare) {
                _uiState.update {
                    it.copy(
                        formError = "Pilih dompet tujuan transfer",
                        formErrorCode = TxFormError.SELECT_DEST_WALLET,
                    )
                }
                return
            }
            if (!state.toWalletId.isNullOrBlank() && state.toWalletId == state.walletId) {
                _uiState.update {
                    it.copy(
                        formError = "Dompet asal dan tujuan harus berbeda",
                        formErrorCode = TxFormError.SAME_WALLET,
                    )
                }
                return
            }
        }

        val capitalCtx = deriveCapitalContext(state)
        if (state.type == TxType.TRANSFER && state.transferSubtype == TransferSubtype.PINDAH_TABUNGAN) {
            val srcBookId = capitalCtx.sourceWallet?.bookId
            val dstBookId = capitalCtx.destWallet?.bookId
            if (srcBookId == null || dstBookId == null || srcBookId != dstBookId) {
                _uiState.update {
                    it.copy(
                        formError = "Pindah Tabungan hanya untuk dompet di buku yang sama",
                        formErrorCode = TxFormError.SAME_BOOK_ONLY,
                    )
                }
                return
            }
        }

        val sourceWallet = capitalCtx.sourceWallet
        val derivedEffect = capitalCtx.effect

        val now = clock.millis()
        val previous = existingTx

        if (state.isSplitMode && !state.isEditMode && state.type == TxType.EXPENSE && sourceWallet != null) {
            val bizBook = state.books.firstOrNull { it.kind == BookKind.BUSINESS }
            val persBook = state.books.firstOrNull { it.kind == BookKind.PERSONAL }
            if (bizBook != null && persBook != null) {
                if (state.splitBusinessTotal <= 0L || state.splitPersonalTotal <= 0L) {
                    _uiState.update {
                        it.copy(
                            formError = "Total item Usaha dan Pribadi masing-masing harus lebih dari Rp 0.",
                            formErrorCode = null,
                        )
                    }
                    return
                }
                val sourceKind = capitalCtx.sourceKind
                val defaultKind = capitalCtx.targetBookKind
                val activeDrafts = state.purchaseItems.filter { it.nameRaw.isNotBlank() || (Rupiah.parse(it.priceInput) ?: 0L) > 0L }
                val bizDrafts = activeDrafts.filter { (it.assignedBookKind ?: defaultKind) == BookKind.BUSINESS }
                val persDrafts = activeDrafts.filter { (it.assignedBookKind ?: defaultKind) == BookKind.PERSONAL }

                val bizEffect = ledgerCalculator.deriveCapitalEffect(
                    type = TxType.EXPENSE,
                    sourceWalletBookKind = sourceKind,
                    targetBookKind = BookKind.BUSINESS,
                )
                val persEffect = ledgerCalculator.deriveCapitalEffect(
                    type = TxType.EXPENSE,
                    sourceWalletBookKind = sourceKind,
                    targetBookKind = BookKind.PERSONAL,
                )
                val bizCatId = state.categoryId?.takeIf { id ->
                    state.categories.any { it.id == id && it.bookKind == BookKind.BUSINESS }
                } ?: state.categories.firstOrNull { it.bookKind == BookKind.BUSINESS }?.id
                val persCatId = state.categoryId?.takeIf { id ->
                    state.categories.any { it.id == id && it.bookKind == BookKind.PERSONAL }
                } ?: state.categories.firstOrNull { it.bookKind == BookKind.PERSONAL }?.id
                val splitTag = if (state.merchant.isNotBlank()) "Split dari ${state.merchant.trim()}" else "Split struk"
                val mergedNote = listOf(state.note.trim(), splitTag).filter { it.isNotBlank() }.joinToString(" • ")
                val selfPartnerId = state.partnerId ?: defaultPartnerId(state.partners)

                val bizTxId = idGenerator()
                val bizTx = Transaction(
                    id = bizTxId,
                    type = TxType.EXPENSE,
                    status = TxStatus.CONFIRMED,
                    source = state.scanSource ?: TxSource.MANUAL,
                    walletId = state.walletId,
                    bookId = bizBook.id,
                    amount = state.splitBusinessTotal,
                    occurredAtMillis = state.occurredAtMillis,
                    merchant = state.merchant.trim(),
                    note = mergedNote,
                    categoryId = bizCatId,
                    capitalEffect = bizEffect,
                    fundingPocket = state.fundingPocket,
                    partnerId = if (bizEffect != CapitalEffect.NONE) selfPartnerId else null,
                    aiConfidence = state.scanAiConfidence,
                    rawText = state.scanRawText,
                    createdAt = now,
                    updatedAt = now,
                )
                val bizItems = bizDrafts.map { draft ->
                    PurchaseItem(
                        id = draft.id,
                        transactionId = bizTxId,
                        materialId = draft.materialId,
                        nameRaw = draft.nameRaw.trim(),
                        qtyLabel = draft.qtyLabel.trim(),
                        contentQty = draft.contentQtyInput.toDoubleOrNull() ?: 0.0,
                        contentUnit = draft.contentUnit.trim(),
                        price = Rupiah.parse(draft.priceInput) ?: 0L,
                        createdAt = if (draft.createdAt > 0L) draft.createdAt else now,
                        updatedAt = now,
                    )
                }

                val persTxId = idGenerator()
                val persTx = Transaction(
                    id = persTxId,
                    type = TxType.EXPENSE,
                    status = TxStatus.CONFIRMED,
                    source = state.scanSource ?: TxSource.MANUAL,
                    walletId = state.walletId,
                    bookId = persBook.id,
                    amount = state.splitPersonalTotal,
                    occurredAtMillis = state.occurredAtMillis,
                    merchant = state.merchant.trim(),
                    note = mergedNote,
                    categoryId = persCatId,
                    capitalEffect = persEffect,
                    fundingPocket = FundingPocket.OPERATING,
                    partnerId = if (persEffect != CapitalEffect.NONE) selfPartnerId else null,
                    aiConfidence = state.scanAiConfidence,
                    rawText = state.scanRawText,
                    createdAt = now,
                    updatedAt = now,
                )
                val persItems = persDrafts.map { draft ->
                    PurchaseItem(
                        id = draft.id,
                        transactionId = persTxId,
                        materialId = null,
                        nameRaw = draft.nameRaw.trim(),
                        qtyLabel = draft.qtyLabel.trim(),
                        contentQty = draft.contentQtyInput.toDoubleOrNull() ?: 0.0,
                        contentUnit = draft.contentUnit.trim(),
                        price = Rupiah.parse(draft.priceInput) ?: 0L,
                        createdAt = if (draft.createdAt > 0L) draft.createdAt else now,
                        updatedAt = now,
                    )
                }

                _uiState.update { it.copy(isSaving = true, formError = null, formErrorCode = null) }
                viewModelScope.launch {
                    try {
                        repository.saveTransactionWithItems(bizTx, bizItems)
                        repository.saveTransactionWithItems(persTx, persItems)
                        val matsById = state.materials.associateBy { it.id }.toMutableMap()
                        for (pi in bizItems) {
                            val matId = pi.materialId ?: continue
                            val mat = matsById[matId] ?: continue
                            val updatedMat = id.kasaku.app.ingest.ai.ReceiptMaterialMatcher.appendAliasIfNew(mat, pi.nameRaw, now)
                            if (updatedMat != null) {
                                matsById[matId] = updatedMat
                                repository.upsertMaterial(updatedMat)
                            }
                        }
                        _uiState.update { it.copy(isSaving = false, isCompleted = true) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                formError = e.message?.takeIf { msg -> msg.isNotBlank() }
                                    ?: "Gagal menyimpan transaksi split. Coba lagi.",
                                formErrorCode = if (e.message.isNullOrBlank()) TxFormError.SAVE_FAILED else null,
                            )
                        }
                    }
                }
                return
            }
        }

        val txId = state.editingTxId ?: idGenerator()
        val effectiveBookId = if (state.type == TxType.TRANSFER && sourceWallet != null) {
            sourceWallet.bookId
        } else {
            state.bookId.ifBlank { sourceWallet?.bookId.orEmpty() }
        }

        val transaction = Transaction(
            id = txId,
            type = state.type,
            status = TxStatus.CONFIRMED,
            source = previous?.source ?: state.scanSource ?: TxSource.MANUAL,
            sourceRef = previous?.sourceRef,
            walletId = state.walletId,
            toWalletId = if (state.type == TxType.TRANSFER) state.toWalletId else null,
            bookId = effectiveBookId,
            amount = parsedAmount,
            occurredAtMillis = state.occurredAtMillis,
            merchant = state.merchant.trim(),
            note = state.note.trim(),
            categoryId = if (state.type == TxType.TRANSFER) null else state.categoryId,
            capitalEffect = derivedEffect,
            fundingPocket = if (state.type == TxType.EXPENSE || derivedEffect == CapitalEffect.CAPITAL_IN) {
                state.fundingPocket
            } else {
                FundingPocket.OPERATING
            },
            partnerId = if (derivedEffect != CapitalEffect.NONE) state.partnerId else null,
            orderId = previous?.orderId,
            isHistorical = previous?.isHistorical ?: false,
            aiConfidence = previous?.aiConfidence ?: state.scanAiConfidence,
            rawText = previous?.rawText ?: state.scanRawText,
            createdAt = previous?.createdAt ?: now,
            updatedAt = now,
        )

        val effectiveTargetKind = state.books.firstOrNull { it.id == effectiveBookId }?.kind ?: capitalCtx.targetBookKind
        val itemsToSave = if (state.showPurchaseItemsSection) {
            state.purchaseItems
                .filter { it.nameRaw.isNotBlank() }
                .map { draft ->
                    PurchaseItem(
                        id = draft.id,
                        transactionId = txId,
                        materialId = if (effectiveTargetKind == BookKind.BUSINESS) draft.materialId else null,
                        nameRaw = draft.nameRaw.trim(),
                        qtyLabel = draft.qtyLabel.trim(),
                        contentQty = draft.contentQtyInput.toDoubleOrNull() ?: 0.0,
                        contentUnit = draft.contentUnit.trim(),
                        price = Rupiah.parse(draft.priceInput) ?: 0L,
                        createdAt = if (draft.createdAt > 0L) draft.createdAt else now,
                        updatedAt = now,
                    )
                }
        } else {
            emptyList()
        }

        _uiState.update { it.copy(isSaving = true, formError = null, formErrorCode = null) }
        viewModelScope.launch {
            try {
                repository.saveTransactionWithItems(transaction, itemsToSave)
                if (itemsToSave.isNotEmpty()) {
                    val targetBook = state.books.firstOrNull { it.id == effectiveBookId }
                    if (targetBook?.kind == BookKind.BUSINESS) {
                        val matsById = state.materials.associateBy { it.id }.toMutableMap()
                        for (pi in itemsToSave) {
                            val matId = pi.materialId ?: continue
                            val mat = matsById[matId] ?: continue
                            val updatedMat = id.kasaku.app.ingest.ai.ReceiptMaterialMatcher.appendAliasIfNew(mat, pi.nameRaw, now)
                            if (updatedMat != null) {
                                matsById[matId] = updatedMat
                                repository.upsertMaterial(updatedMat)
                            }
                        }
                    }
                }
                _uiState.update { it.copy(isSaving = false, isCompleted = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        formError = e.message?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Gagal menyimpan transaksi. Coba lagi.",
                        formErrorCode = if (e.message.isNullOrBlank()) TxFormError.SAVE_FAILED else null,
                    )
                }
            }
        }
    }

    fun delete() {
        val txId = _uiState.value.editingTxId ?: return
        _uiState.update { it.copy(isSaving = true, formError = null, formErrorCode = null) }
        viewModelScope.launch {
            try {
                repository.softDeleteTransaction(txId, clock.millis())
                _uiState.update { it.copy(isSaving = false, isCompleted = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        formError = e.message?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Gagal menghapus transaksi. Coba lagi.",
                        formErrorCode = if (e.message.isNullOrBlank()) TxFormError.DELETE_FAILED else null,
                    )
                }
            }
        }
    }

    private fun buildReferenceBundle(
        books: List<Book>,
        wallets: List<Wallet>,
        categories: List<Category>,
        partners: List<Partner>,
        materials: List<Material>,
    ): ReferenceBundle = ReferenceBundle(
        books = books.filter { it.deletedAt == null },
        wallets = wallets.filter { it.deletedAt == null && !it.isArchived },
        categories = categories.filter { it.deletedAt == null && !it.isArchived },
        partners = partners.filter { it.deletedAt == null },
        materials = materials.filter { it.deletedAt == null },
    )

    private fun deriveCapitalContext(state: TransactionFormUiState): DerivedCapitalContext {
        val booksById = state.books.associateBy { it.id }
        val walletsById = state.wallets.associateBy { it.id }
        val sourceWallet = walletsById[state.walletId]
        val destWallet = state.toWalletId?.let { walletsById[it] }
        val sourceKind = sourceWallet?.let { booksById[it.bookId]?.kind } ?: BookKind.PERSONAL
        val destKind = destWallet?.let { booksById[it.bookId]?.kind }
        val targetBookKind = booksById[state.bookId]?.kind ?: sourceKind

        val requestedEffect = when (state.transferSubtype) {
            TransferSubtype.BAGI_UNTUNG -> CapitalEffect.PROFIT_SHARE
            TransferSubtype.AMBIL_MODAL -> CapitalEffect.CAPITAL_OUT
            TransferSubtype.SETOR_BALIK_MODAL -> CapitalEffect.CAPITAL_IN
            TransferSubtype.PINDAH_TABUNGAN -> CapitalEffect.NONE
        }

        val effect = ledgerCalculator.deriveCapitalEffect(
            type = state.type,
            sourceWalletBookKind = sourceKind,
            targetBookKind = targetBookKind,
            destinationWalletBookKind = destKind,
            requestedTransferEffect = requestedEffect,
        )

        return DerivedCapitalContext(
            sourceWallet = sourceWallet,
            destWallet = destWallet,
            sourceKind = sourceKind,
            targetBookKind = targetBookKind,
            effect = effect,
        )
    }

    private fun recomputeDerivedFields(state: TransactionFormUiState): TransactionFormUiState {
        val capitalCtx = deriveCapitalContext(state)
        val preview = buildCapitalPreview(type = state.type, effect = capitalCtx.effect)
        val showPurchaseItems = state.type == TxType.EXPENSE &&
            (capitalCtx.targetBookKind == BookKind.BUSINESS || state.purchaseItems.isNotEmpty())
        val showPartner = capitalCtx.effect != CapitalEffect.NONE && state.partners.isNotEmpty()
        val canTransferSameBook = state.wallets.groupBy { it.bookId }.any { it.value.size >= 2 }

        val hasBothBooks = state.books.any { it.kind == BookKind.BUSINESS } &&
            state.books.any { it.kind == BookKind.PERSONAL }
        val activeDrafts = if (!state.isEditMode && state.type == TxType.EXPENSE && hasBothBooks) {
            state.purchaseItems.filter { it.nameRaw.isNotBlank() || (Rupiah.parse(it.priceInput) ?: 0L) > 0L }
        } else {
            emptyList()
        }
        val bizDrafts = activeDrafts.filter { (it.assignedBookKind ?: capitalCtx.targetBookKind) == BookKind.BUSINESS }
        val persDrafts = activeDrafts.filter { (it.assignedBookKind ?: capitalCtx.targetBookKind) == BookKind.PERSONAL }
        val isSplitMode = bizDrafts.isNotEmpty() && persDrafts.isNotEmpty()
        val splitBizTotal = bizDrafts.sumOf { Rupiah.parse(it.priceInput) ?: 0L }
        val splitPersTotal = persDrafts.sumOf { Rupiah.parse(it.priceInput) ?: 0L }
        val receiptTotal = Rupiah.parse(state.amountInput) ?: 0L
        val splitDiff = receiptTotal - (splitBizTotal + splitPersTotal)

        return state.copy(
            capitalPreview = preview,
            showPurchaseItemsSection = showPurchaseItems,
            showPartnerPicker = showPartner,
            canTransferSameBook = canTransferSameBook,
            isSplitMode = isSplitMode,
            splitBusinessCount = if (isSplitMode) bizDrafts.size else 0,
            splitPersonalCount = if (isSplitMode) persDrafts.size else 0,
            splitBusinessTotal = if (isSplitMode) splitBizTotal else 0L,
            splitPersonalTotal = if (isSplitMode) splitPersTotal else 0L,
            splitDiffFromReceipt = if (isSplitMode) splitDiff else 0L,
        )
    }

    private fun syncTransferSubtypeFromWallets(state: TransactionFormUiState): TransferSubtype {
        val booksById = state.books.associateBy { it.id }
        val walletsById = state.wallets.associateBy { it.id }
        val sourceWallet = walletsById[state.walletId] ?: return state.transferSubtype
        val destWallet = state.toWalletId?.let { walletsById[it] } ?: return state.transferSubtype
        val sourceKind = booksById[sourceWallet.bookId]?.kind ?: return state.transferSubtype
        val destKind = booksById[destWallet.bookId]?.kind ?: return state.transferSubtype

        return when {
            sourceWallet.bookId == destWallet.bookId -> TransferSubtype.PINDAH_TABUNGAN
            sourceKind == BookKind.PERSONAL && destKind == BookKind.BUSINESS ->
                TransferSubtype.SETOR_BALIK_MODAL
            sourceKind == BookKind.BUSINESS && destKind == BookKind.PERSONAL ->
                if (state.transferSubtype == TransferSubtype.BAGI_UNTUNG) {
                    TransferSubtype.BAGI_UNTUNG
                } else {
                    TransferSubtype.AMBIL_MODAL
                }
            state.transferSubtype == TransferSubtype.PINDAH_TABUNGAN ->
                if (sourceKind == BookKind.BUSINESS) {
                    TransferSubtype.AMBIL_MODAL
                } else {
                    TransferSubtype.SETOR_BALIK_MODAL
                }
            else -> state.transferSubtype
        }
    }

    private fun inferTransferSubtype(
        type: TxType,
        walletId: String,
        toWalletId: String?,
        capitalEffect: CapitalEffect,
        bundle: ReferenceBundle,
    ): TransferSubtype {
        if (type != TxType.TRANSFER) return TransferSubtype.PINDAH_TABUNGAN
        return when (capitalEffect) {
            CapitalEffect.CAPITAL_IN -> TransferSubtype.SETOR_BALIK_MODAL
            CapitalEffect.PROFIT_SHARE -> TransferSubtype.BAGI_UNTUNG
            CapitalEffect.CAPITAL_OUT -> TransferSubtype.AMBIL_MODAL
            CapitalEffect.NONE -> {
                val booksById = bundle.books.associateBy { it.id }
                val walletsById = bundle.wallets.associateBy { it.id }
                val srcWallet = walletsById[walletId]
                val dstWallet = toWalletId?.let { walletsById[it] }
                val src = srcWallet?.let { booksById[it.bookId]?.kind }
                val dst = dstWallet?.let { booksById[it.bookId]?.kind }
                when {
                    srcWallet != null && dstWallet != null && srcWallet.bookId == dstWallet.bookId ->
                        TransferSubtype.PINDAH_TABUNGAN
                    src == BookKind.PERSONAL && dst == BookKind.BUSINESS ->
                        TransferSubtype.SETOR_BALIK_MODAL
                    src == BookKind.BUSINESS && dst == BookKind.PERSONAL ->
                        TransferSubtype.AMBIL_MODAL
                    srcWallet != null && dstWallet != null && srcWallet.bookId != dstWallet.bookId ->
                        if (src == BookKind.BUSINESS) {
                            TransferSubtype.AMBIL_MODAL
                        } else {
                            TransferSubtype.SETOR_BALIK_MODAL
                        }
                    else -> TransferSubtype.PINDAH_TABUNGAN
                }
            }
        }
    }

    private fun buildCapitalPreview(
        type: TxType,
        effect: CapitalEffect,
    ): CapitalEffectPreview = when (effect) {
        CapitalEffect.CAPITAL_IN -> if (type == TxType.EXPENSE) {
            CapitalEffectPreview(
                effect = effect,
                title = "Menambah Hak Modal (+Modal)",
                description = "Biaya usaha dibayar pakai dompet pribadi. Hak modal mitra ikut naik.",
                badgeColorKey = "yellow",
            )
        } else {
            CapitalEffectPreview(
                effect = effect,
                title = "Setor / Balik Modal (+Modal)",
                description = "Kas usaha bertambah dan hak modal mitra naik sesuai nominal transfer.",
                badgeColorKey = "yellow",
            )
        }

        CapitalEffect.CAPITAL_OUT -> if (type == TxType.EXPENSE) {
            CapitalEffectPreview(
                effect = effect,
                title = "Mengurangi Hak Modal (-Modal)",
                description = "Pengeluaran pribadi dibayar dari kas usaha. Hak modal mitra berkurang.",
                badgeColorKey = "periwinkle",
            )
        } else {
            CapitalEffectPreview(
                effect = effect,
                title = "Ambil Modal (-Modal)",
                description = "Kas usaha dan hak modal mitra sama-sama berkurang.",
                badgeColorKey = "periwinkle",
            )
        }

        CapitalEffect.PROFIT_SHARE -> CapitalEffectPreview(
            effect = effect,
            title = "Bagi Untung (Surplus)",
            description = "Mengurangi kas dan surplus untung tanpa mengurangi hak modal mitra.",
            badgeColorKey = "teal",
        )

        CapitalEffect.NONE -> CapitalEffectPreview(
            effect = effect,
            title = "Tidak Mengubah Hak Modal",
            description = when (type) {
                TxType.INCOME -> "Pemasukan masuk langsung ke saldo dompet tujuan."
                TxType.TRANSFER -> "Perpindahan dana internal dalam buku yang sama."
                TxType.EXPENSE -> "Pengeluaran dicatat langsung di buku yang sama."
            },
            badgeColorKey = "neutral",
        )
    }

    fun clearScanNotice() {
        _uiState.update {
            it.copy(
                scanResultProvider = null,
                scanFallbackError = null,
                scanFallbackDetail = null,
                scanItemCount = 0,
                scanRawAiSnippet = null,
                scanError = null,
                scanEmptyError = false,
            )
        }
    }

    fun extractFromImage(
        uri: Uri,
        hint: ImageHint,
        onMultiCandidatesReady: () -> Unit,
    ) {
        extractWithInput(
            input = ExtractionInput.Image(uri = uri, hint = hint),
            hint = hint,
            onMultiCandidatesReady = onMultiCandidatesReady,
        )
    }

    internal fun extractWithInput(
        input: ExtractionInput,
        hint: ImageHint,
        onMultiCandidatesReady: () -> Unit,
    ) {
        val service = extractionService ?: return
        if (_uiState.value.isExtracting) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtracting = true,
                    scanResultProvider = null,
                    scanFallbackError = null,
                    scanFallbackDetail = null,
                    scanItemCount = 0,
                    scanRawAiSnippet = null,
                    scanError = null,
                    scanEmptyError = false,
                )
            }
            try {
                when (val res = service.extract(input)) {
                    is ExtractionResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isExtracting = false,
                                scanError = res.message.takeIf { m -> m.isNotBlank() },
                                scanEmptyError = res.message.isBlank(),
                            )
                        }
                    }

                    is ExtractionResult.Success -> {
                        when {
                            res.candidates.isEmpty() -> {
                                _uiState.update {
                                    it.copy(
                                        isExtracting = false,
                                        scanEmptyError = true,
                                    )
                                }
                            }

                            res.candidates.size == 1 -> {
                                val candidate = res.candidates.first()
                                _uiState.update { current ->
                                    applyCandidateToForm(
                                        current = current,
                                        candidate = candidate,
                                        provider = res.provider,
                                        hint = hint,
                                        fallbackError = res.fallbackError,
                                        fallbackDetail = res.fallbackDetail,
                                        rawAiSnippet = res.rawAiSnippet,
                                    )
                                }
                            }

                            else -> {
                                pendingImportHolder?.set(
                                    PendingImportPayload(
                                        candidates = res.candidates,
                                        provider = res.provider,
                                        fallbackError = res.fallbackError,
                                        fallbackDetail = res.fallbackDetail,
                                        rejectedCount = res.rejectedCount,
                                        defaultHint = hint,
                                    ),
                                )
                                _uiState.update { it.copy(isExtracting = false) }
                                onMultiCandidatesReady()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        scanError = e.message?.takeIf { m -> m.isNotBlank() },
                        scanEmptyError = e.message.isNullOrBlank(),
                    )
                }
            }
        }
    }

    private fun applyCandidateToForm(
        current: TransactionFormUiState,
        candidate: CandidateTx,
        provider: ExtractionProvider,
        hint: ImageHint,
        fallbackError: ExtractionError? = null,
        fallbackDetail: String? = null,
        rawAiSnippet: String? = null,
    ): TransactionFormUiState {
        val walletHint = candidate.walletHint?.trim().orEmpty()
        val matchedWallet = if (walletHint.isNotEmpty()) {
            current.wallets.firstOrNull { w ->
                w.name.equals(walletHint, ignoreCase = true) ||
                    (w.accountMask.isNotBlank() && w.accountMask.equals(walletHint, ignoreCase = true))
            } ?: current.wallets
                .sortedBy { it.name.length }
                .firstOrNull { w ->
                    w.name.contains(walletHint, ignoreCase = true) ||
                        w.bankLabel.contains(walletHint, ignoreCase = true)
                }
        } else {
            null
        }
        val resolvedWalletId = matchedWallet?.id ?: current.walletId
        val resolvedBookId = matchedWallet?.bookId ?: current.bookId
        val resolvedBookKind = current.books.firstOrNull { it.id == resolvedBookId }?.kind ?: BookKind.PERSONAL
        val resolvedType = candidate.type

        val matchedCategoryId = if (resolvedType == TxType.TRANSFER) {
            null
        } else {
            val catHint = candidate.suggestedCategory?.trim().orEmpty()
            val byName = if (catHint.isNotEmpty()) {
                current.categories.firstOrNull {
                    it.bookKind == resolvedBookKind && it.name.contains(catHint, ignoreCase = true)
                }
            } else {
                null
            }
            byName?.id ?: current.categoryId?.takeIf { id ->
                current.categories.any { it.id == id && it.bookKind == resolvedBookKind }
            } ?: current.categories.firstOrNull { it.bookKind == resolvedBookKind }?.id
        }

        val enrichedCandidate = id.kasaku.app.ingest.ai.ReceiptMaterialMatcher.enrichCandidate(
            candidate = candidate,
            businessMaterials = current.materials,
        )
        val matchedMatNames = enrichedCandidate.items.mapNotNull { it.matchedMaterialName }.distinct()
        val unmatchedNames = enrichedCandidate.items
            .filter { it.matchedMaterialId == null }
            .map { it.nameRaw.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val hasAnyMatched = enrichedCandidate.items.any { it.matchedMaterialId != null }
        val draftItems = if (
            resolvedType == TxType.EXPENSE &&
            enrichedCandidate.items.isNotEmpty()
        ) {
            enrichedCandidate.items.map { item ->
                val defaultItemBook = when {
                    item.matchedMaterialId != null -> BookKind.BUSINESS
                    hasAnyMatched -> BookKind.PERSONAL
                    else -> null
                }
                PurchaseItemDraft(
                    id = idGenerator(),
                    materialId = item.matchedMaterialId,
                    nameRaw = item.nameRaw,
                    qtyLabel = item.matchedNote ?: item.qtyLabel,
                    contentQtyInput = if (item.contentQty > 0.0) {
                        item.contentQty.toString().removeSuffix(".0")
                    } else {
                        ""
                    },
                    contentUnit = item.contentUnit,
                    priceInput = if (item.price > 0L) item.price.toString() else "",
                    assignedBookKind = defaultItemBook,
                    createdAt = clock.millis(),
                )
            }
        } else {
            current.purchaseItems
        }

        val detectedSource = when (hint) {
            ImageHint.BANK_MUTATION, ImageHint.EWALLET_HISTORY -> TxSource.BANK_SCREENSHOT
            else -> TxSource.RECEIPT_PHOTO
        }

        return recomputeDerivedFields(
            current.copy(
                type = resolvedType,
                amountInput = if (enrichedCandidate.amount > 0L) enrichedCandidate.amount.toString() else current.amountInput,
                amountError = null,
                amountErrorCode = null,
                walletId = resolvedWalletId,
                bookId = resolvedBookId,
                categoryId = matchedCategoryId,
                occurredAtMillis = enrichedCandidate.occurredAt?.toEpochMilli() ?: current.occurredAtMillis,
                merchant = enrichedCandidate.merchant?.takeIf { it.isNotBlank() } ?: current.merchant,
                purchaseItems = draftItems,
                isExtracting = false,
                scanResultProvider = provider,
                scanFallbackError = fallbackError,
                scanFallbackDetail = fallbackDetail,
                scanItemCount = draftItems.size,
                scanRawAiSnippet = rawAiSnippet,
                scanError = null,
                scanEmptyError = false,
                scanSource = detectedSource,
                scanRawText = enrichedCandidate.rawText,
                scanAiConfidence = enrichedCandidate.confidence,
                scanMatchedMaterials = matchedMatNames,
                scanUnmatchedItems = unmatchedNames,
            ),
        )
    }

    private fun defaultPartnerId(partners: List<Partner>): String? =
        partners.firstOrNull { it.isSelf }?.id ?: partners.firstOrNull()?.id
}
