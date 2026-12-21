package id.kasaku.app.ui.ingest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.ingest.ai.CandidateItem
import id.kasaku.app.ingest.ai.ExtractionError
import id.kasaku.app.ingest.ai.ExtractionProvider
import id.kasaku.app.ingest.ai.ImageHint
import id.kasaku.app.ingest.ai.PendingImportHolder
import id.kasaku.app.ingest.ai.ReceiptMaterialMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.util.UUID
import javax.inject.Inject

data class ReviewCandidateRow(
    val localId: String,
    val isSelected: Boolean,
    val type: TxType,
    val amountInput: String,
    val occurredAtMillis: Long,
    val merchant: String,
    val categoryId: String?,
    val walletId: String,
    val bookId: String,
    val isPossibleDuplicate: Boolean,
    val confidence: Float,
    val items: List<CandidateItem>,
    val rawText: String?,
)

data class ReviewImportUiState(
    val rows: List<ReviewCandidateRow> = emptyList(),
    val provider: ExtractionProvider = ExtractionProvider.ON_DEVICE_OCR,
    val fallbackError: ExtractionError? = null,
    val fallbackDetail: String? = null,
    val rejectedCount: Int = 0,
    val defaultHint: ImageHint = ImageHint.UNKNOWN,
    val books: List<Book> = emptyList(),
    val wallets: List<Wallet> = emptyList(),
    val categories: List<Category> = emptyList(),
    val isSaving: Boolean = false,
    val errorOccurred: Boolean = false,
)

