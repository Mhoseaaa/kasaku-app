package id.kasaku.app.ui.sales

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.domain.production.CustomerSummary
import id.kasaku.app.domain.production.OrderPlanningHelper
import id.kasaku.app.ui.components.IndonesianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject

enum class SalesFilter(val label: String) {
    SEMUA("Semua"),
    BELUM_BAYAR("Belum Bayar"),
    LUNAS("Lunas"),
}

enum class SalesErrorCode {
    MISSING_WALLET_FOR_PAID,
    MARK_PAID_FAILED,
    MARK_PROCESSED_FAILED,
    MARK_DELIVERED_FAILED,
    MISSING_BUSINESS_BOOK,
    BUYER_REQUIRED,
    MIN_QTY,
    UNIT_PRICE_POSITIVE,
    MISSING_WALLET_ON_PAID_SAVE,
    SAVE_FAILED,
    DELETE_FAILED,
}

data class SaleVariantOption(
    val id: String,
    val productId: String,
    val productName: String,
    val variantName: String,
    val displayLabel: String,
    val price: Long,
)

data class BulkOrderDraft(
    val buyer: String,
    val variantId: String,
    val qty: Int,
    val unitPrice: Long,
    val isPaid: Boolean,
    val note: String = "",
    val dueAtMillis: Long? = null,
)

data class SalesOrderItem(
    val id: String,
    val buyer: String,
    val variantId: String,
    val variantLabel: String,
    val qty: Int,
    val unitPrice: Long,
    val totalAmount: Long,
    val isPaid: Boolean,
    val stage: OrderStage = if (isPaid) OrderStage.PAID else OrderStage.ORDERED,
    val paidTransactionId: String?,
    val occurredAtMillis: Long,
    val dateLabel: String,
    val note: String,
    val hasVariantMatch: Boolean = true,
    val dueAtMillis: Long? = null,
    val deliveredAtMillis: Long? = null,
) {
    val isDelivered: Boolean get() = deliveredAtMillis != null
    val isCompleted: Boolean get() = isPaid && isDelivered
}

