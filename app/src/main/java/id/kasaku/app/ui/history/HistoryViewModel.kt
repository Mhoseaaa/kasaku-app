package id.kasaku.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.MonthlySummary
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.ui.components.IndonesianFormatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.YearMonth
import javax.inject.Inject

data class HistoryMonthItem(
    val bookId: String,
    val yearMonth: YearMonth,
    val monthLabel: String,
    val summary: MonthlySummary,
    val weeklyExpenseBuckets: List<Long>,
)

data class HistoryUiState(
    val selectedBookKind: BookKind = BookKind.PERSONAL,
    val activeBookId: String? = null,
    val activeBookName: String = "",
    val hasActiveBook: Boolean = false,
    val months: List<HistoryMonthItem> = emptyList(),
    val sortNewestFirst: Boolean = true,
    val isLoading: Boolean = true,
)

data class MonthDetailTransactionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val dateLabel: String,
    val amount: Long,
    val type: TxType,
    val capitalEffect: CapitalEffect,
    val categoryIconKey: String,
    val categoryColorKey: String,
    val occurredAtMillis: Long = 0L,
    val merchant: String = "",
    val sourceWalletName: String = "",
    val destWalletName: String? = null,
    val categoryName: String = "",
    val hasCategory: Boolean = true,
    val note: String = "",
)