@HiltViewModel
class ReviewImportViewModel(
    private val repository: KasakuRepository,
    private val ledgerCalculator: LedgerCalculator,
    private val pendingImportHolder: PendingImportHolder,
    private val clock: Clock,
    private val idGenerator: () -> String,
) : ViewModel() {

    @Inject
    constructor(
        repository: KasakuRepository,
        ledgerCalculator: LedgerCalculator,
        pendingImportHolder: PendingImportHolder,
    ) : this(
        repository = repository,
        ledgerCalculator = ledgerCalculator,
        pendingImportHolder = pendingImportHolder,
        clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE),
        idGenerator = { UUID.randomUUID().toString() },
    )

    private val _uiState = MutableStateFlow(ReviewImportUiState())
    val uiState: StateFlow<ReviewImportUiState> = _uiState.asStateFlow()

    private var partnersCache: List<Partner> = emptyList()
    private var materialsCache: List<Material> = emptyList()
    private var initializedFromPayload = false

    init {
        viewModelScope.launch {
            repository.observeMaterials().collect { mats ->
                materialsCache = mats.filter { it.deletedAt == null }
            }
        }
        viewModelScope.launch {
            combine(
                repository.observeBooks(),
                repository.observeWallets(),
                repository.observePartners(),
                repository.observeCategories(),
                pendingImportHolder.payload,
            ) { books, wallets, partners, categories, payload ->
                val activeBooks = books.filter { it.deletedAt == null }
                val activeWallets = wallets.filter { it.deletedAt == null && !it.isArchived }
                val activePartners = partners.filter { it.deletedAt == null }
                val activeCategories = categories.filter { it.deletedAt == null && !it.isArchived }
                Tuple5(activeBooks, activeWallets, activePartners, activeCategories, payload)
            }.collect { (books, wallets, partners, categories, payload) ->
                partnersCache = partners
                if (!initializedFromPayload && payload != null) {
                    initializedFromPayload = true
                    val rows = payload.candidates.mapIndexed { idx, candidate ->
                        val matchedWallet = matchWallet(candidate.walletHint, wallets)
                            ?: wallets.firstOrNull()
                        val matchedCategory = categories.firstOrNull {
                            candidate.suggestedCategory != null &&
                                it.name.equals(candidate.suggestedCategory, ignoreCase = true)
                        }
                        val defaultBook = matchedCategory?.let { cat ->
                            books.firstOrNull { it.kind == cat.bookKind }
                        } ?: matchedWallet?.let { w -> books.firstOrNull { it.id == w.bookId } }
                            ?: books.firstOrNull()

                        val enrichedCandidate = ReceiptMaterialMatcher.enrichCandidate(candidate, materialsCache)
                        ReviewCandidateRow(
                            localId = "row-$idx-${idGenerator()}",
                            isSelected = !enrichedCandidate.isPossibleDuplicate,
                            type = enrichedCandidate.type,
                            amountInput = enrichedCandidate.amount.toString(),
                            occurredAtMillis = enrichedCandidate.occurredAt?.toEpochMilli() ?: clock.millis(),
                            merchant = enrichedCandidate.merchant.orEmpty(),
                            categoryId = matchedCategory?.id,
                            walletId = matchedWallet?.id.orEmpty(),
                            bookId = defaultBook?.id.orEmpty(),
                            isPossibleDuplicate = enrichedCandidate.isPossibleDuplicate,
                            confidence = enrichedCandidate.confidence,
                            items = enrichedCandidate.items,
                            rawText = enrichedCandidate.rawText,
                        )
                    }
                    _uiState.value = ReviewImportUiState(
                        rows = rows,
                        provider = payload.provider,
                        fallbackError = payload.fallbackError,
                        fallbackDetail = payload.fallbackDetail,
                        rejectedCount = payload.rejectedCount,
                        defaultHint = payload.defaultHint,
                        books = books,
                        wallets = wallets,
                        categories = categories,
                    )
                } else {
                    _uiState.update {
                        it.copy(books = books, wallets = wallets, categories = categories)
                    }
                }
            }
        }
    }

    private fun matchWallet(hint: String?, wallets: List<Wallet>): Wallet? {
        val clean = hint?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return wallets.firstOrNull { it.accountMask?.equals(clean, ignoreCase = true) == true }
            ?: wallets.firstOrNull { it.name.contains(clean, ignoreCase = true) }
            ?: wallets.firstOrNull { it.bankLabel?.contains(clean, ignoreCase = true) == true }
    }

    fun toggleSelected(localId: String) {
        updateRow(localId) { it.copy(isSelected = !it.isSelected) }
    }

    fun updateRowAmount(localId: String, amountInput: String) {
        updateRow(localId) { it.copy(amountInput = amountInput.filter(Char::isDigit).take(10)) }
    }

    fun updateRowMerchant(localId: String, merchant: String) {
        updateRow(localId) { it.copy(merchant = merchant) }
    }

    fun updateRowWallet(localId: String, walletId: String) {
        updateRow(localId) { it.copy(walletId = walletId) }
    }

    fun updateRowBook(localId: String, bookId: String) {
        val targetBook = _uiState.value.books.firstOrNull { it.id == bookId }
        updateRow(localId) { row ->
            val currentCat = _uiState.value.categories.firstOrNull { it.id == row.categoryId }
            val nextCatId = if (targetBook != null && currentCat?.bookKind == targetBook.kind) {
                row.categoryId
            } else {
                null
            }
            row.copy(bookId = bookId, categoryId = nextCatId)
        }
    }

    fun updateRowCategory(localId: String, categoryId: String?) {
        updateRow(localId) { it.copy(categoryId = categoryId) }
    }

    fun updateRowType(localId: String, type: TxType) {
        updateRow(localId) { it.copy(type = type) }
    }

    fun splitRowIntoBusinessAndPersonal(localId: String) {
        _uiState.update { state ->
            val idx = state.rows.indexOfFirst { it.localId == localId }
            if (idx < 0) return@update state
            val row = state.rows[idx]
            val bizBook = state.books.firstOrNull { it.kind == BookKind.BUSINESS } ?: return@update state
            val persBook = state.books.firstOrNull { it.kind == BookKind.PERSONAL } ?: return@update state

            val bizItems = row.items.filter { it.matchedMaterialId != null }
            val persItems = row.items.filter { it.matchedMaterialId == null }
            if (bizItems.isEmpty() || persItems.isEmpty()) return@update state

            val bizTotal = bizItems.sumOf { it.price }
            val persItemSum = persItems.sumOf { it.price }
            val rowTotal = Rupiah.parse(row.amountInput) ?: row.amountInput.toLongOrNull() ?: (bizTotal + persItemSum)
            val diff = rowTotal - (bizTotal + persItemSum)
            val persTotal = if (diff > 0L) persItemSum + diff else persItemSum

            val bizCatId = state.categories.firstOrNull {
                it.bookKind == BookKind.BUSINESS && it.name.contains("Bahan", ignoreCase = true)
            }?.id ?: state.categories.firstOrNull { it.bookKind == BookKind.BUSINESS }?.id
            val persCatId = state.categories.firstOrNull {
                it.bookKind == BookKind.PERSONAL && it.name.contains("Belanja", ignoreCase = true)
            }?.id ?: state.categories.firstOrNull { it.bookKind == BookKind.PERSONAL }?.id

            val bizRow = row.copy(
                localId = "row-biz-${idGenerator()}",
                isSelected = true,
                amountInput = bizTotal.toString(),
                bookId = bizBook.id,
                categoryId = bizCatId,
                items = bizItems,
            )
            val persRow = row.copy(
                localId = "row-pers-${idGenerator()}",
                isSelected = true,
                amountInput = persTotal.toString(),
                bookId = persBook.id,
                categoryId = persCatId,
                items = persItems,
            )
            val nextRows = state.rows.toMutableList().apply {
                removeAt(idx)
                add(idx, bizRow)
                add(idx + 1, persRow)
            }
            state.copy(rows = nextRows)
        }
    }

    fun saveSelected(asDraft: Boolean, onSaved: () -> Unit) {
        val state = _uiState.value
        val selectedRows = state.rows.filter { it.isSelected }
        if (selectedRows.isEmpty() || state.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorOccurred = false) }
            try {
                val now = clock.millis()
                val source = when (state.defaultHint) {
                    ImageHint.RECEIPT -> TxSource.RECEIPT_PHOTO
                    ImageHint.BANK_MUTATION, ImageHint.EWALLET_HISTORY -> TxSource.BANK_SCREENSHOT
                    ImageHint.UNKNOWN -> TxSource.IMPORT
                }
                val booksById = state.books.associateBy { it.id }
                val walletsById = state.wallets.associateBy { it.id }
                val matsById = materialsCache.associateBy { it.id }.toMutableMap()

                for (row in selectedRows) {
                    val amount = Rupiah.parse(row.amountInput) ?: row.amountInput.toLongOrNull() ?: continue
                    if (amount <= 0L) continue
                    val wallet = walletsById[row.walletId] ?: state.wallets.firstOrNull() ?: continue
                    val walletBook = booksById[wallet.bookId] ?: continue
                    val targetBook = booksById[row.bookId] ?: walletBook

                    val capitalEffect = ledgerCalculator.deriveCapitalEffect(
                        type = row.type,
                        sourceWalletBookKind = walletBook.kind,
                        targetBookKind = targetBook.kind,
                    )
                    val bizBookId = if (targetBook.kind == BookKind.BUSINESS) targetBook.id else walletBook.id
                    val partnerId = if (capitalEffect != CapitalEffect.NONE) {
                        val bookPartners = partnersCache.filter { it.bookId == bizBookId && it.deletedAt == null }
                        (bookPartners.firstOrNull { it.isSelf } ?: bookPartners.firstOrNull())?.id
                    } else {
                        null
                    }

                    val txId = idGenerator()
                    val tx = Transaction(
                        id = txId,
                        type = row.type,
                        status = if (asDraft) TxStatus.DRAFT else TxStatus.CONFIRMED,
                        source = source,
                        walletId = wallet.id,
                        bookId = targetBook.id,
                        amount = amount,
                        occurredAtMillis = row.occurredAtMillis,
                        merchant = row.merchant.trim(),
                        categoryId = row.categoryId,
                        capitalEffect = capitalEffect,
                        partnerId = partnerId,
                        aiConfidence = row.confidence,
                        rawText = row.rawText,
                        createdAt = now,
                        updatedAt = now,
                    )
                    val items = row.items.map { item ->
                        PurchaseItem(
                            id = idGenerator(),
                            transactionId = txId,
                            materialId = if (targetBook.kind == BookKind.BUSINESS) item.matchedMaterialId else null,
                            nameRaw = item.nameRaw,
                            qtyLabel = item.qtyLabel,
                            contentQty = item.contentQty,
                            contentUnit = item.contentUnit,
                            price = item.price,
                            createdAt = now,
                            updatedAt = now,
                        )
                    }
                    repository.saveTransactionWithItems(tx, items)
                    if (targetBook.kind == BookKind.BUSINESS) {
                        for (item in row.items) {
                            val matId = item.matchedMaterialId ?: continue
                            val mat = matsById[matId] ?: continue
                            val updatedMat = ReceiptMaterialMatcher.appendAliasIfNew(mat, item.nameRaw, now)
                            if (updatedMat != null) {
                                matsById[matId] = updatedMat
                                repository.upsertMaterial(updatedMat)
                            }
                        }
                    }
                }

                pendingImportHolder.clear()
                _uiState.update { it.copy(isSaving = false) }
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isSaving = false, errorOccurred = true) }
            }
        }
    }

    private inline fun updateRow(localId: String, transform: (ReviewCandidateRow) -> ReviewCandidateRow) {
        _uiState.update { state ->
            state.copy(rows = state.rows.map { if (it.localId == localId) transform(it) else it })
        }
    }
}

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
)