data class SalesUiState(
    val hasBusinessBook: Boolean = false,
    val businessBookId: String = "",
    val businessBookName: String = "",
    val selectedFilter: SalesFilter = SalesFilter.SEMUA,
    val selectedMonth: YearMonth? = null,
    val searchQuery: String = "",
    val dateFrom: LocalDate? = null,
    val dateTo: LocalDate? = null,
    val sortNewestFirst: Boolean = true,
    val currentMonth: YearMonth = YearMonth.now(DefaultLedgerCalculator.JAKARTA_ZONE),
    val monthFilterLabel: String = "Semua Bulan",
    val orders: List<SalesOrderItem> = emptyList(),
    val allCount: Int = 0,
    val unpaidCount: Int = 0,
    val paidCount: Int = 0,
    val paidTotal: Long = 0L,
    val unpaidTotal: Long = 0L,
    val variants: List<SaleVariantOption> = emptyList(),
    val wallets: List<Wallet> = emptyList(),
    val customerSummaries: List<CustomerSummary> = emptyList(),
    val defaultBusinessWalletId: String = "",
    val errorMessage: String? = null,
    val errorCode: SalesErrorCode? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
class SalesViewModel(
    private val repository: KasakuRepository,
    private val clock: Clock,
    private val idGenerator: () -> String,
) : ViewModel() {

    @Inject
    constructor(
        repository: KasakuRepository,
    ) : this(
        repository = repository,
        clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE),
        idGenerator = { UUID.randomUUID().toString() },
    )

    private val selectedFilter = MutableStateFlow(SalesFilter.SEMUA)
    private val selectedMonth = MutableStateFlow<YearMonth?>(null)
    private val searchQuery = MutableStateFlow("")
    private val dateRange = MutableStateFlow<Pair<LocalDate?, LocalDate?>>(null to null)
    private val sortNewestFirst = MutableStateFlow(true)
    private val errorState = MutableStateFlow<Pair<SalesErrorCode?, String?>?>(null)

    private data class SalesQueryState(
        val filter: SalesFilter,
        val monthFilter: YearMonth?,
        val search: String,
        val from: LocalDate?,
        val to: LocalDate?,
        val sortNewestFirst: Boolean,
    )

    private val queryFlow = combine(
        selectedFilter,
        selectedMonth,
        searchQuery,
        dateRange,
        sortNewestFirst,
    ) { filter, monthFilter, search, range, newestFirst ->
        SalesQueryState(filter, monthFilter, search, range.first, range.second, newestFirst)
    }

    private data class SalesDataBundle(
        val books: List<Book>,
        val wallets: List<Wallet>,
        val products: List<Product>,
        val variants: List<SaleVariant>,
        val orders: List<Order>,
    )

    private val dataFlow = combine(
        repository.observeBooks(),
        repository.observeWallets(),
        repository.observeProducts(),
        repository.observeSaleVariants(),
        repository.observeOrders(),
    ) { books, wallets, products, variants, orders ->
        SalesDataBundle(books, wallets, products, variants, orders)
    }

    val uiState: StateFlow<SalesUiState> = combine(
        dataFlow,
        queryFlow,
        errorState,
    ) { bundle, query, err ->
        buildUiState(bundle, query, err)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SalesUiState(
            currentMonth = YearMonth.now(clock.withZone(DefaultLedgerCalculator.JAKARTA_ZONE)),
        ),
    )

    fun selectFilter(filter: SalesFilter) {
        selectedFilter.value = filter
    }

    fun toggleMonthFilter() {
        val currentMonth = YearMonth.now(clock.withZone(DefaultLedgerCalculator.JAKARTA_ZONE))
        selectedMonth.value = if (selectedMonth.value == null) currentMonth else null
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setDateRange(from: LocalDate?, to: LocalDate?) {
        dateRange.value = from to to
    }

    fun toggleSortOrder() {
        sortNewestFirst.value = !sortNewestFirst.value
    }

    fun clearError() {
        errorState.value = null
    }

    fun markOrderProcessed(orderId: String) {
        viewModelScope.launch {
            try {
                errorState.value = null
                repository.markOrderProcessed(
                    orderId = orderId,
                    processedAt = clock.millis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.MARK_PROCESSED_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal memproses pesanan.")
            }
        }
    }

    fun markOrderDelivered(orderId: String) {
        viewModelScope.launch {
            try {
                errorState.value = null
                repository.markOrderDelivered(
                    orderId = orderId,
                    deliveredAt = clock.millis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.MARK_DELIVERED_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal menandai pesanan sudah diantar.")
            }
        }
    }

    fun bulkAdvanceDeliveryStage(orderIds: Set<String>) {
        if (orderIds.isEmpty()) return
        viewModelScope.launch {
            try {
                errorState.value = null
                val now = clock.millis()
                orderIds.forEach { id ->
                    val existing = repository.getOrderById(id) ?: return@forEach
                    when {
                        existing.stage == OrderStage.ORDERED ->
                            repository.markOrderProcessed(orderId = id, processedAt = now)
                        !existing.isDelivered ->
                            repository.markOrderDelivered(orderId = id, deliveredAt = now)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.MARK_DELIVERED_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal memperbarui status pesanan terpilih.")
            }
        }
    }

    fun bulkMarkPaid(orderIds: Set<String>, walletId: String? = null) {
        if (orderIds.isEmpty()) return
        val targetWalletId = walletId?.takeIf { it.isNotBlank() }
            ?: uiState.value.defaultBusinessWalletId
        if (targetWalletId.isBlank()) {
            errorState.value = SalesErrorCode.MISSING_WALLET_FOR_PAID to
                "Tambahkan dompet usaha di Setelan sebelum menandai lunas."
            return
        }
        viewModelScope.launch {
            try {
                errorState.value = null
                val now = clock.millis()
                orderIds.forEach { id ->
                    val existing = repository.getOrderById(id) ?: return@forEach
                    if (!existing.isPaid) {
                        repository.markOrderPaid(
                            orderId = id,
                            walletId = targetWalletId,
                            paidAt = now,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.MARK_PAID_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal menandai pesanan terpilih lunas.")
            }
        }
    }

    fun bulkDeleteOrders(orderIds: Set<String>) {
        if (orderIds.isEmpty()) return
        viewModelScope.launch {
            try {
                errorState.value = null
                val now = clock.millis()
                orderIds.forEach { id ->
                    val existing = repository.getOrderById(id)
                    repository.softDeleteOrder(id, now)
                    if (existing?.paidTransactionId != null) {
                        repository.softDeleteTransaction(existing.paidTransactionId, now)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.DELETE_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal menghapus pesanan terpilih.")
            }
        }
    }

    fun markOrderPaid(orderId: String, walletId: String? = null) {
        val targetWalletId = walletId?.takeIf { it.isNotBlank() }
            ?: uiState.value.defaultBusinessWalletId
        if (targetWalletId.isBlank()) {
            errorState.value = SalesErrorCode.MISSING_WALLET_FOR_PAID to
                "Tambahkan dompet usaha di Setelan sebelum menandai lunas."
            return
        }
        viewModelScope.launch {
            try {
                errorState.value = null
                repository.markOrderPaid(
                    orderId = orderId,
                    walletId = targetWalletId,
                    paidAt = clock.millis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.MARK_PAID_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal menandai pesanan lunas.")
            }
        }
    }

    fun saveOrder(
        editingOrderId: String? = null,
        buyer: String,
        variantId: String,
        qty: Int,
        unitPrice: Long,
        isPaid: Boolean,
        walletId: String? = null,
        occurredAtMillis: Long = clock.millis(),
        note: String = "",
        dueAtMillis: Long? = null,
    ) {
        val state = uiState.value
        val bookId = state.businessBookId
        if (bookId.isBlank()) {
            errorState.value = SalesErrorCode.MISSING_BUSINESS_BOOK to "Buku usaha belum diatur."
            return
        }
        val cleanBuyer = buyer.trim()
        if (cleanBuyer.isEmpty()) {
            errorState.value = SalesErrorCode.BUYER_REQUIRED to "Nama pembeli wajib diisi."
            return
        }
        if (qty <= 0) {
            errorState.value = SalesErrorCode.MIN_QTY to "Jumlah pesanan minimal 1."
            return
        }
        if (unitPrice <= 0L) {
            errorState.value = SalesErrorCode.UNIT_PRICE_POSITIVE to "Harga satuan harus lebih dari Rp 0."
            return
        }
        if (isPaid) {
            val resolvedWallet = walletId?.takeIf { it.isNotBlank() } ?: state.defaultBusinessWalletId
            if (resolvedWallet.isBlank()) {
                errorState.value = SalesErrorCode.MISSING_WALLET_ON_PAID_SAVE to
                    "Tambahkan dompet usaha terlebih dahulu untuk pesanan lunas."
                return
            }
        }

        viewModelScope.launch {
            try {
                errorState.value = null
                val now = clock.millis()
                val existing = editingOrderId?.let { repository.getOrderById(it) }
                val orderId = existing?.id ?: idGenerator()

                val baseOrder = Order(
                    id = orderId,
                    bookId = bookId,
                    occurredAtMillis = occurredAtMillis,
                    buyer = cleanBuyer,
                    variantId = variantId,
                    qty = qty,
                    unitPrice = unitPrice,
                    isPaid = existing?.isPaid ?: false,
                    paidTransactionId = existing?.paidTransactionId,
                    note = note.trim(),
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    stage = existing?.stage ?: OrderStage.ORDERED,
                    dueAtMillis = dueAtMillis,
                    deliveredAtMillis = existing?.deliveredAtMillis,
                )

                repository.upsertOrder(baseOrder)

                if (existing != null && existing.isPaid && existing.paidTransactionId != null) {
                    val linkedTx = repository.getTransactionById(existing.paidTransactionId)
                    if (linkedTx != null) {
                        repository.upsertTransaction(
                            linkedTx.copy(
                                amount = baseOrder.totalAmount,
                                merchant = cleanBuyer,
                                updatedAt = now,
                            ),
                        )
                    }
                } else if (isPaid && !baseOrder.isPaid) {
                    val targetWalletId = walletId?.takeIf { it.isNotBlank() }
                        ?: state.defaultBusinessWalletId
                    repository.markOrderPaid(
                        orderId = orderId,
                        walletId = targetWalletId,
                        paidAt = occurredAtMillis,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.SAVE_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal menyimpan pesanan.")
            }
        }
    }

    fun saveBulkOrders(
        drafts: List<BulkOrderDraft>,
        walletId: String? = null,
        occurredAtMillis: Long = clock.millis(),
    ) {
        if (drafts.isEmpty()) return
        val state = uiState.value
        val bookId = state.businessBookId
        if (bookId.isBlank()) {
            errorState.value = SalesErrorCode.MISSING_BUSINESS_BOOK to "Buku usaha belum diatur."
            return
        }
        val targetWalletId = walletId?.takeIf { it.isNotBlank() } ?: state.defaultBusinessWalletId
        if (drafts.any { it.isPaid } && targetWalletId.isBlank()) {
            errorState.value = SalesErrorCode.MISSING_WALLET_ON_PAID_SAVE to
                "Tambahkan dompet usaha terlebih dahulu untuk pesanan lunas."
            return
        }
        viewModelScope.launch {
            try {
                errorState.value = null
                val now = clock.millis()
                drafts.forEachIndexed { idx, draft ->
                    val cleanBuyer = draft.buyer.trim()
                    if (cleanBuyer.isEmpty() || draft.qty <= 0 || draft.unitPrice <= 0L || draft.variantId.isBlank()) {
                        return@forEachIndexed
                    }
                    val orderId = idGenerator()
                    val order = Order(
                        id = orderId,
                        bookId = bookId,
                        occurredAtMillis = occurredAtMillis + idx,
                        buyer = cleanBuyer,
                        variantId = draft.variantId,
                        qty = draft.qty,
                        unitPrice = draft.unitPrice,
                        isPaid = false,
                        paidTransactionId = null,
                        note = draft.note.trim(),
                        createdAt = now + idx,
                        updatedAt = now + idx,
                        stage = OrderStage.ORDERED,
                        dueAtMillis = draft.dueAtMillis,
                    )
                    repository.upsertOrder(order)
                    if (draft.isPaid) {
                        repository.markOrderPaid(
                            orderId = orderId,
                            walletId = targetWalletId,
                            paidAt = occurredAtMillis + idx,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.SAVE_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal menyimpan pesanan.")
            }
        }
    }

    fun deleteOrder(orderId: String) {
        viewModelScope.launch {
            try {
                errorState.value = null
                val now = clock.millis()
                val existing = repository.getOrderById(orderId)
                repository.softDeleteOrder(orderId, now)
                if (existing?.paidTransactionId != null) {
                    repository.softDeleteTransaction(existing.paidTransactionId, now)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorState.value = SalesErrorCode.DELETE_FAILED to
                    (e.message?.takeIf { it.isNotBlank() } ?: "Gagal menghapus pesanan.")
            }
        }
    }

    private fun buildUiState(
        bundle: SalesDataBundle,
        query: SalesQueryState,
        err: Pair<SalesErrorCode?, String?>?,
    ): SalesUiState {
        val filter = query.filter
        val monthFilter = query.monthFilter
        val cleanSearch = query.search.trim().lowercase()
        val currentMonth = YearMonth.now(clock.withZone(DefaultLedgerCalculator.JAKARTA_ZONE))
        val activeBooks = bundle.books.filter { it.deletedAt == null }
        val businessBook = activeBooks.firstOrNull { it.kind == BookKind.BUSINESS }

        val activeWallets = bundle.wallets.filter { it.deletedAt == null && !it.isArchived }
        val businessWallets = if (businessBook != null) {
            activeWallets.filter { it.bookId == businessBook.id }
        } else {
            emptyList()
        }
        val orderedWallets = businessWallets + activeWallets.filter { it.bookId != businessBook?.id }
        val defaultBusinessWalletId = businessWallets.firstOrNull()?.id
            ?: activeWallets.firstOrNull()?.id.orEmpty()

        if (businessBook == null) {
            return SalesUiState(
                hasBusinessBook = false,
                selectedFilter = filter,
                selectedMonth = monthFilter,
                searchQuery = query.search,
                dateFrom = query.from,
                dateTo = query.to,
                sortNewestFirst = query.sortNewestFirst,
                currentMonth = currentMonth,
                monthFilterLabel = monthFilter?.let { IndonesianFormatters.formatShortMonthYear(it) }
                    ?: "Semua Bulan",
                wallets = orderedWallets,
                defaultBusinessWalletId = defaultBusinessWalletId,
                errorMessage = err?.second,
                errorCode = err?.first,
                isLoading = false,
            )
        }

        val productsById = bundle.products
            .filter { it.deletedAt == null && it.bookId == businessBook.id }
            .associateBy { it.id }

        val variants = bundle.variants
            .filter { it.deletedAt == null && it.bookId == businessBook.id }
            .map { variant ->
                val productName = productsById[variant.productId]?.name.orEmpty()
                val label = if (productName.isNotBlank() && !variant.name.contains(productName, ignoreCase = true)) {
                    "$productName - ${variant.name}"
                } else {
                    variant.name
                }
                SaleVariantOption(
                    id = variant.id,
                    productId = variant.productId,
                    productName = productName,
                    variantName = variant.name,
                    displayLabel = label,
                    price = variant.price,
                )
            }
        val variantsById = variants.associateBy { it.id }

        val baseOrders = bundle.orders
            .filter { it.deletedAt == null && it.bookId == businessBook.id }
            .filter { order ->
                monthFilter == null || toJakartaYearMonth(order.occurredAtMillis) == monthFilter
            }
            .filter { order ->
                val d = Instant.ofEpochMilli(order.occurredAtMillis)
                    .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
                    .toLocalDate()
                (query.from == null || !d.isBefore(query.from)) &&
                    (query.to == null || !d.isAfter(query.to))
            }
            .filter { order ->
                if (cleanSearch.isEmpty()) {
                    true
                } else {
                    val varLabel = variantsById[order.variantId]?.displayLabel.orEmpty()
                    order.buyer.lowercase().contains(cleanSearch) ||
                        varLabel.lowercase().contains(cleanSearch) ||
                        order.note.lowercase().contains(cleanSearch)
                }
            }
        val activeOrders = if (query.sortNewestFirst) {
            baseOrders.sortedWith(
                compareByDescending<Order> { it.occurredAtMillis }
                    .thenByDescending { it.createdAt },
            )
        } else {
            baseOrders.sortedWith(
                compareBy<Order> { it.occurredAtMillis }
                    .thenBy { it.createdAt },
            )
        }

        val paidTotal = activeOrders.filter { it.isPaid }.sumOf { it.totalAmount }
        val unpaidTotal = activeOrders.filter { !it.isPaid }.sumOf { it.totalAmount }
        val paidCount = activeOrders.count { it.isPaid }
        val unpaidCount = activeOrders.count { !it.isPaid }

        val filteredOrders = when (filter) {
            SalesFilter.SEMUA -> activeOrders
            SalesFilter.BELUM_BAYAR -> activeOrders.filter { !it.isPaid }
            SalesFilter.LUNAS -> activeOrders.filter { it.isPaid }
        }.map { order ->
            val matchedVariant = variantsById[order.variantId]
            val variantLabel = matchedVariant?.displayLabel ?: "Varian"
            SalesOrderItem(
                id = order.id,
                buyer = order.buyer,
                variantId = order.variantId,
                variantLabel = variantLabel,
                qty = order.qty,
                unitPrice = order.unitPrice,
                totalAmount = order.totalAmount,
                isPaid = order.isPaid,
                stage = order.stage,
                paidTransactionId = order.paidTransactionId,
                occurredAtMillis = order.occurredAtMillis,
                dateLabel = IndonesianFormatters.formatShortDate(order.occurredAtMillis),
                note = order.note,
                hasVariantMatch = matchedVariant != null,
                dueAtMillis = order.dueAtMillis,
                deliveredAtMillis = order.deliveredAtMillis,
            )
        }
        val customerSummaries = OrderPlanningHelper.summarizeCustomers(
            bundle.orders.filter { it.deletedAt == null && it.bookId == businessBook.id },
        )

        return SalesUiState(
            hasBusinessBook = true,
            businessBookId = businessBook.id,
            businessBookName = businessBook.name,
            selectedFilter = filter,
            selectedMonth = monthFilter,
            searchQuery = query.search,
            dateFrom = query.from,
            dateTo = query.to,
            sortNewestFirst = query.sortNewestFirst,
            currentMonth = currentMonth,
            monthFilterLabel = monthFilter?.let { IndonesianFormatters.formatShortMonthYear(it) }
                ?: "Semua Bulan",
            orders = filteredOrders,
            allCount = activeOrders.size,
            unpaidCount = unpaidCount,
            paidCount = paidCount,
            paidTotal = paidTotal,
            unpaidTotal = unpaidTotal,
            variants = variants,
            wallets = orderedWallets,
            customerSummaries = customerSummaries,
            defaultBusinessWalletId = defaultBusinessWalletId,
            errorMessage = err?.second,
            errorCode = err?.first,
            isLoading = false,
        )
    }

    private fun toJakartaYearMonth(millis: Long): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(millis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE))
}
