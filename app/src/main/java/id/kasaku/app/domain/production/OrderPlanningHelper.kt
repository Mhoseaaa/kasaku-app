package id.kasaku.app.domain.production

import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import java.time.Instant
import java.time.LocalDate

data class CustomerSummary(
    val key: String,
    val displayName: String,
    val orderCount: Int,
    val totalSpent: Long,
    val unpaidCount: Int,
    val lastOrderAtMillis: Long,
)

data class ShoppingListItem(
    val materialId: String,
    val materialName: String,
    val unit: String,
    val neededQty: Double,
    val remainingQty: Double,
    val shortageQty: Double,
)

data class PreOrderPlanningSummary(
    val pendingOrderCount: Int,
    val dueNext7DaysCount: Int,
    val overdueCount: Int,
    val shoppingShortages: List<ShoppingListItem>,
)

object OrderPlanningHelper {

    fun summarizeCustomers(orders: List<Order>): List<CustomerSummary> {
        val active = orders.filter { it.deletedAt == null && it.buyer.isNotBlank() }
        if (active.isEmpty()) return emptyList()
        return active
            .groupBy { normalizeBuyerKey(it.buyer) }
            .map { (key, list) ->
                val latest = list.maxByOrNull { it.occurredAtMillis } ?: list.first()
                CustomerSummary(
                    key = key,
                    displayName = latest.buyer.trim(),
                    orderCount = list.size,
                    totalSpent = list.sumOf { it.totalAmount },
                    unpaidCount = list.count { !it.isPaid },
                    lastOrderAtMillis = latest.occurredAtMillis,
                )
            }
            .sortedWith(compareByDescending<CustomerSummary> { it.totalSpent }.thenByDescending { it.orderCount })
    }

    fun normalizeBuyerKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    fun computePreOrderPlanning(
        orders: List<Order>,
        variants: List<SaleVariant>,
        recipes: List<RecipeItem>,
        materials: List<Material>,
        stocks: List<MaterialStockStatus>,
        today: LocalDate = LocalDate.now(DefaultLedgerCalculator.JAKARTA_ZONE),
    ): PreOrderPlanningSummary {
        val pendingOrders = orders.filter { it.deletedAt == null && it.stage == OrderStage.ORDERED }
        if (pendingOrders.isEmpty()) {
            return PreOrderPlanningSummary(
                pendingOrderCount = 0,
                dueNext7DaysCount = 0,
                overdueCount = 0,
                shoppingShortages = emptyList(),
            )
        }

        val weekEnd = today.plusDays(7)
        var dueSoon = 0
        var overdue = 0
        for (ord in pendingOrders) {
            val dueMillis = ord.dueAtMillis ?: continue
            val dueDate = Instant.ofEpochMilli(dueMillis)
                .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
                .toLocalDate()
            when {
                dueDate.isBefore(today) -> overdue += 1
                !dueDate.isAfter(weekEnd) -> dueSoon += 1
            }
        }

        val variantsById = variants.filter { it.deletedAt == null }.associateBy { it.id }
        val activeRecipes = recipes.filter { it.deletedAt == null }
        val materialsById = materials.filter { it.deletedAt == null }.associateBy { it.id }
        val remainingByMatId = stocks.associate { it.material.id to it.remainingQty }

        val neededByMatId = linkedMapOf<String, Double>()
        for (ord in pendingOrders) {
            val variant = variantsById[ord.variantId] ?: continue
            val mult = ord.qty.toDouble() * variant.portionFactor
            if (mult <= 0.0) continue
            for (rec in activeRecipes) {
                if (rec.productId != variant.productId) continue
                if (rec.variantId != null && rec.variantId != variant.id) continue
                val mat = materialsById[rec.materialId] ?: continue
                if (mat.kind != MaterialKind.INGREDIENT && mat.kind != MaterialKind.PACKAGING) continue
                val factor = if (rec.variantId == variant.id) ord.qty.toDouble() else mult
                neededByMatId[mat.id] = (neededByMatId[mat.id] ?: 0.0) + (rec.qtyPerBasePortion * factor)
            }
        }

        val shortages = neededByMatId.entries.mapNotNull { (matId, needed) ->
            val mat = materialsById[matId] ?: return@mapNotNull null
            val remaining = remainingByMatId[matId] ?: 0.0
            val shortage = needed - remaining
            if (shortage > 0.0001) {
                ShoppingListItem(
                    materialId = matId,
                    materialName = mat.name,
                    unit = mat.baseUnit,
                    neededQty = needed,
                    remainingQty = remaining,
                    shortageQty = shortage,
                )
            } else {
                null
            }
        }.sortedByDescending { it.shortageQty }

        return PreOrderPlanningSummary(
            pendingOrderCount = pendingOrders.size,
            dueNext7DaysCount = dueSoon,
            overdueCount = overdue,
            shoppingShortages = shortages,
        )
    }
}
