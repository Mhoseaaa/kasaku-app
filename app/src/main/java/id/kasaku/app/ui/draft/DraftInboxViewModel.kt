package id.kasaku.app.ui.draft

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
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
import id.kasaku.app.ui.components.IndonesianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

enum class DraftErrorCode {
    PERSONAL_BOOK_UNAVAILABLE,
    BUSINESS_BOOK_UNAVAILABLE,
    CONFIRM_FAILED,
    DISCARD_FAILED,
    SCAN_FAILED,
}

data class DraftItem(
    val id: String,
    val sourceLabel: String,
    val source: TxSource,
    val title: String,
    val note: String,
    val amount: Long,
    val type: TxType,
    val dateLabel: String,
    val suggestedCategoryName: String,
    val categoryIconKey: String,
    val categoryColorKey: String,
    val occurredAtMillis: Long = 0L,
    val hasCategory: Boolean = true,
    val hasTitleFallback: Boolean = false,
)

data class DraftInboxUiState(
    val drafts: List<DraftItem> = emptyList(),
    val canConfirmPersonal: Boolean = false,
    val canConfirmBusiness: Boolean = false,
    val isExtracting: Boolean = false,
    val errorMessage: String? = null,
    val errorCode: DraftErrorCode? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
class DraftInboxViewModel(
    private val repository: KasakuRepository,
    private val ledgerCalculator: LedgerCalculator,
    private val extractionService: ExtractionService?,
    private val pendingImportHolder: PendingImportHolder?,
    private val clock: Clock,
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
        extractionService = extractionService,
        pendingImportHolder = pendingImportHolder,
        clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE),
    )

    private val errorState = MutableStateFlow<Pair<DraftErrorCode?, String?>?>(null)
    private val isExtractingState = MutableStateFlow(false)

    private data class DraftBundle(
        val books: List<Book>,
        val wallets: List<Wallet>,
        val categories: List<Category>,
        val transactions: List<Transaction>,
    )

    private val bundleFlow = combine(
        repository.observeBooks(),
        repository.observeWallets(),
        repository.observeCategories(),
        repository.observeTransactions(),
    ) { books, wallets, categories, txs ->
        DraftBundle(books, wallets, categories, txs)
    }

    val uiState: StateFlow<DraftInboxUiState> = combine(
        bundleFlow,
        errorState,
        isExtractingState,
    ) { bundle, err, extracting ->
        val activeBooks = bundle.books.filter { it.deletedAt == null }
        val activeWallets = bundle.wallets.filter { it.deletedAt == null && !it.isArchived }
        val personalBook = activeBooks.firstOrNull { it.kind == BookKind.PERSONAL }
        val businessBook = activeBooks.firstOrNull { it.kind == BookKind.BUSINESS }
        val hasPersonalWallet = personalBook != null && activeWallets.any { it.bookId == personalBook.id }
        val hasBusinessWallet = businessBook != null && activeWallets.any { it.bookId == businessBook.id }

        val categoriesById = bundle.categories.filter { it.deletedAt == null }.associateBy { it.id }

        val draftItems = bundle.transactions
            .filter { it.deletedAt == null && it.status == TxStatus.DRAFT }
            .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })
            .map { tx ->
                val cat = tx.categoryId?.let { categoriesById[it] }
                val hasFallbackTitle = tx.merchant.isBlank() && tx.note.isBlank() && cat == null
                val title = tx.merchant.ifBlank {
                    tx.note.ifBlank {
                        cat?.name ?: "Draft Transaksi"
                    }
                }
                DraftItem(
                    id = tx.id,
                    sourceLabel = sourceLabel(tx.source),
                    source = tx.source,
                    title = title,
                    note = tx.note,
                    amount = tx.amount,
                    type = tx.type,
                    dateLabel = IndonesianFormatters.formatShortDateTime(tx.occurredAtMillis),
                    suggestedCategoryName = cat?.name ?: "Belum berkategori",
                    categoryIconKey = cat?.iconKey ?: "spark",
                    categoryColorKey = cat?.colorKey ?: "periwinkle",
                    occurredAtMillis = tx.occurredAtMillis,
                    hasCategory = cat != null,
                    hasTitleFallback = hasFallbackTitle,
                )
            }

        DraftInboxUiState(
            drafts = draftItems,
            canConfirmPersonal = hasPersonalWallet,
            canConfirmBusiness = hasBusinessWallet,
            isExtracting = extracting,
            errorMessage = err?.second,
            errorCode = err?.first,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = DraftInboxUiState(),
    )

    fun extractImages(
        uris: List<Uri>,
        hint: ImageHint,
        onReadyForReview: () -> Unit,
    ) {
        val service = extractionService ?: return
        val holder = pendingImportHolder ?: return
        if (uris.isEmpty() || isExtractingState.value) return

        viewModelScope.launch {
            isExtractingState.value = true
            errorState.value = null
            try {
                val collected = mutableListOf<CandidateTx>()
                var provider = ExtractionProvider.ON_DEVICE_OCR
                var fallbackErr: ExtractionError? = null
                var fallbackDetail: String? = null
                var rejected = 0
                var lastFailureMessage: String? = null

                for (uri in uris) {
                    when (val res = service.extract(ExtractionInput.Image(uri = uri, hint = hint))) {
                        is ExtractionResult.Success -> {
                            collected += res.candidates
                            if (res.provider == ExtractionProvider.GEMINI_AI) {
                                provider = ExtractionProvider.GEMINI_AI
                            }
                            if (res.fallbackError != null && fallbackErr == null) {
                                fallbackErr = res.fallbackError
                                fallbackDetail = res.fallbackDetail
                            }
                            rejected += res.rejectedCount
                        }
                        is ExtractionResult.Failure -> {
                            lastFailureMessage = res.message
                            if (fallbackErr == null) fallbackErr = res.code
                        }
                    }
                }

                if (collected.isEmpty()) {
                    errorState.value = DraftErrorCode.SCAN_FAILED to lastFailureMessage
                } else {
                    holder.set(
                        PendingImportPayload(
                            candidates = collected,
                            provider = provider,
                            fallbackError = fallbackErr,
                            fallbackDetail = fallbackDetail,
                            rejectedCount = rejected,
                            defaultHint = hint,
                        ),
                    )
                    onReadyForReview()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = DraftErrorCode.SCAN_FAILED to e.message
            } finally {
                isExtractingState.value = false
            }
        }
    }

    fun confirmDraft(txId: String, targetBookKind: BookKind) {
        viewModelScope.launch {
            try {
                errorState.value = null
                val tx = repository.getTransactionById(txId) ?: return@launch
                val books = repository.observeBooks().first()
                val wallets = repository.observeWallets().first()
                val resolvedBook = books.firstOrNull { it.deletedAt == null && it.kind == targetBookKind }
                val resolvedWallet = resolvedBook?.let { book ->
                    wallets.firstOrNull {
                        it.deletedAt == null && !it.isArchived && it.bookId == book.id
                    }
                } ?: wallets.firstOrNull { it.deletedAt == null && !it.isArchived }

                if (resolvedBook == null || resolvedWallet == null) {
                    val code = if (targetBookKind == BookKind.BUSINESS) {
                        DraftErrorCode.BUSINESS_BOOK_UNAVAILABLE
                    } else {
                        DraftErrorCode.PERSONAL_BOOK_UNAVAILABLE
                    }
                    errorState.value = code to "Buku atau dompet ${
                        if (targetBookKind == BookKind.BUSINESS) "Usaha" else "Pribadi"
                    } belum tersedia."
                    return@launch
                }

                val effect = ledgerCalculator.deriveCapitalEffect(
                    type = tx.type,
                    sourceWalletBookKind = resolvedBook.kind,
                    targetBookKind = resolvedBook.kind,
                )

                repository.upsertTransaction(
                    tx.copy(
                        status = TxStatus.CONFIRMED,
                        bookId = resolvedBook.id,
                        walletId = resolvedWallet.id,
                        capitalEffect = effect,
                        updatedAt = clock.millis(),
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = DraftErrorCode.CONFIRM_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal mengonfirmasi draft.")
            }
        }
    }

    fun discardDraft(txId: String) {
        viewModelScope.launch {
            try {
                errorState.value = null
                repository.softDeleteTransaction(txId, clock.millis())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = DraftErrorCode.DISCARD_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal membuang draft.")
            }
        }
    }

    fun clearError() {
        errorState.value = null
    }

    private fun sourceLabel(source: TxSource): String = when (source) {
        TxSource.MANUAL -> "Manual"
        TxSource.RECEIPT_PHOTO -> "Foto Struk"
        TxSource.BANK_SCREENSHOT -> "Screenshot Bank"
        TxSource.NOTIFICATION -> "Notifikasi"
        TxSource.IMPORT -> "Import"
    }
}
