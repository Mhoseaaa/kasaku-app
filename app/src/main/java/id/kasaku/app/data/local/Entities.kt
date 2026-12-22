package id.kasaku.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val syncSheetId: String? = null,
    val hppPricePolicy: String,
    val equipmentCapitalTarget: Long = 0L,
    val capitalRefillBps: Int = 3_000,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "wallets",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class WalletEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val name: String,
    val bankLabel: String = "",
    val accountMask: String = "",
    val openingBalance: Long = 0L,
    val openingDateEpochDay: Long,
    val isArchived: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "partners",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class PartnerEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val name: String,
    val shareBps: Int,
    val isSelf: Boolean = false,
    val openingCapital: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["bookKind"]),
        Index(value = ["deletedAt"]),
    ],
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val bookKind: String,
    val name: String,
    val iconKey: String = "tag",
    val colorKey: String = "yellow",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["walletId"]),
        Index(value = ["toWalletId"]),
        Index(value = ["status"]),
        Index(value = ["occurredAtMillis"]),
        Index(value = ["orderId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val status: String,
    val source: String,
    val sourceRef: String? = null,
    val walletId: String,
    val toWalletId: String? = null,
    val bookId: String,
    val amount: Long,
    val occurredAtMillis: Long,
    val merchant: String = "",
    val note: String = "",
    val categoryId: String? = null,
    val capitalEffect: String,
    val fundingPocket: String = "OPERATING",
    val partnerId: String? = null,
    val orderId: String? = null,
    val isHistorical: Boolean = false,
    val aiConfidence: Float? = null,
    val rawText: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "purchase_items",
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["materialId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class PurchaseItemEntity(
    @PrimaryKey val id: String,
    val transactionId: String,
    val materialId: String? = null,
    val nameRaw: String,
    val qtyLabel: String = "",
    val contentQty: Double = 0.0,
    val contentUnit: String = "",
    val price: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "materials",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class MaterialEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val name: String,
    val kind: String,
    val baseUnit: String = "gram",
    val aliasesJson: String = "[]",
    val lowStockThreshold: Double = 0.0,
    val manualHighestUnitPrice: Double? = null,
    val stockAdjustment: Double = 0.0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "products",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val name: String,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "sale_variants",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["productId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class SaleVariantEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val productId: String,
    val name: String,
    val price: Long,
    val portionFactor: Double = 1.0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "orders",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["variantId"]),
        Index(value = ["occurredAtMillis"]),
        Index(value = ["isPaid"]),
        Index(value = ["deletedAt"]),
    ],
)
data class OrderEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val occurredAtMillis: Long,
    val buyer: String,
    val variantId: String,
    val qty: Int,
    val unitPrice: Long,
    val isPaid: Boolean = false,
    val paidTransactionId: String? = null,
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val stage: String = "ORDERED",
    val dueAtMillis: Long? = null,
    val deliveredAtMillis: Long? = null,
)

@Serializable
@Entity(
    tableName = "recipe_items",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["productId"]),
        Index(value = ["variantId"]),
        Index(value = ["materialId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class RecipeItemEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val productId: String,
    val variantId: String? = null,
    val materialId: String,
    val qtyPerBasePortion: Double,
    val unit: String = "gram",
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "sync_state",
    primaryKeys = ["tableName", "rowId"],
)
data class SyncStateEntity(
    val tableName: String,
    val rowId: String,
    val baseHash: String,
    val baseJson: String,
    val lastSyncedAt: Long,
)

@Serializable
@Entity(
    tableName = "notification_logs",
    indices = [
        Index(value = ["postedAtMillis"]),
        Index(value = ["parsedTxId"]),
    ],
)
data class NotificationLogEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val postedAtMillis: Long,
    val title: String,
    val text: String,
    val parsedTxId: String? = null,
    val ignoredReason: String? = null,
)

@Serializable
@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["categoryId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val categoryId: String? = null,
    val monthlyLimit: Long,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "recurring_transactions",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["walletId"]),
        Index(value = ["deletedAt"]),
    ],
)
data class RecurringTransactionEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val walletId: String,
    val categoryId: String? = null,
    val type: String = "EXPENSE",
    val amount: Long,
    val merchant: String = "",
    val note: String = "",
    val dayOfMonth: Int = 1,
    val lastPostedYearMonth: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)
