package id.kasaku.app.domain.production

import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import kotlin.math.roundToLong

data class MaterialPriceInfo(
    val materialId: String,
    val effectiveUnitPrice: Double,
    val latestUnitPrice: Double,
    val previousUnitPrice: Double?,
    val highestUnitPrice: Double,
    val averageUnitPrice: Double,
    val sampleCount: Int,
    val lastPurchasedAtMillis: Long?,
    val changePercent: Double?,
    val isPriceHike: Boolean,
)

data class HppLineBreakdown(
    val recipeItemId: String,
    val materialId: String,
    val materialName: String,
    val materialKind: MaterialKind = MaterialKind.INGREDIENT,
    val unit: String,
    val effectiveQty: Double,
    val unitPrice: Double,
    val lineCost: Long,
    val isVariantSpecific: Boolean,
    val isMissingPrice: Boolean,
)

data class VariantHppResult(
    val variantId: String,
    val productId: String,
    val variantName: String,
    val sellingPrice: Long,
    val portionFactor: Double,
    val lines: List<HppLineBreakdown>,
    val totalHpp: Long,
    val grossMargin: Long,
    val marginPercent: Double,
    val missingPriceMaterials: List<String>,
)

data class MaterialStockStatus(
    val material: Material,
    val purchasedQty: Double,
    val consumedQty: Double,
    val remainingQty: Double,
    val lowStockThreshold: Double,
    val isLowStock: Boolean,
    val priceInfo: MaterialPriceInfo?,
    val adjustmentQty: Double = 0.0,
)

data class PriceHikeAlert(
    val material: Material,
    val previousUnitPrice: Double,
    val latestUnitPrice: Double,
    val changePercent: Double,
    val lastPurchasedAtMillis: Long?,
)

/**
 * Pure domain calculator for HPP (COGS), stock levels, and material price-hike detection.
 * Zero Android dependencies so unit tests run fast on the JVM.
 */
object HppAndStockCalculator {

    private data class ResolvedPurchaseSample(
        val occurredAtMillis: Long,
        val qty: Double,
        val price: Long,
        val unitPrice: Double,
    )

    fun resolveMaterialId(
        item: PurchaseItem,
        materials: List<Material>,
    ): String? {
        if (!item.materialId.isNullOrBlank() && materials.any { it.id == item.materialId && it.deletedAt == null }) {
            return item.materialId
        }
        val normalizedRaw = item.nameRaw.trim().lowercase()
        if (normalizedRaw.isEmpty()) return null
        return materials.firstOrNull { mat ->
            mat.deletedAt == null && (
                mat.name.trim().lowercase() == normalizedRaw ||
                    mat.aliases.any { alias -> alias.trim().lowercase() == normalizedRaw }
                )
        }?.id
    }

    fun computeMaterialUnitPrices(
        materials: List<Material>,
        purchaseItems: List<PurchaseItem>,
        transactions: List<Transaction>,
        policy: HppPricePolicy,
    ): Map<String, MaterialPriceInfo> {
        val activeMaterials = materials.filter { it.deletedAt == null }
        if (activeMaterials.isEmpty()) return emptyMap()

        val confirmedTxById = transactions
            .filter { it.deletedAt == null && it.status == TxStatus.CONFIRMED }
            .associateBy { it.id }

        val samplesByMaterial = mutableMapOf<String, MutableList<ResolvedPurchaseSample>>()

        for (item in purchaseItems) {
            if (item.deletedAt != null) continue
            if (item.contentQty <= 0.0 || item.price <= 0L) continue
            val tx = confirmedTxById[item.transactionId] ?: continue
            val materialId = resolveMaterialId(item, activeMaterials) ?: continue
            val unitPrice = item.price.toDouble() / item.contentQty
            samplesByMaterial.getOrPut(materialId) { mutableListOf() }.add(
                ResolvedPurchaseSample(
                    occurredAtMillis = tx.occurredAtMillis,
                    qty = item.contentQty,
                    price = item.price,
                    unitPrice = unitPrice,
                ),
            )
        }

        val result = mutableMapOf<String, MaterialPriceInfo>()
        for (material in activeMaterials) {
            val manual = material.manualHighestUnitPrice?.takeIf { it > 0.0 }
            val samples = samplesByMaterial[material.id]
                ?.sortedBy { it.occurredAtMillis }
                .orEmpty()
            if (samples.isEmpty()) {
                if (manual != null) {
                    result[material.id] = MaterialPriceInfo(
                        materialId = material.id,
                        effectiveUnitPrice = manual,
                        latestUnitPrice = manual,
                        previousUnitPrice = null,
                        highestUnitPrice = manual,
                        averageUnitPrice = manual,
                        sampleCount = 0,
                        lastPurchasedAtMillis = null,
                        changePercent = null,
                        isPriceHike = false,
                    )
                }
                continue
            }

            val latest = samples.last()
            val previous = if (samples.size >= 2) samples[samples.size - 2] else null
            val sampleMax = samples.maxOf { it.unitPrice }
            val saneManual = manual?.takeIf { sampleMax <= 0.0 || it <= sampleMax * 5.0 }
            val highest = maxOf(sampleMax, saneManual ?: 0.0)
            val totalQty = samples.sumOf { it.qty }
            val totalPrice = samples.sumOf { it.price }
            val average = if (totalQty > 0.0) totalPrice.toDouble() / totalQty else latest.unitPrice

            val effective = when (policy) {
                HppPricePolicy.LATEST -> latest.unitPrice
                HppPricePolicy.HIGHEST -> highest
                HppPricePolicy.AVERAGE -> average
            }

            val changePct = if (previous != null && previous.unitPrice > 0.0) {
                ((latest.unitPrice - previous.unitPrice) / previous.unitPrice) * 100.0
            } else {
                null
            }
            val isHike = changePct != null && changePct > 0.01

            result[material.id] = MaterialPriceInfo(
                materialId = material.id,
                effectiveUnitPrice = effective,
                latestUnitPrice = latest.unitPrice,
                previousUnitPrice = previous?.unitPrice,
                highestUnitPrice = highest,
                averageUnitPrice = average,
                sampleCount = samples.size,
                lastPurchasedAtMillis = latest.occurredAtMillis,
                changePercent = changePct,
                isPriceHike = isHike,
            )
        }

        return result
    }