data class MonthDetailUiState(
    val bookId: String = "",
    val bookName: String = "",
    val bookKind: BookKind = BookKind.PERSONAL,
    val yearMonth: YearMonth = YearMonth.now(DefaultLedgerCalculator.JAKARTA_ZONE),
    val monthLabel: String = "",
    val summary: MonthlySummary? = null,
    val weeklyExpenseBuckets: List<Long> = listOf(0L, 0L, 0L, 0L),
    val transactions: List<MonthDetailTransactionItem> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: KasakuRepository,
    private val ledgerCalculator: LedgerCalculator,
) : ViewModel() {

    private val selectedBookKind = MutableStateFlow(BookKind.PERSONAL)
    private val sortNewestFirst = MutableStateFlow(true)

    private data class HistoryDataBundle(
        val books: List<Book>,
        val wallets: List<Wallet>,
        val categories: List<Category>,
        val allTransactions: List<Transaction>,
    )

    private val dataFlow = combine(
        repository.observeBooks(),
        repository.observeWallets(),
        repository.observeCategories(),
        repository.observeAllTransactionsIncludingDeleted(),
    ) { books, wallets, categories, transactions ->
        HistoryDataBundle(books, wallets, categories, transactions)
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        selectedBookKind,
        sortNewestFirst,
        dataFlow,
    ) { kind, newestFirst, bundle ->
        buildHistoryUiState(kind, newestFirst, bundle)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = HistoryUiState(),
    )

    fun selectBookKind(kind: BookKind) {
        selectedBookKind.value = kind
    }

    fun toggleSortOrder() {
        sortNewestFirst.value = !sortNewestFirst.value
    }

    fun monthDetailFlow(bookId: String, yearMonth: YearMonth): Flow<MonthDetailUiState> =
        combine(
            repository.observeBooks(),
            repository.observeWallets(),
            repository.observeCategories(),
            repository.observeAllTransactionsIncludingDeleted(),
        ) { books, wallets, categories, allTransactions ->
            buildMonthDetailUiState(
                bookId = bookId,
                yearMonth = yearMonth,
                bundle = HistoryDataBundle(books, wallets, categories, allTransactions),
            )
        }

    private fun buildHistoryUiState(
        kind: BookKind,
        newestFirst: Boolean,
        bundle: HistoryDataBundle,
    ): HistoryUiState {
        val activeBooks = bundle.books.filter { it.deletedAt == null }
        val activeBook = activeBooks.firstOrNull { it.kind == kind }
            ?: return HistoryUiState(
                selectedBookKind = kind,
                hasActiveBook = false,
                sortNewestFirst = newestFirst,
                isLoading = false,
            )

        val activeCategories = bundle.categories.filter { it.deletedAt == null }
        val bookConfirmedTxs = bundle.allTransactions.filter { tx ->
            tx.status == TxStatus.CONFIRMED && tx.bookId == activeBook.id
        }

        val monthsWithActiveTxs = bookConfirmedTxs
            .filter { it.deletedAt == null }
            .mapTo(HashSet()) { toJakartaYearMonth(it.occurredAtMillis) }
            .let { if (newestFirst) it.sortedDescending() else it.sorted() }

        val monthItems = monthsWithActiveTxs.map { ym ->
            val summary = ledgerCalculator.monthlySummary(
                bookId = activeBook.id,
                month = ym,
                transactions = bookConfirmedTxs,
                categories = activeCategories,
            )
            val weeklyBuckets = computeWeeklyExpenseBuckets(
                bookId = activeBook.id,
                month = ym,
                transactions = bookConfirmedTxs,
            )
            HistoryMonthItem(
                bookId = activeBook.id,
                yearMonth = ym,
                monthLabel = IndonesianFormatters.formatMonthYear(ym),
                summary = summary,
                weeklyExpenseBuckets = weeklyBuckets,
            )
        }

        return HistoryUiState(
            selectedBookKind = kind,
            activeBookId = activeBook.id,
            activeBookName = activeBook.name,
            hasActiveBook = true,
            months = monthItems,
            sortNewestFirst = newestFirst,
            isLoading = false,
        )
    }

    private fun buildMonthDetailUiState(
        bookId: String,
        yearMonth: YearMonth,
        bundle: HistoryDataBundle,
    ): MonthDetailUiState {
        val book = bundle.books.firstOrNull { it.id == bookId && it.deletedAt == null }
        val activeCategories = bundle.categories.filter { it.deletedAt == null }
        val categoriesById = activeCategories.associateBy { it.id }
        val walletsById = bundle.wallets.filter { it.deletedAt == null }.associateBy { it.id }

        val summary = ledgerCalculator.monthlySummary(
            bookId = bookId,
            month = yearMonth,
            transactions = bundle.allTransactions,
            categories = activeCategories,
        )

        val activeMonthTxs = bundle.allTransactions
            .filter { tx ->
                tx.deletedAt == null &&
                    tx.status == TxStatus.CONFIRMED &&
                    tx.bookId == bookId &&
                    toJakartaYearMonth(tx.occurredAtMillis) == yearMonth
            }
            .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })

        val detailItems = activeMonthTxs.map { tx ->
            val cat = tx.categoryId?.let { categoriesById[it] }
            val walletName = walletsById[tx.walletId]?.name ?: "Dompet"
            val destWalletName = tx.toWalletId?.let { walletsById[it]?.name }
            val title = when {
                tx.merchant.isNotBlank() -> tx.merchant
                tx.type == TxType.TRANSFER && destWalletName != null -> "$walletName -> $destWalletName"
                cat != null -> cat.name
                tx.note.isNotBlank() -> tx.note
                else -> when (tx.type) {
                    TxType.EXPENSE -> "Pengeluaran"
                    TxType.INCOME -> "Pemasukan"
                    TxType.TRANSFER -> "Transfer"
                }
            }
            val categoryLabel = when {
                tx.type == TxType.TRANSFER -> "Transfer"
                cat != null -> cat.name
                else -> "Tanpa Kategori"
            }
            val subtitle = buildList {
                add(walletName)
                add(categoryLabel)
                if (tx.note.isNotBlank() && tx.note != title) add(tx.note)
            }.joinToString(" · ")

            MonthDetailTransactionItem(
                id = tx.id,
                title = title,
                subtitle = subtitle,
                dateLabel = IndonesianFormatters.formatShortDateTime(tx.occurredAtMillis),
                amount = tx.amount,
                type = tx.type,
                capitalEffect = tx.capitalEffect,
                categoryIconKey = if (tx.type == TxType.TRANSFER) "wallet" else cat?.iconKey ?: "tag",
                categoryColorKey = if (tx.type == TxType.TRANSFER) "periwinkle" else cat?.colorKey ?: "yellow",
                occurredAtMillis = tx.occurredAtMillis,
                merchant = tx.merchant,
                sourceWalletName = walletsById[tx.walletId]?.name.orEmpty(),
                destWalletName = destWalletName,
                categoryName = cat?.name.orEmpty(),
                hasCategory = cat != null,
                note = tx.note,
            )
        }

        return MonthDetailUiState(
            bookId = bookId,
            bookName = book?.name ?: "Buku",
            bookKind = book?.kind ?: BookKind.PERSONAL,
            yearMonth = yearMonth,
            monthLabel = IndonesianFormatters.formatMonthYear(yearMonth),
            summary = summary,
            weeklyExpenseBuckets = computeWeeklyExpenseBuckets(bookId, yearMonth, bundle.allTransactions),
            transactions = detailItems,
            isLoading = false,
        )
    }

    private fun computeWeeklyExpenseBuckets(
        bookId: String,
        month: YearMonth,
        transactions: List<Transaction>,
    ): List<Long> {
        val buckets = LongArray(4)
        for (tx in transactions) {
            if (tx.deletedAt != null || tx.status != TxStatus.CONFIRMED) continue
            if (tx.bookId != bookId || tx.type != TxType.EXPENSE) continue
            val dt = Instant.ofEpochMilli(tx.occurredAtMillis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
            if (YearMonth.from(dt) != month) continue
            val weekIdx = ((dt.dayOfMonth - 1) / 7).coerceIn(0, 3)
            buckets[weekIdx] += tx.amount
        }
        return buckets.toList()
    }

    private fun toJakartaYearMonth(millis: Long): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(millis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE))
}
