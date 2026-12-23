package id.kasaku.app.data.repository

import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.Budget
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.RecurringTransaction
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.Wallet
import kotlinx.coroutines.flow.Flow

data class DeletedRecordSummary(
    val tableName: String,
    val id: String,
    val label: String,
    val deletedAt: Long,
)

interface KasakuRepository {
    fun observeBooks(): Flow<List<Book>>
    fun observeWallets(): Flow<List<Wallet>>
    fun observePartners(): Flow<List<Partner>>
    fun observeCategories(): Flow<List<Category>>
    fun observeTransactions(): Flow<List<Transaction>>
    fun observeAllTransactionsIncludingDeleted(): Flow<List<Transaction>>
    fun observePurchaseItems(): Flow<List<PurchaseItem>>
    fun observeMaterials(): Flow<List<Material>>
    fun observeProducts(): Flow<List<Product>>
    fun observeSaleVariants(): Flow<List<SaleVariant>>
    fun observeOrders(): Flow<List<Order>>
    fun observeRecipeItems(): Flow<List<RecipeItem>>
    fun observeDraftCount(): Flow<Int>
    fun observeRecentNotificationLogs(limit: Int = 50): Flow<List<NotificationLogEntity>>

    suspend fun getBookById(id: String): Book?
    suspend fun getWalletById(id: String): Wallet?
    suspend fun getTransactionById(id: String): Transaction?
    suspend fun getOrderById(id: String): Order?
    suspend fun existsTransactionBySourceRef(sourceRef: String): Boolean

    suspend fun recordNotificationLogAndPrune(log: NotificationLogEntity, pruneBeforeMillis: Long)

    suspend fun upsertBook(book: Book)
    suspend fun upsertWallet(wallet: Wallet)
    suspend fun upsertPartner(partner: Partner)
    suspend fun upsertCategory(category: Category)
    suspend fun upsertTransaction(transaction: Transaction)
    suspend fun saveTransactionWithItems(transaction: Transaction, items: List<PurchaseItem>)
    suspend fun softDeleteTransaction(id: String, deletedAt: Long = System.currentTimeMillis())
    suspend fun upsertMaterial(material: Material)
    suspend fun softDeleteMaterial(id: String, deletedAt: Long = System.currentTimeMillis())
    suspend fun upsertProduct(product: Product)
    suspend fun softDeleteProductWithChildren(productId: String, deletedAt: Long = System.currentTimeMillis()) {}
    suspend fun upsertSaleVariant(variant: SaleVariant)
    suspend fun upsertOrder(order: Order)
    suspend fun softDeleteOrder(id: String, deletedAt: Long = System.currentTimeMillis())
    suspend fun upsertRecipeItem(item: RecipeItem)
    suspend fun softDeleteRecipeItem(id: String, deletedAt: Long = System.currentTimeMillis())

    /**
     * Marks [orderId] as being processed: materials are consumed from stock via its recipe,
     * but no income transaction is created yet.
     */
    suspend fun markOrderProcessed(
        orderId: String,
        processedAt: Long = System.currentTimeMillis(),
    ): Order

    /**
     * Marks [orderId] as delivered to the customer independently of payment status.
     * Also advances stage from ORDERED so stock is consumed if not yet processed.
     */
    suspend fun markOrderDelivered(
        orderId: String,
        deliveredAt: Long = System.currentTimeMillis(),
    ): Order = getOrderById(orderId) ?: error("Order not found: $orderId")

    /**
     * Atomically marks [orderId] as paid into [walletId] at [paidAt], creating a confirmed
     * INCOME transaction linked via `orderId` and `paidTransactionId`.
     */
    suspend fun markOrderPaid(
        orderId: String,
        walletId: String,
        paidAt: Long = System.currentTimeMillis(),
    ): Transaction

    /**
     * Seeds neutral local defaults (1 Personal book, 1 Cash wallet, default personal categories)
     * when the database contains no books yet.
     */
    suspend fun ensureDefaultLocalSeed()

    /**
     * Replaces current local ledger tables with the user-triggered Dec 18, 2026 preset.
     */
    suspend fun applyDemoBusinessPreset()

    suspend fun getDeletedRecords(): List<DeletedRecordSummary> = emptyList()
    suspend fun restoreDeletedRecord(tableName: String, id: String) {}
    suspend fun restoreAllDeletedMaterialsAndRecipes(): Int = 0
    suspend fun permanentlyDeleteRecord(tableName: String, id: String) {}
    suspend fun permanentlyDeleteAllDeleted(): Int = 0

    fun observeBudgets(): Flow<List<Budget>> = kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun upsertBudget(budget: Budget) {}
    suspend fun softDeleteBudget(id: String, deletedAt: Long = System.currentTimeMillis()) {}

    fun observeRecurringTransactions(): Flow<List<RecurringTransaction>> = kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun upsertRecurringTransaction(item: RecurringTransaction) {}
    suspend fun softDeleteRecurringTransaction(id: String, deletedAt: Long = System.currentTimeMillis()) {}
    suspend fun runDueRecurringTransactions(): Int = 0
}