    fun computeVariantHpp(
        variant: SaleVariant,
        recipeItems: List<RecipeItem>,
        materialsById: Map<String, Material>,
        priceByMaterial: Map<String, MaterialPriceInfo>,
    ): VariantHppResult {
        val relevant = recipeItems.filter { item ->
            item.deletedAt == null &&
                item.productId == variant.productId &&
                (item.variantId == null || item.variantId == variant.id)
        }

        val lines = mutableListOf<HppLineBreakdown>()
        val missingMaterials = mutableListOf<String>()

        for (item in relevant) {
            val mat = materialsById[item.materialId]?.takeIf { it.deletedAt == null } ?: continue
            val isVariantSpecific = item.variantId == variant.id
            val effectiveQty = if (isVariantSpecific) {
                item.qtyPerBasePortion
            } else {
                item.qtyPerBasePortion * variant.portionFactor
            }
            if (effectiveQty <= 0.0) continue

            val priceInfo = priceByMaterial[mat.id]
            val unitPrice = priceInfo?.effectiveUnitPrice ?: 0.0
            val isMissing = priceInfo == null
            if (isMissing) {
                missingMaterials += mat.name
            }
            val lineCost = (effectiveQty * unitPrice).roundToLong()

            lines += HppLineBreakdown(
                recipeItemId = item.id,
                materialId = mat.id,
                materialName = mat.name,
                materialKind = mat.kind,
                unit = item.unit.ifBlank { mat.baseUnit },
                effectiveQty = effectiveQty,
                unitPrice = unitPrice,
                lineCost = lineCost,
                isVariantSpecific = isVariantSpecific,
                isMissingPrice = isMissing,
            )
        }

        val totalHpp = lines.sumOf { it.lineCost }
        val grossMargin = variant.price - totalHpp
        val marginPercent = if (variant.price > 0L) {
            (grossMargin.toDouble() / variant.price.toDouble()) * 100.0
        } else {
            0.0
        }

        return VariantHppResult(
            variantId = variant.id,
            productId = variant.productId,
            variantName = variant.name,
            sellingPrice = variant.price,
            portionFactor = variant.portionFactor,
            lines = lines,
            totalHpp = totalHpp,
            grossMargin = grossMargin,
            marginPercent = marginPercent,
            missingPriceMaterials = missingMaterials.distinct(),
        )
    }

    fun computeMaterialStocks(
        materials: List<Material>,
        purchaseItems: List<PurchaseItem>,
        transactions: List<Transaction>,
        orders: List<Order>,
        variants: List<SaleVariant>,
        recipeItems: List<RecipeItem>,
        priceByMaterial: Map<String, MaterialPriceInfo>,
    ): List<MaterialStockStatus> {
        val activeMaterials = materials.filter { it.deletedAt == null }
        val confirmedTxIds = transactions
            .filter { it.deletedAt == null && it.status == TxStatus.CONFIRMED }
            .mapTo(mutableSetOf()) { it.id }

        val purchasedByMaterial = mutableMapOf<String, Double>()
        for (item in purchaseItems) {
            if (item.deletedAt != null || item.contentQty <= 0.0) continue
            if (item.transactionId !in confirmedTxIds) continue
            val matId = resolveMaterialId(item, activeMaterials) ?: continue
            purchasedByMaterial[matId] = (purchasedByMaterial[matId] ?: 0.0) + item.contentQty
        }

        val variantsById = variants.filter { it.deletedAt == null }.associateBy { it.id }
        val activeRecipes = recipeItems.filter { it.deletedAt == null }
        val consumedByMaterial = mutableMapOf<String, Double>()

        for (order in orders) {
            if (order.deletedAt != null || order.qty <= 0) continue
            // Newly ordered items do not consume stock yet; processing or payment does.
            if (order.stage == OrderStage.ORDERED) continue
            val variant = variantsById[order.variantId] ?: continue
            for (item in activeRecipes) {
                if (item.productId != variant.productId) continue
                val effectivePerOrder = when {
                    item.variantId == null -> item.qtyPerBasePortion * variant.portionFactor
                    item.variantId == variant.id -> item.qtyPerBasePortion
                    else -> continue
                }
                if (effectivePerOrder <= 0.0) continue
                val totalUsed = effectivePerOrder * order.qty.toDouble()
                consumedByMaterial[item.materialId] = (consumedByMaterial[item.materialId] ?: 0.0) + totalUsed
            }
        }

        return activeMaterials.map { material ->
            val purchased = purchasedByMaterial[material.id] ?: 0.0
            val consumed = consumedByMaterial[material.id] ?: 0.0
            val adjustment = material.stockAdjustment
            val remaining = purchased - consumed + adjustment
            val isPhysicalInventory = material.kind == MaterialKind.INGREDIENT || material.kind == MaterialKind.PACKAGING
            val isLow = isPhysicalInventory && material.lowStockThreshold > 0.0 && remaining <= material.lowStockThreshold
            MaterialStockStatus(
                material = material,
                purchasedQty = purchased,
                consumedQty = consumed,
                remainingQty = remaining,
                lowStockThreshold = material.lowStockThreshold,
                isLowStock = isLow,
                priceInfo = priceByMaterial[material.id],
                adjustmentQty = adjustment,
            )
        }
    }

