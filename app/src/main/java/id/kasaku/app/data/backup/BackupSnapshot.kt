package id.kasaku.app.data.backup

import id.kasaku.app.data.local.BookEntity
import id.kasaku.app.data.local.BudgetEntity
import id.kasaku.app.data.local.CategoryEntity
import id.kasaku.app.data.local.MaterialEntity
import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.local.OrderEntity
import id.kasaku.app.data.local.PartnerEntity
import id.kasaku.app.data.local.ProductEntity
import id.kasaku.app.data.local.PurchaseItemEntity
import id.kasaku.app.data.local.RecipeItemEntity
import id.kasaku.app.data.local.RecurringTransactionEntity
import id.kasaku.app.data.local.SaleVariantEntity
import id.kasaku.app.data.local.SyncStateEntity
import id.kasaku.app.data.local.TransactionEntity
import id.kasaku.app.data.local.WalletEntity
import kotlinx.serialization.Serializable

@Serializable
data class BackupSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long = 0L,
    val appVersion: String = "0.1.0",
    val books: List<BookEntity> = emptyList(),
    val wallets: List<WalletEntity> = emptyList(),
    val partners: List<PartnerEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val purchaseItems: List<PurchaseItemEntity> = emptyList(),
    val materials: List<MaterialEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val variants: List<SaleVariantEntity> = emptyList(),
    val orders: List<OrderEntity> = emptyList(),
    val recipeItems: List<RecipeItemEntity> = emptyList(),
    val syncStates: List<SyncStateEntity> = emptyList(),
    val notificationLogs: List<NotificationLogEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val recurringTransactions: List<RecurringTransactionEntity> = emptyList(),
) {
    fun toCounts(): BackupCounts = BackupCounts(
        books = books.size,
        wallets = wallets.size,
        partners = partners.size,
        categories = categories.size,
        transactions = transactions.size,
        purchaseItems = purchaseItems.size,
        materials = materials.size,
        products = products.size,
        variants = variants.size,
        orders = orders.size,
    )

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}

data class BackupCounts(
    val books: Int,
    val wallets: Int,
    val partners: Int,
    val categories: Int,
    val transactions: Int,
    val purchaseItems: Int,
    val materials: Int,
    val products: Int,
    val variants: Int,
    val orders: Int,
)

enum class BackupError {
    INVALID_JSON,
    UNSUPPORTED_VERSION,
    INVALID_DATA,
    IO_ERROR,
}

sealed interface BackupResult {
    data class Success(val counts: BackupCounts) : BackupResult
    data class Failure(val code: BackupError, val message: String) : BackupResult
}

interface BackupCodec {
    fun encode(snapshot: BackupSnapshot): String
    fun decode(json: String): Result<BackupSnapshot>
}
