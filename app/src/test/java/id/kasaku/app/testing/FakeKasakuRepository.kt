package id.kasaku.app.testing

import id.kasaku.app.data.local.KasakuSeedBundle
import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

class FakeKasakuRepository(
    private val ledgerCalculator: LedgerCalculator = DefaultLedgerCalculator(),
) : KasakuRepository {

    private val booksFlow = MutableStateFlow<List<Book>>(emptyList())
    private val walletsFlow = MutableStateFlow<List<Wallet>>(emptyList())
    private val partnersFlow = MutableStateFlow<List<Partner>>(emptyList())
    private val categoriesFlow = MutableStateFlow<List<Category>>(emptyList())
    private val transactionsFlow = MutableStateFlow<List<Transaction>>(emptyList())
    private val purchaseItemsFlow = MutableStateFlow<List<PurchaseItem>>(emptyList())
    private val materialsFlow = MutableStateFlow<List<Material>>(emptyList())
    private val productsFlow = MutableStateFlow<List<Product>>(emptyList())
    private val saleVariantsFlow = MutableStateFlow<List<SaleVariant>>(emptyList())
    private val ordersFlow = MutableStateFlow<List<Order>>(emptyList())
    private val recipeItemsFlow = MutableStateFlow<List<RecipeItem>>(emptyList())
    private val notifLogsFlow = MutableStateFlow<List<NotificationLogEntity>>(emptyList())

    val savedTransactions: MutableList<Transaction> = mutableListOf()
    val savedItemsHistory: MutableList<Pair<String, List<PurchaseItem>>> = mutableListOf()
    val softDeletedTransactionIds: MutableList<String> = mutableListOf()

    fun setSeed(bundle: KasakuSeedBundle) {
        booksFlow.value = bundle.books
        walletsFlow.value = bundle.wallets
        partnersFlow.value = bundle.partners
        categoriesFlow.value = bundle.categories
        transactionsFlow.value = bundle.transactions
        purchaseItemsFlow.value = bundle.purchaseItems
        materialsFlow.value = bundle.materials
        productsFlow.value = bundle.products
        saleVariantsFlow.value = bundle.saleVariants
        ordersFlow.value = bundle.orders
    }

    override fun observeBooks(): Flow<List<Book>> =
        booksFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeWallets(): Flow<List<Wallet>> =
        walletsFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observePartners(): Flow<List<Partner>> =
        partnersFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeCategories(): Flow<List<Category>> =
        categoriesFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeTransactions(): Flow<List<Transaction>> =
        transactionsFlow.map { rows ->
            rows.filter { it.deletedAt == null }
                .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })
        }

    override fun observeAllTransactionsIncludingDeleted(): Flow<List<Transaction>> =
        transactionsFlow.map { rows ->
            rows.sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })
        }

    override fun observePurchaseItems(): Flow<List<PurchaseItem>> =
        purchaseItemsFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeMaterials(): Flow<List<Material>> =
        materialsFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeProducts(): Flow<List<Product>> =
        productsFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeSaleVariants(): Flow<List<SaleVariant>> =
        saleVariantsFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeOrders(): Flow<List<Order>> =
        ordersFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeRecipeItems(): Flow<List<RecipeItem>> =
        recipeItemsFlow.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeDraftCount(): Flow<Int> =
        transactionsFlow.map { rows ->
            rows.count { it.deletedAt == null && it.status == TxStatus.DRAFT }
        }

    override fun observeRecentNotificationLogs(limit: Int): Flow<List<NotificationLogEntity>> =
        notifLogsFlow.map { rows ->
            rows.sortedByDescending { it.postedAtMillis }.take(limit)
        }

    override suspend fun existsTransactionBySourceRef(sourceRef: String): Boolean =
        transactionsFlow.value.any { it.deletedAt == null && it.sourceRef == sourceRef }

    override suspend fun recordNotificationLogAndPrune(
        log: NotificationLogEntity,
        pruneBeforeMillis: Long,
    ) {
        notifLogsFlow.value = (upsertById(notifLogsFlow.value, log) { it.id })
            .filter { it.postedAtMillis >= pruneBeforeMillis }
    }

    override suspend fun getBookById(id: String): Book? =
        booksFlow.value.firstOrNull { it.id == id && it.deletedAt == null }

    override suspend fun getWalletById(id: String): Wallet? =
        walletsFlow.value.firstOrNull { it.id == id && it.deletedAt == null }

    override suspend fun getTransactionById(id: String): Transaction? =
        transactionsFlow.value.firstOrNull { it.id == id && it.deletedAt == null }

    override suspend fun getOrderById(id: String): Order? =
        ordersFlow.value.firstOrNull { it.id == id && it.deletedAt == null }

    override suspend fun upsertBook(book: Book) {
        booksFlow.value = upsertById(booksFlow.value, book) { it.id }
    }

    override suspend fun upsertWallet(wallet: Wallet) {
        walletsFlow.value = upsertById(walletsFlow.value, wallet) { it.id }
    }

    override suspend fun upsertPartner(partner: Partner) {
        partnersFlow.value = upsertById(partnersFlow.value, partner) { it.id }
    }

    override suspend fun upsertCategory(category: Category) {
        categoriesFlow.value = upsertById(categoriesFlow.value, category) { it.id }
    }

    override suspend fun upsertTransaction(transaction: Transaction) {
        savedTransactions += transaction
        transactionsFlow.value = upsertById(transactionsFlow.value, transaction) { it.id }
    }

    override suspend fun saveTransactionWithItems(
        transaction: Transaction,
        items: List<PurchaseItem>,
    ) {
        savedTransactions += transaction
        val normalized = items.map { it.copy(transactionId = transaction.id) }
        savedItemsHistory += transaction.id to normalized
        transactionsFlow.value = upsertById(transactionsFlow.value, transaction) { it.id }
        purchaseItemsFlow.value = purchaseItemsFlow.value
            .filterNot { it.transactionId == transaction.id } + normalized
    }

    override suspend fun softDeleteTransaction(id: String, deletedAt: Long) {
        softDeletedTransactionIds += id
        transactionsFlow.value = transactionsFlow.value.map { tx ->
            if (tx.id == id) tx.copy(deletedAt = deletedAt, updatedAt = deletedAt) else tx
        }
        purchaseItemsFlow.value = purchaseItemsFlow.value.map { item ->
            if (item.transactionId == id && item.deletedAt == null) {
                item.copy(deletedAt = deletedAt, updatedAt = deletedAt)
            } else {
                item
            }
        }
    }

    override suspend fun upsertMaterial(material: Material) {
        materialsFlow.value = upsertById(materialsFlow.value, material) { it.id }
    }

    override suspend fun softDeleteMaterial(id: String, deletedAt: Long) {
        materialsFlow.value = materialsFlow.value.map { mat ->
            if (mat.id == id) mat.copy(deletedAt = deletedAt, updatedAt = deletedAt) else mat
        }
    }

    override suspend fun upsertProduct(product: Product) {
        productsFlow.value = upsertById(productsFlow.value, product) { it.id }
    }

    override suspend fun upsertSaleVariant(variant: SaleVariant) {
        saleVariantsFlow.value = upsertById(saleVariantsFlow.value, variant) { it.id }
    }

    override suspend fun upsertOrder(order: Order) {
        ordersFlow.value = upsertById(ordersFlow.value, order) { it.id }
    }

    override suspend fun softDeleteOrder(id: String, deletedAt: Long) {
        ordersFlow.value = ordersFlow.value.map { order ->
            if (order.id == id) order.copy(deletedAt = deletedAt, updatedAt = deletedAt) else order
        }
    }

    override suspend fun upsertRecipeItem(item: RecipeItem) {
        recipeItemsFlow.value = upsertById(recipeItemsFlow.value, item) { it.id }
    }

    override suspend fun softDeleteRecipeItem(id: String, deletedAt: Long) {
        recipeItemsFlow.value = recipeItemsFlow.value.map { item ->
            if (item.id == id) item.copy(deletedAt = deletedAt, updatedAt = deletedAt) else item
        }
    }

    override suspend fun markOrderProcessed(orderId: String, processedAt: Long): Order {
        val existing = getOrderById(orderId) ?: error("Order not found: $orderId")
        if (existing.stage != OrderStage.ORDERED) return existing
        val nextStage = if (existing.isPaid) OrderStage.PAID else OrderStage.PROCESSED
        val updated = existing.copy(stage = nextStage, updatedAt = processedAt)
        upsertOrder(updated)
        return updated
    }

    override suspend fun markOrderDelivered(orderId: String, deliveredAt: Long): Order {
        val existing = getOrderById(orderId) ?: error("Order not found: $orderId")
        if (existing.isDelivered && existing.stage != OrderStage.ORDERED) return existing
        val nextStage = when {
            existing.isPaid -> OrderStage.PAID
            existing.stage == OrderStage.ORDERED -> OrderStage.PROCESSED
            else -> existing.stage
        }
        val updated = existing.copy(
            stage = nextStage,
            deliveredAtMillis = existing.deliveredAtMillis ?: deliveredAt,
            updatedAt = deliveredAt,
        )
        upsertOrder(updated)
        return updated
    }

    override suspend fun markOrderPaid(orderId: String, walletId: String, paidAt: Long): Transaction {
        val order = getOrderById(orderId) ?: error("Order not found: $orderId")
        val wallet = getWalletById(walletId) ?: error("Wallet not found: $walletId")
        val orderBookKind = getBookById(order.bookId)?.kind ?: BookKind.BUSINESS
        val walletBookKind = getBookById(wallet.bookId)?.kind ?: orderBookKind
        val tx = Transaction(
            id = UUID.randomUUID().toString(),
            type = TxType.INCOME,
            status = TxStatus.CONFIRMED,
            source = TxSource.MANUAL,
            walletId = wallet.id,
            bookId = order.bookId,
            amount = order.totalAmount,
            occurredAtMillis = paidAt,
            merchant = order.buyer,
            capitalEffect = ledgerCalculator.deriveCapitalEffect(
                type = TxType.INCOME,
                sourceWalletBookKind = walletBookKind,
                targetBookKind = orderBookKind,
            ),
            orderId = order.id,
        )
        upsertTransaction(tx)
        val nextStage = if (order.stage == OrderStage.ORDERED) OrderStage.ORDERED else OrderStage.PAID
        upsertOrder(order.copy(isPaid = true, paidTransactionId = tx.id, stage = nextStage))
        return tx
    }

    override suspend fun ensureDefaultLocalSeed() {
        if (booksFlow.value.isEmpty()) {
            setSeed(SeedData.buildDefaultLocalSeed())
        }
    }

    override suspend fun applyDemoBusinessPreset() {
        setSeed(SeedData.buildDemoBusinessPreset())
    }

    private inline fun <T> upsertById(
        list: List<T>,
        item: T,
        crossinline idSelector: (T) -> String,
    ): List<T> {
        val itemId = idSelector(item)
        val index = list.indexOfFirst { idSelector(it) == itemId }
        return if (index >= 0) {
            list.toMutableList().apply { set(index, item) }
        } else {
            list + item
        }
    }
}