    fun computePriceHikes(
        materials: List<Material>,
        priceByMaterial: Map<String, MaterialPriceInfo>,
    ): List<PriceHikeAlert> = materials
        .filter { it.deletedAt == null }
        .mapNotNull { mat ->
            val info = priceByMaterial[mat.id] ?: return@mapNotNull null
            val prev = info.previousUnitPrice ?: return@mapNotNull null
            val pct = info.changePercent ?: return@mapNotNull null
            if (!info.isPriceHike) return@mapNotNull null
            PriceHikeAlert(
                material = mat,
                previousUnitPrice = prev,
                latestUnitPrice = info.latestUnitPrice,
                changePercent = pct,
                lastPurchasedAtMillis = info.lastPurchasedAtMillis,
            )
        }
        .sortedByDescending { it.changePercent }

    /**
     * Computes how many units of a product variant can be produced from current remaining stock.
     * Returns `null` when the product has no active recipe items.
     */
    fun computeBuildableUnits(
        recipeItems: List<RecipeItem>,
        stocksByMaterialId: Map<String, MaterialStockStatus>,
        productId: String,
        portionFactor: Double,
        variantId: String? = null,
    ): Int? {
        if (portionFactor <= 0.0) return null
        val required = recipeItems.filter {
            it.deletedAt == null &&
                it.productId == productId &&
                (it.variantId == null || (variantId != null && it.variantId == variantId)) &&
                it.qtyPerBasePortion > 0.0
        }
        if (required.isEmpty()) return null
        var minUnits = Int.MAX_VALUE
        for (item in required) {
            val stock = stocksByMaterialId[item.materialId]
            val kind = stock?.material?.kind
            if (kind == MaterialKind.UTILITY || kind == MaterialKind.OTHER) continue
            val isVariantSpecific = variantId != null && item.variantId == variantId
            val needed = if (isVariantSpecific) item.qtyPerBasePortion else item.qtyPerBasePortion * portionFactor
            if (needed <= 0.0) continue
            val remaining = stock?.remainingQty ?: 0.0
            if (remaining <= 0.0) return 0
            val possible = kotlin.math.floor(remaining / needed).toInt()
            if (possible < minUnits) minUnits = possible
        }
        return if (minUnits == Int.MAX_VALUE) null else minUnits.coerceAtLeast(0)
    }

    /**
     * Returns names of physical materials (INGREDIENT/PACKAGING) whose remaining stock is
     * insufficient to build even 1 unit of the given product & portionFactor.
     */
    fun computeLimitingMaterials(
        recipeItems: List<RecipeItem>,
        stocksByMaterialId: Map<String, MaterialStockStatus>,
        productId: String,
        portionFactor: Double,
        limit: Int = 3,
        variantId: String? = null,
    ): List<String> {
        if (portionFactor <= 0.0) return emptyList()
        return recipeItems
            .filter {
                it.deletedAt == null &&
                    it.productId == productId &&
                    (it.variantId == null || (variantId != null && it.variantId == variantId)) &&
                    it.qtyPerBasePortion > 0.0
            }
            .mapNotNull { item ->
                val stock = stocksByMaterialId[item.materialId] ?: return@mapNotNull null
                val kind = stock.material.kind
                if (kind == MaterialKind.UTILITY || kind == MaterialKind.OTHER) return@mapNotNull null
                val isVariantSpecific = variantId != null && item.variantId == variantId
                val needed = if (isVariantSpecific) item.qtyPerBasePortion else item.qtyPerBasePortion * portionFactor
                if (needed <= 0.0) return@mapNotNull null
                if (stock.remainingQty < needed) stock.material.name else null
            }
            .distinct()
            .take(limit)
    }
}
