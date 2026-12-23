package id.kasaku.app.domain.model

import java.time.LocalDate
import java.time.YearMonth

enum class BookKind {
    PERSONAL,
    BUSINESS,
}

enum class TxType {
    EXPENSE,
    INCOME,
    TRANSFER,
}

enum class TxStatus {
    CONFIRMED,
    DRAFT,
}

enum class TxSource {
    MANUAL,
    RECEIPT_PHOTO,
    BANK_SCREENSHOT,
    NOTIFICATION,
    IMPORT,
}

enum class CapitalEffect {
    NONE,
    CAPITAL_IN,
    CAPITAL_OUT,
    PROFIT_SHARE,
}

enum class FundingPocket {
    OPERATING,
    CAPITAL,
}

enum class MaterialKind {
    INGREDIENT,
    PACKAGING,
    UTILITY,
    OTHER,
}

enum class HppPricePolicy {
    LATEST,
    AVERAGE,
    HIGHEST,
}

/** Production order lifecycle: ordered (no stock yet) -> processed (stock used, no income) -> paid (income recorded). */
enum class OrderStage {
    ORDERED,
    PROCESSED,
    PAID,
}

data class Book(
    val id: String,
    val name: String,
    val kind: BookKind,
    val syncSheetId: String? = null,
    val hppPricePolicy: HppPricePolicy = HppPricePolicy.LATEST,
    val equipmentCapitalTarget: Long = 0L,
    val capitalRefillBps: Int = 3_000,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class Wallet(
    val id: String,
    val bookId: String,
    val name: String,
    val bankLabel: String = "",
    val accountMask: String = "",
    val openingBalance: Long = 0L,
    val openingDate: LocalDate,
    val isArchived: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class Partner(
    val id: String,
    val bookId: String,
    val name: String,
    val shareBps: Int,
    val isSelf: Boolean = false,
    val openingCapital: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class Category(
    val id: String,
    val bookKind: BookKind,
    val name: String,
    val iconKey: String = "tag",
    val colorKey: String = "yellow",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class Transaction(
    val id: String,
    val type: TxType,
    val status: TxStatus = TxStatus.CONFIRMED,
    val source: TxSource = TxSource.MANUAL,
    val sourceRef: String? = null,
    val walletId: String,
    val toWalletId: String? = null,
    val bookId: String,
    val amount: Long,
    val occurredAtMillis: Long,
    val merchant: String = "",
    val note: String = "",
    val categoryId: String? = null,
    val capitalEffect: CapitalEffect = CapitalEffect.NONE,
    val fundingPocket: FundingPocket = FundingPocket.OPERATING,
    val partnerId: String? = null,
    val orderId: String? = null,
    val isHistorical: Boolean = false,
    val aiConfidence: Float? = null,
    val rawText: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class PurchaseItem(
    val id: String,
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

data class Material(
    val id: String,
    val bookId: String,
    val name: String,
    val kind: MaterialKind = MaterialKind.INGREDIENT,
    val baseUnit: String = "gram",
    val aliases: List<String> = emptyList(),
    val lowStockThreshold: Double = 0.0,
    val manualHighestUnitPrice: Double? = null,
    val stockAdjustment: Double = 0.0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class Product(
    val id: String,
    val bookId: String,
    val name: String,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class SaleVariant(
    val id: String,
    val bookId: String,
    val productId: String,
    val name: String,
    val price: Long,
    val portionFactor: Double = 1.0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class Order(
    val id: String,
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
    val stage: OrderStage = if (isPaid) OrderStage.PAID else OrderStage.ORDERED,
    val dueAtMillis: Long? = null,
    val deliveredAtMillis: Long? = null,
) {
    val totalAmount: Long get() = qty.toLong() * unitPrice
    val isDelivered: Boolean get() = deliveredAtMillis != null
    val isCompleted: Boolean get() = isPaid && isDelivered
}

data class RecipeItem(
    val id: String,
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

data class CategoryBreakdown(
    val categoryId: String?,
    val categoryName: String,
    val colorKey: String,
    val total: Long,
    val transactionCount: Int,
)

data class MonthlySummary(
    val bookId: String,
    val month: YearMonth,
    val totalExpense: Long,
    val totalIncome: Long,
    val netCashflow: Long,
    val expenseByCategory: List<CategoryBreakdown>,
    val transactionCount: Int,
    val wasEditedAfterMonthEnd: Boolean,
)

data class BusinessSummary(
    val bookId: String,
    val month: YearMonth,
    val cashTotal: Long,
    val capitalByPartner: Map<String, Long>,
    val totalCapitalRight: Long,
    val surplus: Long,
    val profitShares: Map<String, Long>,
    val profitWithdrawnByPartner: Map<String, Long> = emptyMap(),
    val profitEarnedByPartner: Map<String, Long> = emptyMap(),
    val monthlyOmzet: Long,
    val unpaidReceivables: Long,
    val costByCategory: List<CategoryBreakdown>,
    val costByMaterialKind: Map<MaterialKind, Long>,
)

data class EquipmentCapitalSummary(
    val target: Long,
    val refillBps: Int,
    val balance: Long,
    val deficit: Long,
    val borrowedFromOperating: Long,
    val totalEquipmentSpent: Long,
    val totalRefilledFromSales: Long,
    val totalManualTopUp: Long,
) {
    val isConfigured: Boolean get() = target > 0L
    val isRefillActive: Boolean get() = target > 0L && balance < target
    val progressFraction: Float
        get() = if (target <= 0L) 0f else (balance.toFloat() / target.toFloat()).coerceIn(0f, 1f)
}

data class Budget(
    val id: String,
    val bookId: String,
    val categoryId: String? = null,
    val monthlyLimit: Long,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class RecurringTransaction(
    val id: String,
    val bookId: String,
    val walletId: String,
    val categoryId: String? = null,
    val type: TxType = TxType.EXPENSE,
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
