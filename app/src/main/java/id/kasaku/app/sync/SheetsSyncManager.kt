package id.kasaku.app.sync

import androidx.room.withTransaction
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.data.local.BookEntity
import id.kasaku.app.data.local.CategoryEntity
import id.kasaku.app.data.local.KasakuDatabase
import id.kasaku.app.data.local.MaterialEntity
import id.kasaku.app.data.local.OrderEntity
import id.kasaku.app.data.local.PartnerEntity
import id.kasaku.app.data.local.ProductEntity
import id.kasaku.app.data.local.PurchaseItemEntity
import id.kasaku.app.data.local.RecipeItemEntity
import id.kasaku.app.data.local.SaleVariantEntity
import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.local.TransactionEntity
import id.kasaku.app.data.local.WalletEntity
import id.kasaku.app.data.local.toDomain
import id.kasaku.app.data.local.toEntity
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.production.HppAndStockCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

private val syncJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

internal data class BusinessSyncFilterInput(
    val books: List<BookEntity>,
    val wallets: List<WalletEntity>,
    val partners: List<PartnerEntity>,
    val transactions: List<TransactionEntity>,
    val purchaseItems: List<PurchaseItemEntity>,
    val materials: List<MaterialEntity>,
    val products: List<ProductEntity>,
    val variants: List<SaleVariantEntity>,
    val orders: List<OrderEntity>,
    val recipeItems: List<RecipeItemEntity>,
    val categories: List<CategoryEntity> = emptyList(),
    val budgets: List<id.kasaku.app.data.local.BudgetEntity> = emptyList(),
    val recurringTransactions: List<id.kasaku.app.data.local.RecurringTransactionEntity> = emptyList(),
)

sealed interface SheetsSyncStatus {
    data class Idle(val lastSyncedAtMillis: Long = 0L) : SheetsSyncStatus
    data object Syncing : SheetsSyncStatus
    data object Offline : SheetsSyncStatus
    data class Error(val message: String) : SheetsSyncStatus
}

/**
 * Pure filter guaranteeing PERSONAL book records NEVER leave the device to the shared business Sheet.
 */
internal fun buildBusinessSyncRows(
    targetBookId: String,
    input: BusinessSyncFilterInput,
): List<SyncTableRow> {
    val targetBook = input.books.firstOrNull {
        it.id == targetBookId && it.kind == BookKind.BUSINESS.name
    } ?: return emptyList()

    val rows = mutableListOf<SyncTableRow>()
    rows += SyncTableRow("books", targetBook.id, targetBook.updatedAt, targetBook.deletedAt, syncJson.encodeToString(targetBook))

    val bizWallets = input.wallets.filter { it.bookId == targetBookId }
    bizWallets.forEach { rows += SyncTableRow("wallets", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    val bizPartners = input.partners.filter { it.bookId == targetBookId }
    bizPartners.forEach { rows += SyncTableRow("partners", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    val bizTransactions = input.transactions.filter { it.bookId == targetBookId }
    val bizTxIds = bizTransactions.mapTo(mutableSetOf()) { it.id }
    bizTransactions.forEach { rows += SyncTableRow("transactions", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.purchaseItems
        .filter { it.transactionId in bizTxIds }
        .forEach { rows += SyncTableRow("purchase_items", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.materials
        .filter { it.bookId == targetBookId }
        .forEach { rows += SyncTableRow("materials", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.products
        .filter { it.bookId == targetBookId }
        .forEach { rows += SyncTableRow("products", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.variants
        .filter { it.bookId == targetBookId }
        .forEach { rows += SyncTableRow("sale_variants", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.orders
        .filter { it.bookId == targetBookId }
        .forEach { rows += SyncTableRow("orders", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.recipeItems
        .filter { it.bookId == targetBookId }
        .forEach { rows += SyncTableRow("recipe_items", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.categories
        .filter { it.bookKind == BookKind.BUSINESS.name }
        .forEach { rows += SyncTableRow("categories", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.budgets
        .filter { it.bookId == targetBookId }
        .forEach { rows += SyncTableRow("budgets", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    input.recurringTransactions
        .filter { it.bookId == targetBookId }
        .forEach { rows += SyncTableRow("recurring_transactions", it.id, it.updatedAt, it.deletedAt, syncJson.encodeToString(it)) }

    return rows
}

internal fun legacyMaterialId(name: String): String =
    "legacy-mat-" + ThreeWaySyncMerger.sha256Hex(name.trim().lowercase()).take(12)

internal fun legacyOrderId(dto: LegacyOrderDto): String =
    "legacy-ord-" + ThreeWaySyncMerger.sha256Hex(
        if (dto.rowKey.isNotBlank()) {
            "${dto.rowKey.trim().lowercase()}|${dto.dateIso.trim()}|${dto.buyer.trim().lowercase()}"
        } else {
            "${dto.dateIso.trim()}|${dto.buyer.trim().lowercase()}|${dto.variantName.trim().lowercase()}|${dto.qty}|${dto.unitPrice}"
        },
    ).take(12)

internal fun inferKueLapisPortionFactor(variantName: String): Double {
    val low = variantName.trim().lowercase()
    return when {
        low.contains("tester") -> 0.0
        low.contains("20x20") || low.contains("full loyang") || low == "loyang utuh" -> 2.0
        low.contains("seperempat") || low.contains("1/4") || low.contains("10x10") -> 0.5
        low.contains("setengah") || low.contains("20x10") || low.contains("1/2") -> 1.0
        else -> 1.0
    }
}

internal fun legacyPurchaseTxId(dto: LegacyPurchaseDto): String =
    "legacy-tx-" + ThreeWaySyncMerger.sha256Hex(
        "${dto.dateIso.trim()}|${dto.materialName.trim().lowercase()}|${dto.qty}|${dto.unit.trim().lowercase()}|${dto.totalPrice}",
    ).take(12)

internal fun legacyRecipeId(productName: String, materialName: String, variantName: String?): String =
    "legacy-rec-" + ThreeWaySyncMerger.sha256Hex(
        "${productName.trim().lowercase()}|${materialName.trim().lowercase()}|${variantName.orEmpty().trim().lowercase()}",
    ).take(12)

internal fun isLegacyConsumableMaterial(name: String, kind: MaterialKind): Boolean {
    val low = name.trim().lowercase()
    if (low.length < 2) return false
    if (kind == MaterialKind.UTILITY) {
        return low.startsWith("listrik")
    }
    if (kind != MaterialKind.INGREDIENT && kind != MaterialKind.PACKAGING) return false
    val tools = listOf(
        "loyang", "spatula", "saringan", "mixer", "oven", "timbangan",
        "kuas", "parutan", "kompor", "gunting", "cetakan",
        "mangkuk", "baskom", "whisk", "solet", "scraper", "tatakan",
    )
    if (kind == MaterialKind.INGREDIENT && tools.any { low.contains(it) }) return false

    val packagingStart = listOf("box", "dus", "toples", "baking paper", "kertas", "plastik", "pita", "stiker", "paper", "mika", "pisau")
    if (packagingStart.any { low.startsWith(it) }) return true

    val noise = listOf(
        "orang-orang", "mama-mama", "tester", "setengah potong", "seperempat potong",
        "full (", "sbm", "gym", "balik modal", "untung", "margin", "laba", "omzet",
        "harga jual", "modal", "(1 toples)", "listrik & air",
    )
    if (noise.any { low.contains(it) }) return false
    return true
}

internal fun isDuplicateOfExistingOrder(
    dto: LegacyOrderDto,
    existingOrders: List<OrderEntity>,
    variantsById: Map<String, SaleVariantEntity>,
    dtoEpochDay: Long?,
): Boolean {
    val buyerKey = dto.buyer.trim().lowercase()
    val varKey = dto.variantName.trim().lowercase()
    return existingOrders.any { ord ->
        if (ord.deletedAt != null) return@any false
        if (ord.buyer.trim().lowercase() != buyerKey) return@any false
        if (ord.qty != dto.qty.coerceAtLeast(1)) return@any false
        if (ord.unitPrice != dto.unitPrice) return@any false
        val existingVarName = variantsById[ord.variantId]?.name?.trim()?.lowercase().orEmpty()
        if (varKey.isNotEmpty() && existingVarName.isNotEmpty() && existingVarName != varKey) return@any false
        if (dtoEpochDay != null) {
            val ordDay = Instant.ofEpochMilli(ord.occurredAtMillis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE).toLocalDate().toEpochDay()
            kotlin.math.abs(ordDay - dtoEpochDay) <= 1L
        } else {
            true
        }
    }
}

internal fun resolveBusinessCategoryId(
    kind: String,
    itemName: String,
    categories: List<CategoryEntity>,
): String? {
    val bizCats = categories.filter { it.deletedAt == null && it.bookKind == BookKind.BUSINESS.name }
    if (bizCats.isEmpty()) return null
    val key = LegacySheetParser.inferLegacyCategoryKey(kind, itemName)
    val matched = when (key) {
        "bahan" -> bizCats.firstOrNull { it.id == "cat-biz-bahan" || it.name.contains("bahan", ignoreCase = true) }
        "kemasan" -> bizCats.firstOrNull { it.id == "cat-biz-kemasan" || it.name.contains("kemasan", ignoreCase = true) }
        "peralatan" -> bizCats.firstOrNull {
            it.id == "cat-biz-peralatan" ||
                it.name.contains("peralatan", ignoreCase = true) ||
                it.name.contains("alat", ignoreCase = true)
        }
        else -> bizCats.firstOrNull { it.id == "cat-biz-lainnya" || it.name.contains("lainnya", ignoreCase = true) }
    }
    return matched?.id
        ?: bizCats.firstOrNull { it.id == "cat-biz-lainnya" }?.id
        ?: bizCats.first().id
}

internal fun mergeLegacyMaxPrice(existingPrice: Double?, importedPrice: Double): Double? {
    val cleanImported = importedPrice.takeIf { it > 0.0 }
    val cleanExisting = existingPrice?.takeIf { it > 0.0 }
    return when {
        cleanExisting == null -> cleanImported
        cleanImported == null -> cleanExisting
        else -> maxOf(cleanExisting, cleanImported)
    }
}

internal suspend fun normalizeDevBusinessCatalog(
    database: KasakuDatabase,
    bizBookId: String,
    now: Long,
) {
    val productDao = database.productDao()
    val variantDao = database.saleVariantDao()
    val orderDao = database.orderDao()
    val txDao = database.transactionDao()
    val materialDao = database.materialDao()
    val purchaseItemDao = database.purchaseItemDao()
    val recipeDao = database.recipeItemDao()

    val allProducts = productDao.getAllOnce().filter { it.bookId == bizBookId }
    // Soft-delete obsolete combined "Nastar & Kastengels" product if present
    allProducts
        .filter { it.deletedAt == null && it.name.contains("nastar", ignoreCase = true) && it.name.contains("kastengel", ignoreCase = true) }
        .forEach { productDao.upsert(it.copy(deletedAt = now, updatedAt = now)) }

    val activeProducts = productDao.getAllOnce().filter { it.deletedAt == null && it.bookId == bizBookId }.toMutableList()
    suspend fun ensureProd(idHint: String, name: String): ProductEntity {
        val found = activeProducts.firstOrNull { it.name.trim().equals(name, ignoreCase = true) }
        if (found != null) return found
        val revived = allProducts.firstOrNull { it.name.trim().equals(name, ignoreCase = true) }
            ?.copy(deletedAt = null, updatedAt = now)
            ?: ProductEntity(id = idHint, bookId = bizBookId, name = name, createdAt = now, updatedAt = now)
        productDao.upsert(revived)
        activeProducts += revived
        return revived
    }

    val lapisProd = ensureProd("prod-kue-lapis", "Produk Demo")
    val nastarProd = ensureProd("prod-nastar", "Nastar")
    val kastengelsProd = ensureProd("prod-kastengels", "Kastengels")
    val prodById = productDao.getAllOnce().filter { it.bookId == bizBookId }.associateBy { it.id }

    // Ensure canonical variants exist (preserving custom price and skipping no-op upserts so updatedAt stays stable)
    val allVariants = variantDao.getAllOnce().filter { it.bookId == bizBookId }
    suspend fun findOrCreateCanonicalVariant(
        idHint: String,
        productId: String,
        canonicalName: String,
        defaultPrice: Long,
        portionFactor: Double,
        legacyMatchers: (SaleVariantEntity) -> Boolean,
    ): SaleVariantEntity {
        val exactActive = allVariants.firstOrNull {
            it.deletedAt == null && it.name.trim().equals(canonicalName, ignoreCase = true)
        }
        val exactAny = exactActive ?: allVariants.firstOrNull {
            it.name.trim().equals(canonicalName, ignoreCase = true)
        }
        val matchedLegacy = exactAny ?: allVariants.firstOrNull { it.deletedAt == null && legacyMatchers(it) }
        if (matchedLegacy != null) {
            val chosenPrice = exactActive?.price?.takeIf { it > 0L }
                ?: matchedLegacy.price.takeIf { it > 0L }
                ?: defaultPrice
            val unchanged = matchedLegacy.productId == productId &&
                matchedLegacy.name == canonicalName &&
                matchedLegacy.price == chosenPrice &&
                matchedLegacy.portionFactor == portionFactor &&
                matchedLegacy.deletedAt == null
            if (unchanged) return matchedLegacy
            val target = matchedLegacy.copy(
                productId = productId,
                name = canonicalName,
                price = chosenPrice,
                portionFactor = portionFactor,
                deletedAt = null,
                updatedAt = now,
            )
            variantDao.upsert(target)
            return target
        }
        val created = SaleVariantEntity(
            id = idHint,
            bookId = bizBookId,
            productId = productId,
            name = canonicalName,
            price = defaultPrice,
            portionFactor = portionFactor,
            createdAt = now,
            updatedAt = now,
        )
        variantDao.upsert(created)
        return created
    }

    val vFullMama = findOrCreateCanonicalVariant(
        idHint = "var-lapis-utuh",
        productId = lapisProd.id,
        canonicalName = "Full Loyang - Mama (20x20x4)",
        defaultPrice = 250_000L,
        portionFactor = 2.0,
    ) {
        val low = it.name.trim().lowercase()
        low == "loyang utuh" ||
            low == "full loyang (20x20x4)" ||
            (low.contains("20x20") && low.contains("mama"))
    }

    val vFullTemen = findOrCreateCanonicalVariant(
        idHint = "var-lapis-full-temen",
        productId = lapisProd.id,
        canonicalName = "Full Loyang - Pelanggan Reguler (20x20x4)",
        defaultPrice = 300_000L,
        portionFactor = 2.0,
    ) {
        val low = it.name.trim().lowercase()
        low.contains("20x20") && (low.contains("temen") || low.contains("gym") || low.contains("sbm"))
    }

    val vMamaHalf = findOrCreateCanonicalVariant(
        idHint = "legacy-var-mama-half",
        productId = lapisProd.id,
        canonicalName = "Mama - Setengah Loyang (20x10x4)",
        defaultPrice = 125_000L,
        portionFactor = 1.0,
    ) { it.name.contains("mama-mama", ignoreCase = true) }

    val vTemenHalf = findOrCreateCanonicalVariant(
        idHint = "legacy-var-temen-half",
        productId = lapisProd.id,
        canonicalName = "Pelanggan Reguler - Setengah Loyang (20x10x4)",
        defaultPrice = 150_000L,
        portionFactor = 1.0,
    ) {
        val low = it.name.trim().lowercase()
        !low.contains("20x20") && !low.contains("full loyang") && (low.contains("gym") || low.contains("sbm"))
    }

    val vMamaQuarter = findOrCreateCanonicalVariant(
        idHint = "var-lapis-mama-seperempat",
        productId = lapisProd.id,
        canonicalName = "Mama - Seperempat Loyang (10x10x4)",
        defaultPrice = 65_000L,
        portionFactor = 0.5,
    ) {
        val low = it.name.trim().lowercase()
        !low.contains("temen") && !low.contains("gym") && !low.contains("sbm") &&
            (low.contains("seperempat") || low.contains("10x10"))
    }

    val vTemenQuarter = findOrCreateCanonicalVariant(
        idHint = "var-lapis-temen-seperempat",
        productId = lapisProd.id,
        canonicalName = "Pelanggan Reguler - Seperempat Loyang (10x10x4)",
        defaultPrice = 75_000L,
        portionFactor = 0.5,
    ) {
        val low = it.name.trim().lowercase()
        (low.contains("temen") || low.contains("gym") || low.contains("sbm")) &&
            (low.contains("seperempat") || low.contains("10x10"))
    }

    val vNastar = findOrCreateCanonicalVariant(
        idHint = "var-nastar-500",
        productId = nastarProd.id,
        canonicalName = "Nastar - Toples 500gr",
        defaultPrice = 120_000L,
        portionFactor = 1.0,
    ) {
        val pName = prodById[it.productId]?.name.orEmpty()
        (it.name.equals("Toples 500g", ignoreCase = true) || it.name.equals("Toples 500gr", ignoreCase = true)) &&
            pName.contains("nastar", ignoreCase = true)
    }

    val vKastengels = findOrCreateCanonicalVariant(
        idHint = "var-kastengels-500",
        productId = kastengelsProd.id,
        canonicalName = "Kastengels - Toples 500gr",
        defaultPrice = 135_000L,
        portionFactor = 1.0,
    ) {
        val pName = prodById[it.productId]?.name.orEmpty()
        (it.name.equals("Toples 500g", ignoreCase = true) || it.name.equals("Toples 500gr", ignoreCase = true)) &&
            pName.contains("kastengel", ignoreCase = true)
    }

    val canonicalIds = setOf(
        vFullMama.id,
        vFullTemen.id,
        vMamaHalf.id,
        vTemenHalf.id,
        vMamaQuarter.id,
        vTemenQuarter.id,
        vNastar.id,
        vKastengels.id,
    )
    val refreshedVariants = variantDao.getAllOnce().filter { it.bookId == bizBookId }
    val remapVariantId = mutableMapOf<String, String?>() // null value = tester (delete order)

    for (v in refreshedVariants) {
        if (v.id in canonicalIds) continue
        val low = v.name.trim().lowercase()
        val pName = prodById[v.productId]?.name.orEmpty().lowercase()
        val isFull = low == "loyang utuh" || low.contains("20x20") || low.contains("full loyang")
        val isQuarter = low.contains("setengah potong") || low.contains("(1/2)") || low.contains("seperempat") || low.contains("10x10")
        val isTemen = low.contains("gym") || low.contains("sbm") || low.contains("temen michael")
        val mappedTo: String? = when {
            low.contains("tester") -> null
            isFull && isTemen -> vFullTemen.id
            isFull -> vFullMama.id
            isQuarter && isTemen -> vTemenQuarter.id
            isQuarter -> vMamaQuarter.id
            low.contains("mama-mama") || low == "setengah loyang" || (low.contains("mama") && low.contains("20x10")) -> vMamaHalf.id
            isTemen -> vTemenHalf.id
            (low == "toples 500g" || low == "toples 500gr") && pName.contains("nastar") -> vNastar.id
            (low == "toples 500g" || low == "toples 500gr") && pName.contains("kastengel") -> vKastengels.id
            else -> v.id // keep user-created custom variants untouched!
        }
        if (mappedTo != v.id) {
            remapVariantId[v.id] = mappedTo
            if (v.deletedAt == null) {
                variantDao.upsert(v.copy(deletedAt = now, updatedAt = now))
            }
        }
    }

    // Remap historical orders & upgrade legacy unpaid orders to PROCESSED so stock matches 42 half-loyangs
    val allOrders = orderDao.getAllOnce().filter { it.bookId == bizBookId && it.deletedAt == null }
    for (ord in allOrders) {
        if (remapVariantId.containsKey(ord.variantId)) {
            val targetVarId = remapVariantId[ord.variantId]
            if (targetVarId == null) {
                orderDao.softDelete(ord.id, now)
                ord.paidTransactionId?.let { txDao.softDelete(it, now) }
                continue
            }
            val nextStage = when {
                ord.isPaid -> OrderStage.PAID.name
                ord.id.startsWith("legacy-ord-") && ord.stage == OrderStage.ORDERED.name -> OrderStage.PROCESSED.name
                else -> ord.stage
            }
            orderDao.upsert(ord.copy(variantId = targetVarId, stage = nextStage, updatedAt = now))
        } else if (ord.id.startsWith("legacy-ord-") && !ord.isPaid && ord.stage == OrderStage.ORDERED.name) {
            orderDao.upsert(ord.copy(stage = OrderStage.PROCESSED.name, updatedAt = now))
        }
    }

    // Normalize materials: merge "Box 20x20 Natal" -> "Box 20x20", prune duplicate legacy reference rows, set Wijsman -350g adjustment
    val mats = materialDao.getAllOnce().filter { it.bookId == bizBookId }.toMutableList()
    var box20 = mats.firstOrNull { it.deletedAt == null && it.name.trim().equals("Box 20x20", ignoreCase = true) }
    val box20Natal = mats.firstOrNull { it.name.trim().equals("Box 20x20 Natal", ignoreCase = true) }
    if (box20Natal != null) {
        if (box20 == null) {
            val renamed = box20Natal.copy(name = "Box 20x20", kind = MaterialKind.PACKAGING.name, deletedAt = null, updatedAt = now)
            materialDao.upsert(renamed)
            box20 = renamed
        } else if (box20Natal.id != box20.id) {
            purchaseItemDao.getAllOnce()
                .filter { it.materialId == box20Natal.id }
                .forEach { purchaseItemDao.upsert(it.copy(materialId = box20!!.id, nameRaw = "Box 20x20", updatedAt = now)) }
            if (box20Natal.deletedAt == null) {
                materialDao.upsert(box20Natal.copy(deletedAt = now, updatedAt = now))
            }
        }
    }

    val obsoleteMaterialNames = setOf(
        "tepung terigu (acuan: kunci biru)",
        "gula halus (acuan: gula pasir)",
        "susu full cream (dancow)",
        "baking paper + stiker",
        "kuning telur (adonan + olesan)",
        "nastar (1 toples)",
        "kastengels (1 toples)",
    )
    for (m in materialDao.getAllOnce().filter { it.bookId == bizBookId && it.deletedAt == null }) {
        val low = m.name.trim().lowercase()
        if (low in obsoleteMaterialNames) {
            materialDao.upsert(m.copy(deletedAt = now, updatedAt = now))
            continue
        }
    }

    // Ensure reference materials & prices for Produk Demo / Nastar / Kastengels exist cleanly
    val matByLower = materialDao.getAllOnce()
        .filter { it.bookId == bizBookId }
        .sortedBy { it.deletedAt != null }
        .distinctBy { it.name.trim().lowercase() }
        .associateBy { it.name.trim().lowercase() }
        .toMutableMap()

    suspend fun ensureMat(name: String, kind: MaterialKind, unit: String, defaultPrice: Double? = null): MaterialEntity {
        val key = name.trim().lowercase()
        val existing = matByLower[key]
        if (existing != null) {
            val nextPrice = existing.manualHighestUnitPrice?.takeIf { it > 0.0 } ?: defaultPrice
            val nextKind = if (existing.id.startsWith("legacy-mat-")) kind.name else existing.kind
            if (existing.deletedAt != null || nextPrice != existing.manualHighestUnitPrice || nextKind != existing.kind) {
                val updated = existing.copy(
                    kind = nextKind,
                    manualHighestUnitPrice = nextPrice,
                    deletedAt = null,
                    updatedAt = now,
                )
                materialDao.upsert(updated)
                matByLower[key] = updated
                return updated
            }
            return existing
        }
        val created = MaterialEntity(
            id = legacyMaterialId(name),
            bookId = bizBookId,
            name = name,
            kind = kind.name,
            baseUnit = unit,
            manualHighestUnitPrice = defaultPrice,
            createdAt = now,
            updatedAt = now,
        )
        materialDao.upsert(created)
        matByLower[key] = created
        return created
    }

    // Upgrade Produk Demo packaging & utility recipes if legacy Produk Demo ingredients exist
    val currentRecipes = recipeDao.getAllOnce().filter { it.bookId == bizBookId }
    val existingRecipesById = currentRecipes.associateBy { it.id }
    suspend fun upsertRecipeIfChanged(candidate: RecipeItemEntity) {
        val prev = existingRecipesById[candidate.id]
        if (prev != null &&
            prev.bookId == candidate.bookId &&
            prev.productId == candidate.productId &&
            prev.variantId == candidate.variantId &&
            prev.materialId == candidate.materialId &&
            kotlin.math.abs(prev.qtyPerBasePortion - candidate.qtyPerBasePortion) < 1e-6 &&
            prev.unit == candidate.unit &&
            prev.deletedAt == null
        ) {
            return
        }
        recipeDao.upsert(
            candidate.copy(
                note = prev?.note ?: candidate.note,
                createdAt = prev?.createdAt ?: candidate.createdAt,
            ),
        )
    }

    val hasLapisIngredients = currentRecipes.any { it.deletedAt == null && it.productId == lapisProd.id }
    if (hasLapisIngredients) {
        val mBox20x20 = ensureMat("Box 20x20", MaterialKind.PACKAGING, "pcs", 9_000.0)
        val mBox20x10 = ensureMat("Box 20x10", MaterialKind.PACKAGING, "pcs", 1_750.0)
        val mBox10x10 = ensureMat("Box 10x10", MaterialKind.PACKAGING, "pcs", 940.0)
        val mPlastik = ensureMat("Plastik", MaterialKind.PACKAGING, "pcs", 420.0)
        val mPisau = ensureMat("Pisau", MaterialKind.PACKAGING, "pcs", 220.0)
        val mStiker = ensureMat("Stiker", MaterialKind.PACKAGING, "pcs", 600.0)
        val mBakingPaper = ensureMat("Baking Paper", MaterialKind.PACKAGING, "pcs", 1_900.0)
        val mListrik = ensureMat("Listrik & Air", MaterialKind.UTILITY, "panggang", 10_000.0)

        val managedLapisMatIds = setOf(
            mBox20x20.id, mBox20x10.id, mBox10x10.id, mPlastik.id, mPisau.id, mStiker.id, mBakingPaper.id, mListrik.id,
            matByLower["mika tabung"]?.id, matByLower["kertas"]?.id, matByLower["box 20x20 natal"]?.id,
        ).filterNotNull().toSet()

        val desiredLapisRecipes = mutableMapOf<String, RecipeItemEntity>()
        fun putLapisRec(mat: MaterialEntity, qty: Double, variant: SaleVariantEntity?) {
            val id = legacyRecipeId("Produk Demo", mat.name, variant?.name)
            desiredLapisRecipes[id] = RecipeItemEntity(
                id = id,
                bookId = bizBookId,
                productId = lapisProd.id,
                variantId = variant?.id,
                materialId = mat.id,
                qtyPerBasePortion = qty,
                unit = mat.baseUnit,
                createdAt = now,
                updatedAt = now,
            )
        }

        putLapisRec(mBakingPaper, 0.25, null)
        putLapisRec(mListrik, 0.5, null)
        putLapisRec(mBox20x20, 1.0, vFullMama)
        putLapisRec(mBox20x20, 1.0, vFullTemen)
        putLapisRec(mBox20x10, 1.0, vMamaHalf)
        putLapisRec(mBox20x10, 1.0, vTemenHalf)
        putLapisRec(mBox10x10, 1.0, vMamaQuarter)
        putLapisRec(mBox10x10, 1.0, vTemenQuarter)
        for (v in listOf(vFullMama, vFullTemen, vMamaHalf, vTemenHalf, vMamaQuarter, vTemenQuarter)) {
            putLapisRec(mPlastik, 1.0, v)
            putLapisRec(mPisau, 1.0, v)
            putLapisRec(mStiker, 1.0, v)
        }

        currentRecipes
            .filter { it.deletedAt == null && it.productId == lapisProd.id && it.materialId in managedLapisMatIds && it.id !in desiredLapisRecipes }
            .forEach { recipeDao.softDelete(it.id, now) }
        desiredLapisRecipes.values.forEach { upsertRecipeIfChanged(it) }
    }

    // Upgrade Nastar & Kastengels per-toples recipes (divided by 2.125 and 1.95 yield with reference prices)
    val hasNastarOrKastengels = currentRecipes.any {
        it.deletedAt == null && (it.productId == nastarProd.id || it.productId == kastengelsProd.id)
    }
    if (hasNastarOrKastengels) {
        val mKunciBiru = ensureMat("Tepung Kunci Biru", MaterialKind.INGREDIENT, "gr", 13.0)
        val mBlueband = ensureMat("Blueband", MaterialKind.INGREDIENT, "gr", 65.75)
        val mWijsman = ensureMat("Wijsman", MaterialKind.INGREDIENT, "gr", 351.82)
        val mGula = ensureMat("Gula Pasir", MaterialKind.INGREDIENT, "gr", 19.0)
        val mTelur = ensureMat("Telur", MaterialKind.INGREDIENT, "gr", 27.5)
        val mMaizena = ensureMat("Tepung Maizena", MaterialKind.INGREDIENT, "gr", 60.68)
        val mDancow = ensureMat("Dancow", MaterialKind.INGREDIENT, "pcs", 3_790.0)
        val mVanili = ensureMat("Vanili", MaterialKind.INGREDIENT, "gr", 430.55)
        val mSelaiNanas = ensureMat("Selai Nanas (Pelengkap)", MaterialKind.INGREDIENT, "gr", 95.0)
        val mEdamer = ensureMat("Keju Tua / Edamer", MaterialKind.INGREDIENT, "gr", 380.0)
        val mProcheese = ensureMat("Keju Kraft / Procheese (Taburan)", MaterialKind.INGREDIENT, "gr", 89.38)
        val mBakingPaper = ensureMat("Baking Paper", MaterialKind.PACKAGING, "pcs", 1_900.0)
        val mStiker = ensureMat("Stiker", MaterialKind.PACKAGING, "pcs", 600.0)
        val mToplesNastar = ensureMat("Toples Nastar", MaterialKind.PACKAGING, "pcs", 4_469.18)
        val mToplesKastengels = ensureMat("Toples Kastengels", MaterialKind.PACKAGING, "pcs", 4_469.23)
        val mListrik = ensureMat("Listrik & Air", MaterialKind.UTILITY, "panggang", 10_000.0)

        fun r4(v: Double): Double = (v * 10_000.0).roundToLong() / 10_000.0

        val desiredNk = mutableMapOf<String, RecipeItemEntity>()
        fun putNk(prod: ProductEntity, mat: MaterialEntity, qty: Double) {
            val id = legacyRecipeId(prod.name, mat.name, null)
            desiredNk[id] = RecipeItemEntity(
                id = id,
                bookId = bizBookId,
                productId = prod.id,
                variantId = null,
                materialId = mat.id,
                qtyPerBasePortion = r4(qty),
                unit = mat.baseUnit,
                createdAt = now,
                updatedAt = now,
            )
        }

        val yN = 2.125
        putNk(nastarProd, mKunciBiru, 325.0 / yN)
        putNk(nastarProd, mBlueband, 200.0 / yN)
        putNk(nastarProd, mWijsman, 50.0 / yN)
        putNk(nastarProd, mGula, 75.0 / yN)
        putNk(nastarProd, mTelur, 150.0 / yN)
        putNk(nastarProd, mMaizena, 25.0 / yN)
        val dancowIsPcs = mDancow.baseUnit.equals("pcs", ignoreCase = true)
        putNk(nastarProd, mDancow, (if (dancowIsPcs) 1.0 else 25.0) / yN)
        putNk(nastarProd, mVanili, 5.0 / yN)
        putNk(nastarProd, mSelaiNanas, 200.0 / yN)
        putNk(nastarProd, mBakingPaper, 1.0 / yN)
        putNk(nastarProd, mStiker, 1.0 / yN)
        putNk(nastarProd, mToplesNastar, 2.125 / yN)
        putNk(nastarProd, mListrik, 0.5 / yN)

        val yK = 1.95
        putNk(kastengelsProd, mKunciBiru, 300.0 / yK)
        putNk(kastengelsProd, mBlueband, 200.0 / yK)
        putNk(kastengelsProd, mWijsman, 50.0 / yK)
        putNk(kastengelsProd, mEdamer, 100.0 / yK)
        putNk(kastengelsProd, mMaizena, 50.0 / yK)
        putNk(kastengelsProd, mDancow, (if (dancowIsPcs) 2.0 else 50.0) / yK)
        putNk(kastengelsProd, mTelur, 200.0 / yK)
        putNk(kastengelsProd, mProcheese, 50.0 / yK)
        putNk(kastengelsProd, mBakingPaper, 1.0 / yK)
        putNk(kastengelsProd, mStiker, 1.0 / yK)
        putNk(kastengelsProd, mToplesKastengels, 1.95 / yK)
        putNk(kastengelsProd, mListrik, 0.5 / yK)

        currentRecipes
            .filter {
                it.deletedAt == null &&
                    (it.productId == nastarProd.id || it.productId == kastengelsProd.id) &&
                    it.id.startsWith("legacy-rec-") &&
                    it.id !in desiredNk
            }
            .forEach { recipeDao.softDelete(it.id, now) }
        desiredNk.values.forEach { upsertRecipeIfChanged(it) }
    }
}

@Singleton
class SheetsSyncManager @Inject constructor(
    private val database: KasakuDatabase,
    private val ledgerCalculator: LedgerCalculator,
    private val appPreferenceStore: AppPreferenceStore,
    private val okHttpClient: OkHttpClient,
) {

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale("id", "ID"))
    private val syncMutex = Mutex()
    private val _syncStatus = MutableStateFlow<SheetsSyncStatus>(SheetsSyncStatus.Idle())
    val syncStatus: StateFlow<SheetsSyncStatus> = _syncStatus.asStateFlow()

    suspend fun hasUnsyncedBusinessChanges(): Boolean = withContext(Dispatchers.IO) {
        val snapshot = readFilterInput()
        val bizBook = snapshot.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS.name }
            ?: return@withContext false
        val localRows = buildBusinessSyncRows(bizBook.id, snapshot)
        val baseHashes = database.syncStateDao().getAllOnce()
            .associate { (it.tableName to it.rowId) to it.baseHash }
        if (localRows.size != baseHashes.size) return@withContext true
        localRows.any { row ->
            baseHashes[row.tableName to row.rowId] != ThreeWaySyncMerger.canonicalHash(row)
        }
    }

    suspend fun trySyncBusinessBookIfIdle(targetBookId: String? = null): SheetsSyncResult? {
        if (!syncMutex.tryLock()) return null
        return try {
            syncBusinessBookInternal(targetBookId)
        } finally {
            syncMutex.unlock()
        }
    }

    suspend fun importFromLegacySheet(targetBookId: String? = null): LegacyImportResult = withContext(Dispatchers.IO) {
        val bridgeUrl = appPreferenceStore.sheetsBridgeUrl.first().trim()
        if (bridgeUrl.isBlank() || (!bridgeUrl.startsWith("https://") && !bridgeUrl.startsWith("http://"))) {
            return@withContext LegacyImportResult.Error("URL Web App Apps Script belum diisi atau tidak valid.")
        }
        val secret = appPreferenceStore.sheetsBridgeSecret.first().trim()
        val legacyUrl = appPreferenceStore.legacySheetUrl.first().trim()

        try {
            val snapshot = readFilterInput()
            val bizBook = if (targetBookId != null) {
                snapshot.books.firstOrNull { it.id == targetBookId && it.deletedAt == null && it.kind == BookKind.BUSINESS.name }
            } else {
                snapshot.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS.name }
            } ?: return@withContext LegacyImportResult.Error("Buku Usaha tidak ditemukan. Buat buku Usaha terlebih dahulu.")

            val req = SheetsSyncRequest(
                protocolVersion = 4,
                mode = "read_raw_tabs",
                secretToken = secret,
                legacySheetUrl = legacyUrl,
                bookId = bizBook.id,
                bookName = bizBook.name,
                exportedAtMillis = System.currentTimeMillis(),
            )
            val resp = postToBridge(bridgeUrl, req)
            if (!resp.ok) {
                return@withContext LegacyImportResult.Error(resp.error ?: "Gagal membaca tab Spreadsheet lama.")
            }
            if (resp.rawTabs.isEmpty() && resp.availableTabs.isEmpty()) {
                return@withContext LegacyImportResult.Error(
                    "Apps Script masih versi lama. Salin & Deploy Code.gs permanen dari menu Setelan (1x saja untuk selamanya).",
                )
            }
            val parsed = LegacySheetParser.parseAllLegacy(resp.rawTabs)

            val now = System.currentTimeMillis()
            var materialsImported = 0
            var purchasesImported = 0
            var ordersImported = 0
            var recipesImported = 0

            database.withTransaction {
                // Ensure business book defaults to HIGHEST price policy on legacy import
                database.bookDao().upsert(
                    bizBook.copy(hppPricePolicy = HppPricePolicy.HIGHEST.name, updatedAt = now),
                )

                val existingMaterials = database.materialDao().getAllOnce()
                    .filter { it.bookId == bizBook.id }
                val matByLowerName = existingMaterials.associateBy { it.name.trim().lowercase() }.toMutableMap()
                val importedMaterialIds = mutableSetOf<String>()
                val importedRecipeIds = mutableSetOf<String>()

                for (dto in parsed.materials) {
                    val cleanName = dto.name.trim()
                    if (cleanName.isBlank()) continue
                    val kind = runCatching { MaterialKind.valueOf(dto.kind) }.getOrDefault(MaterialKind.INGREDIENT)
                    if (!isLegacyConsumableMaterial(cleanName, kind)) continue
                    val key = cleanName.lowercase()
                    val existing = matByLowerName[key]
                    // Authoritative overwrite from clean legacy sheet (never retain old 1000x corrupted prices!)
                    val resolvedPrice = dto.highestUnitPrice.takeIf { it > 0.0 } ?: existing?.manualHighestUnitPrice
                    val resolvedAdj = if (dto.stockAdjustment != 0.0) dto.stockAdjustment else (existing?.stockAdjustment ?: 0.0)
                    val entity = if (existing != null) {
                        existing.copy(
                            kind = kind.name,
                            manualHighestUnitPrice = resolvedPrice,
                            stockAdjustment = resolvedAdj,
                            deletedAt = null,
                            updatedAt = now,
                        )
                    } else {
                        MaterialEntity(
                            id = legacyMaterialId(cleanName),
                            bookId = bizBook.id,
                            name = cleanName,
                            kind = kind.name,
                            baseUnit = dto.unit.trim().ifEmpty { "pcs" },
                            aliasesJson = "[]",
                            lowStockThreshold = 0.0,
                            manualHighestUnitPrice = resolvedPrice,
                            stockAdjustment = resolvedAdj,
                            createdAt = now,
                            updatedAt = now,
                        )
                    }
                    database.materialDao().upsert(entity)
                    matByLowerName[key] = entity
                    importedMaterialIds += entity.id
                    materialsImported += 1
                }

                // Ensure business categories exist for auto-categorizing imported legacy purchases
                var businessCategories = database.categoryDao().getAllOnce()
                    .filter { it.deletedAt == null && it.bookKind == BookKind.BUSINESS.name }
                if (businessCategories.isEmpty()) {
                    val defaults = SeedData.defaultBusinessCategories(now).map { it.toEntity() }
                    database.categoryDao().upsertAll(defaults)
                    businessCategories = defaults
                }

                // Import historical purchases (isHistorical = true so Stock & Price History populate
                // WITHOUT altering the Dec 18 ATM opening balance!)
                val importedTxIds = mutableSetOf<String>()
                if (parsed.purchases.isNotEmpty()) {
                    val bizWallet = snapshot.wallets.firstOrNull {
                        it.bookId == bizBook.id && it.deletedAt == null
                    }
                    if (bizWallet != null) {
                        for ((idx, dto) in parsed.purchases.withIndex()) {
                            val cleanName = dto.materialName.trim()
                            if (cleanName.isBlank() || dto.totalPrice <= 0L) continue
                            val txId = "legacy-tx-" + ThreeWaySyncMerger.sha256Hex(
                                "p-$idx|${dto.dateIso.trim()}|${cleanName.lowercase()}|${dto.totalPrice}",
                            ).take(12)
                            val mat = matByLowerName[cleanName.lowercase()]
                            val occurredMillis = parseLegacyDateToMillis(dto.dateIso, now)
                            val categoryId = resolveBusinessCategoryId(dto.kind, cleanName, businessCategories)
                            database.transactionDao().upsert(
                                TransactionEntity(
                                    id = txId,
                                    type = "EXPENSE",
                                    status = "CONFIRMED",
                                    source = "IMPORT",
                                    walletId = bizWallet.id,
                                    bookId = bizBook.id,
                                    categoryId = categoryId,
                                    amount = dto.totalPrice,
                                    occurredAtMillis = occurredMillis,
                                    merchant = dto.note.ifBlank { "Impor Spreadsheet Lama" },
                                    note = cleanName,
                                    capitalEffect = "NONE",
                                    isHistorical = true,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                            database.purchaseItemDao().upsert(
                                PurchaseItemEntity(
                                    id = txId.replace("legacy-tx-", "legacy-pi-"),
                                    transactionId = txId,
                                    materialId = mat?.id,
                                    nameRaw = cleanName,
                                    qtyLabel = "${dto.qty} ${dto.unit}",
                                    contentQty = dto.qty.coerceAtLeast(0.001),
                                    contentUnit = dto.unit.trim().ifEmpty { "pcs" },
                                    price = dto.totalPrice,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                            importedTxIds += txId
                            purchasesImported += 1
                        }
                    }
                }
                // Prune stale buggy legacy-tx-* rows from older imports
                if (importedTxIds.isNotEmpty()) {
                    database.transactionDao().getAllOnce()
                        .filter { it.bookId == bizBook.id && it.deletedAt == null && it.id.startsWith("legacy-tx-") && it.id !in importedTxIds }
                        .forEach { stale ->
                            database.transactionDao().softDelete(stale.id, now)
                            database.purchaseItemDao().softDeleteByTransactionId(stale.id, now)
                        }
                }

                val productByLower = database.productDao().getAllOnce()
                    .filter { it.bookId == bizBook.id && it.deletedAt == null }
                    .associateBy { it.name.trim().lowercase() }
                    .toMutableMap()

                val variantByLower = database.saleVariantDao().getAllOnce()
                    .filter { it.bookId == bizBook.id }
                    .sortedBy { it.deletedAt != null }
                    .distinctBy { it.name.trim().lowercase() }
                    .associateBy { it.name.trim().lowercase() }
                    .toMutableMap()

                suspend fun ensureProduct(prodName: String): ProductEntity {
                    val key = prodName.trim().lowercase()
                    return productByLower[key] ?: ProductEntity(
                        id = "legacy-prod-" + ThreeWaySyncMerger.sha256Hex(key).take(12),
                        bookId = bizBook.id,
                        name = prodName.trim(),
                        createdAt = now,
                        updatedAt = now,
                    ).also {
                        database.productDao().upsert(it)
                        productByLower[key] = it
                    }
                }

                suspend fun ensureVariant(
                    product: ProductEntity,
                    varName: String,
                    defaultPrice: Long,
                    portionFactor: Double,
                    preserveExistingPrice: Boolean = true,
                ): SaleVariantEntity {
                    val varKey = varName.trim().lowercase()
                    val existingVar = variantByLower[varKey]
                    return if (existingVar != null) {
                        val nextPrice = if (preserveExistingPrice && existingVar.price > 0L) existingVar.price else defaultPrice
                        existingVar.copy(
                            productId = product.id,
                            name = varName.trim(),
                            portionFactor = portionFactor,
                            price = nextPrice,
                            deletedAt = null,
                            updatedAt = now,
                        ).also {
                            database.saleVariantDao().upsert(it)
                            variantByLower[varKey] = it
                        }
                    } else {
                        SaleVariantEntity(
                            id = "legacy-var-" + ThreeWaySyncMerger.sha256Hex(varKey).take(12),
                            bookId = bizBook.id,
                            productId = product.id,
                            name = varName.trim(),
                            price = defaultPrice,
                            portionFactor = portionFactor,
                            createdAt = now,
                            updatedAt = now,
                        ).also {
                            database.saleVariantDao().upsert(it)
                            variantByLower[varKey] = it
                        }
                    }
                }

                val lapisProduct = ensureProduct("Produk Demo")
                ensureVariant(lapisProduct, "Full Loyang - Mama (20x20x4)", 250_000L, 2.0)
                ensureVariant(lapisProduct, "Full Loyang - Pelanggan Reguler (20x20x4)", 300_000L, 2.0)
                ensureVariant(lapisProduct, "Mama - Setengah Loyang (20x10x4)", 125_000L, 1.0)
                ensureVariant(lapisProduct, "Pelanggan Reguler - Setengah Loyang (20x10x4)", 150_000L, 1.0)
                ensureVariant(lapisProduct, "Mama - Seperempat Loyang (10x10x4)", 65_000L, 0.5)

                val importedOrderIds = mutableSetOf<String>()
                val importedIncomeTxIds = mutableSetOf<String>()
                if (parsed.orders.isNotEmpty()) {
                    val bizWallet = snapshot.wallets.firstOrNull {
                        it.bookId == bizBook.id && it.deletedAt == null
                    }
                    val penjualanCatId = businessCategories.firstOrNull {
                        it.id == "cat-biz-penjualan" || it.name.contains("penjualan", ignoreCase = true)
                    }?.id ?: businessCategories.firstOrNull()?.id

                    for (dto in parsed.orders) {
                        val buyer = dto.buyer.trim()
                        val varName = LegacySheetParser.normalizeLegacyVariantName(dto.variantName) ?: continue
                        if (buyer.isBlank() || dto.unitPrice <= 0L) continue
                        val portionFactor = inferKueLapisPortionFactor(varName)
                        val variant = ensureVariant(
                            product = lapisProduct,
                            varName = varName,
                            defaultPrice = dto.unitPrice,
                            portionFactor = portionFactor,
                            preserveExistingPrice = true,
                        )

                        val occurredMillis = parseLegacyDateToMillis(dto.dateIso, now)
                        val orderId = legacyOrderId(dto)
                        val cleanQty = dto.qty.coerceAtLeast(1)
                        val totalAmount = cleanQty.toLong() * dto.unitPrice
                        val incTxId = if (dto.isPaid && bizWallet != null) {
                            orderId.replace("legacy-ord-", "legacy-inc-")
                        } else {
                            null
                        }
                        if (incTxId != null && bizWallet != null) {
                            database.transactionDao().upsert(
                                TransactionEntity(
                                    id = incTxId,
                                    type = "INCOME",
                                    status = "CONFIRMED",
                                    source = "IMPORT",
                                    walletId = bizWallet.id,
                                    bookId = bizBook.id,
                                    categoryId = penjualanCatId,
                                    amount = totalAmount,
                                    occurredAtMillis = occurredMillis,
                                    merchant = buyer,
                                    note = varName,
                                    orderId = orderId,
                                    capitalEffect = "NONE",
                                    isHistorical = true,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                            importedIncomeTxIds += incTxId
                        }
                        database.orderDao().upsert(
                            OrderEntity(
                                id = orderId,
                                bookId = bizBook.id,
                                occurredAtMillis = occurredMillis,
                                buyer = buyer,
                                variantId = variant.id,
                                qty = cleanQty,
                                unitPrice = dto.unitPrice,
                                isPaid = dto.isPaid,
                                paidTransactionId = incTxId,
                                note = dto.note,
                                createdAt = now,
                                updatedAt = now,
                                stage = if (dto.isPaid) OrderStage.PAID.name else OrderStage.PROCESSED.name,
                            ),
                        )
                        importedOrderIds += orderId
                        ordersImported += 1
                    }
                    // Prune stale legacy-ord-* and legacy-inc-* from older hashed IDs
                    database.orderDao().getAllOnce()
                        .filter { it.bookId == bizBook.id && it.deletedAt == null && it.id.startsWith("legacy-ord-") && it.id !in importedOrderIds }
                        .forEach { stale ->
                            database.orderDao().softDelete(stale.id, now)
                        }
                    database.transactionDao().getAllOnce()
                        .filter { it.bookId == bizBook.id && it.deletedAt == null && it.id.startsWith("legacy-inc-") && it.id !in importedIncomeTxIds }
                        .forEach { stale ->
                            database.transactionDao().softDelete(stale.id, now)
                        }
                }

                // Import HPP recipes from HPP* tabs
                if (parsed.recipes.isNotEmpty()) {
                    for (dto in parsed.recipes) {
                        val prodName = dto.productName.trim()
                        val matName = dto.materialName.trim()
                        if (prodName.isEmpty() || matName.isEmpty()) continue
                        if (dto.qtyPerBasePortion <= 0.0) continue
                        val recKind = runCatching { MaterialKind.valueOf(dto.kind) }.getOrDefault(MaterialKind.INGREDIENT)
                        if (!isLegacyConsumableMaterial(matName, recKind)) continue

                        val product = ensureProduct(prodName)
                        if (prodName.equals("Nastar", ignoreCase = true)) {
                            ensureVariant(product, "Nastar - Toples 500gr", 120_000L, 1.0)
                        } else if (prodName.equals("Kastengels", ignoreCase = true)) {
                            ensureVariant(product, "Kastengels - Toples 500gr", 135_000L, 1.0)
                        }

                        val matKey = matName.lowercase()
                        val dtoPrice = dto.unitPrice.takeIf { it > 0.0 }
                        val existingMat = matByLowerName[matKey]
                        val material = if (existingMat != null) {
                            val updatedPrice = existingMat.manualHighestUnitPrice ?: dtoPrice
                            if (existingMat.deletedAt != null || updatedPrice != existingMat.manualHighestUnitPrice || existingMat.kind != recKind.name) {
                                existingMat.copy(
                                    kind = if (existingMat.id.startsWith("legacy-mat-")) recKind.name else existingMat.kind,
                                    manualHighestUnitPrice = updatedPrice,
                                    deletedAt = null,
                                    updatedAt = now,
                                ).also {
                                    database.materialDao().upsert(it)
                                    matByLowerName[matKey] = it
                                }
                            } else {
                                existingMat
                            }
                        } else {
                            MaterialEntity(
                                id = legacyMaterialId(matName),
                                bookId = bizBook.id,
                                name = matName,
                                kind = recKind.name,
                                baseUnit = dto.unit.trim().ifEmpty { "gram" },
                                aliasesJson = "[]",
                                lowStockThreshold = 0.0,
                                manualHighestUnitPrice = dtoPrice,
                                createdAt = now,
                                updatedAt = now,
                            ).also {
                                database.materialDao().upsert(it)
                                matByLowerName[matKey] = it
                            }
                        }
                        importedMaterialIds += material.id

                        val resolvedVariantId = dto.variantName?.trim()?.takeIf { it.isNotEmpty() }?.let { vName ->
                            val pf = inferKueLapisPortionFactor(vName)
                            ensureVariant(product, vName, 125_000L, pf).id
                        }

                        val recId = legacyRecipeId(prodName, matName, dto.variantName)
                        database.recipeItemDao().upsert(
                            RecipeItemEntity(
                                id = recId,
                                bookId = bizBook.id,
                                productId = product.id,
                                variantId = resolvedVariantId,
                                materialId = material.id,
                                qtyPerBasePortion = dto.qtyPerBasePortion,
                                unit = dto.unit.trim().ifEmpty { material.baseUnit },
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        importedRecipeIds += recId
                        recipesImported += 1
                    }
                }

                // Auto-prune stale previously imported legacy materials & recipes (equipment/noise)
                existingMaterials
                    .filter { it.deletedAt == null && it.id.startsWith("legacy-mat-") && it.id !in importedMaterialIds }
                    .forEach { stale ->
                        database.materialDao().softDelete(stale.id, now)
                    }
                database.recipeItemDao().getAllOnce()
                    .filter { it.bookId == bizBook.id && it.deletedAt == null && it.id.startsWith("legacy-rec-") && it.id !in importedRecipeIds }
                    .forEach { stale ->
                        database.recipeItemDao().softDelete(stale.id, now)
                    }
            }

            repairCorruptedMaterialPrices(bizBook.id, now)

            LegacyImportResult.Success(
                materialsImported = materialsImported,
                ordersImported = ordersImported,
                purchasesImported = purchasesImported,
                recipesImported = recipesImported,
                availableTabs = resp.availableTabs,
                diagnosticNote = parsed.diagnosticNote,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LegacyImportResult.Error(e.message ?: "Impor Sheet lama gagal.")
        }
    }

    private fun parseLegacyDateToMillis(raw: String, fallback: Long): Long {
        val clean = raw.trim()
        if (clean.isBlank()) return fallback
        return runCatching {
            LocalDate.parse(clean.take(10))
                .atStartOfDay(DefaultLedgerCalculator.JAKARTA_ZONE)
                .toInstant()
                .toEpochMilli()
        }.getOrDefault(fallback)
    }

    suspend fun syncBusinessBook(targetBookId: String? = null): SheetsSyncResult =
        syncMutex.withLock { syncBusinessBookInternal(targetBookId) }

    private suspend fun syncBusinessBookInternal(targetBookId: String? = null): SheetsSyncResult = withContext(Dispatchers.IO) {
        val bridgeUrl = appPreferenceStore.sheetsBridgeUrl.first().trim()
        if (bridgeUrl.isBlank() || (!bridgeUrl.startsWith("https://") && !bridgeUrl.startsWith("http://"))) {
            _syncStatus.value = SheetsSyncStatus.Idle(appPreferenceStore.lastSheetsSyncAtMillis.first())
            return@withContext SheetsSyncResult.Error("URL Web App Apps Script belum diisi atau tidak valid.")
        }
        val secret = appPreferenceStore.sheetsBridgeSecret.first().trim()
        _syncStatus.value = SheetsSyncStatus.Syncing

        try {
            val snapshot = readFilterInput()
            var bizBook = if (targetBookId != null) {
                snapshot.books.firstOrNull { it.id == targetBookId && it.deletedAt == null && it.kind == BookKind.BUSINESS.name }
            } else {
                snapshot.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS.name }
            }

            // Phase 1: Pull remote rows (works even if Partner has NO local BUSINESS book yet!)
            val pullReq = SheetsSyncRequest(
                protocolVersion = 4,
                mode = "pull",
                secretToken = secret,
                bookId = bizBook?.id.orEmpty(),
                bookName = bizBook?.name.orEmpty(),
                exportedAtMillis = System.currentTimeMillis(),
                readTabs = listOf("Penjualan"),
            )
            val pullResp = postToBridge(bridgeUrl, pullReq)
            if (!pullResp.ok) {
                return@withContext SheetsSyncResult.Error(pullResp.error ?: "Gagal membaca data dari Google Sheet.")
            }

            val now = System.currentTimeMillis()
            // Auto-bootstrap BUSINESS book from remote Sheet on Partner's fresh install
            if (bizBook == null) {
                val remoteBizRow = pullResp.remoteRows.firstOrNull { row ->
                    row.tableName == "books" && row.deletedAt == null && runCatching {
                        syncJson.decodeFromString<BookEntity>(row.payloadJson).kind == BookKind.BUSINESS.name
                    }.getOrDefault(false)
                } ?: return@withContext SheetsSyncResult.Error("Buku Usaha tidak ditemukan di HP maupun di Google Sheet.")

                val remoteBizBook = syncJson.decodeFromString<BookEntity>(remoteBizRow.payloadJson)
                database.bookDao().upsert(remoteBizBook)
                applyPulledRows(remoteBizBook.id, pullResp.remoteRows)
                bizBook = remoteBizBook
            }

            val resolvedBizBook = bizBook
            backfillUncategorizedLegacyTransactions(resolvedBizBook.id, now)
            val currentSnapshot = readFilterInput()
            val localRows = buildBusinessSyncRows(resolvedBizBook.id, currentSnapshot)
            val baseStates = database.syncStateDao().getAllOnce()
                .associateBy { it.tableName to it.rowId }

            val plan = ThreeWaySyncMerger.merge(
                baseStates = baseStates,
                localRows = localRows,
                remoteRows = pullResp.remoteRows,
                nowMillis = now,
            )

            // Apply pulled rows into Room (strictly restricted to target BUSINESS book!)
            if (plan.toPull.isNotEmpty()) {
                applyPulledRows(resolvedBizBook.id, plan.toPull)
            }
            repairCorruptedMaterialPrices(resolvedBizBook.id, now)
            if (id.kasaku.app.BuildConfig.ENABLE_DEV_PRESET) {
                normalizeDevBusinessCatalog(database, resolvedBizBook.id, now)
            }

            // Import any NEW orders typed manually in Google Sheet tab "Penjualan" ONLY when
            // the deployed bridge sends rawTabs with the 9th "ID Pesanan" column.
            // NEVER fall back to legacy pullResp.sheetManualOrders (8-column, no Order ID),
            // which resurrected edited/deleted orders as duplicate legacy-ord-* rows 6s later.
            val penjualanHeader = pullResp.rawTabs["Penjualan"]?.firstOrNull()
            val hasPenjualanIdHeader = penjualanHeader?.getOrNull(8)?.contains("id", ignoreCase = true) == true
            val manualOrders = if (hasPenjualanIdHeader) {
                LegacySheetParser.parseManualPenjualanOrders(pullResp.rawTabs)
            } else {
                emptyList()
            }
            var manualOrdersAdded = 0
            if (manualOrders.isNotEmpty()) {
                manualOrdersAdded = importManualPenjualanOrders(resolvedBizBook.id, manualOrders, now)
            }

            // Re-read post-pull snapshot to render fresh human-readable tabs
            val freshSnapshot = readFilterInput()
            val finalLocalRows = if (manualOrdersAdded > 0 || id.kasaku.app.BuildConfig.ENABLE_DEV_PRESET) {
                buildBusinessSyncRows(resolvedBizBook.id, freshSnapshot)
            } else {
                plan.toPush
            }
            val dashboardRows = buildDashboardSheetRows(resolvedBizBook, freshSnapshot)
            val txRows = buildTransactionSheetRows(resolvedBizBook.id, freshSnapshot)
            val orderRows = buildOrderSheetRows(resolvedBizBook.id, freshSnapshot)
            val (stockRows, hppRows) = buildProductionSheetRows(resolvedBizBook, freshSnapshot)
            val reportSheets = buildReportSheetSpecs(dashboardRows, stockRows, hppRows, orderRows, txRows)

            // Phase 2: Push merged deltas + generic report tab specs (keep legacy fields for older bridges)
            val pushReq = SheetsSyncRequest(
                protocolVersion = 4,
                mode = "sync",
                secretToken = secret,
                bookId = resolvedBizBook.id,
                bookName = resolvedBizBook.name,
                exportedAtMillis = now,
                sheets = reportSheets,
                deleteTabs = listOf("Bahan & Stok"),
                dashboardRows = dashboardRows,
                transactionRows = txRows,
                orderRows = orderRows,
                stockRows = stockRows,
                hppRows = hppRows,
                pushedRows = finalLocalRows,
            )
            val pushResp = postToBridge(bridgeUrl, pushReq)
            if (!pushResp.ok) {
                return@withContext SheetsSyncResult.Error(pushResp.error ?: "Gagal mengirim data ke Google Sheet.")
            }

            val updatedLocalRows = buildBusinessSyncRows(resolvedBizBook.id, freshSnapshot)
            val syncedStates = updatedLocalRows.map { row ->
                id.kasaku.app.data.local.SyncStateEntity(
                    tableName = row.tableName,
                    rowId = row.rowId,
                    baseHash = ThreeWaySyncMerger.canonicalHash(row),
                    baseJson = row.payloadJson,
                    lastSyncedAt = now,
                )
            }

            database.withTransaction {
                database.syncStateDao().deleteAll()
                if (syncedStates.isNotEmpty()) {
                    database.syncStateDao().upsertAll(syncedStates)
                }
            }
            appPreferenceStore.setLastSheetsSyncAtMillis(now)
            _syncStatus.value = SheetsSyncStatus.Idle(now)

            SheetsSyncResult.Success(
                pushedCount = finalLocalRows.size,
                pulledCount = plan.toPull.size + manualOrdersAdded,
                conflictCount = plan.conflicts.size,
                syncedAtMillis = now,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val isOffline = e is java.net.UnknownHostException ||
                e is java.net.ConnectException ||
                e is java.net.SocketTimeoutException ||
                e is java.net.NoRouteToHostException
            _syncStatus.value = if (isOffline) {
                SheetsSyncStatus.Offline
            } else {
                SheetsSyncStatus.Error(e.message ?: "Sinkronisasi gagal.")
            }
            SheetsSyncResult.Error(e.message ?: "Sinkronisasi gagal.")
        }
    }

    private suspend fun importManualPenjualanOrders(
        bizBookId: String,
        manualOrders: List<LegacyOrderDto>,
        now: Long,
    ): Int = database.withTransaction {
        val existingOrders = database.orderDao().getAllOnce().filter { it.bookId == bizBookId }
        val existingVariants = database.saleVariantDao().getAllOnce().filter { it.bookId == bizBookId }
        val variantsById = existingVariants.associateBy { it.id }.toMutableMap()
        val variantsByLower = existingVariants.associateBy { it.name.trim().lowercase() }.toMutableMap()
        val defaultProduct = database.productDao().getAllOnce()
            .firstOrNull { it.bookId == bizBookId && it.deletedAt == null }
            ?: ProductEntity(
                id = "legacy-prod-${bizBookId.take(8)}",
                bookId = bizBookId,
                name = "Produk Utama",
                createdAt = now,
                updatedAt = now,
            ).also { database.productDao().upsert(it) }

        var added = 0
        for (dto in manualOrders) {
            val buyer = dto.buyer.trim()
            if (buyer.isBlank() || dto.unitPrice <= 0L) continue
            val dtoDay = runCatching { LocalDate.parse(dto.dateIso.trim().take(10)).toEpochDay() }.getOrNull()
            if (isDuplicateOfExistingOrder(dto, existingOrders, variantsById, dtoDay)) continue
            val orderId = legacyOrderId(dto)
            if (database.orderDao().getById(orderId) != null) continue

            val varName = dto.variantName.trim().ifEmpty { "Standar" }
            val varKey = varName.lowercase()
            val variant = variantsByLower[varKey] ?: SaleVariantEntity(
                id = "legacy-var-" + ThreeWaySyncMerger.sha256Hex(varKey).take(12),
                bookId = bizBookId,
                productId = defaultProduct.id,
                name = varName,
                price = dto.unitPrice,
                portionFactor = 1.0,
                createdAt = now,
                updatedAt = now,
            ).also {
                database.saleVariantDao().upsert(it)
                variantsById[it.id] = it
                variantsByLower[varKey] = it
            }

            val occurredMillis = parseLegacyDateToMillis(dto.dateIso, now)
            database.orderDao().upsert(
                OrderEntity(
                    id = orderId,
                    bookId = bizBookId,
                    occurredAtMillis = occurredMillis,
                    buyer = buyer,
                    variantId = variant.id,
                    qty = dto.qty.coerceAtLeast(1),
                    unitPrice = dto.unitPrice,
                    isPaid = dto.isPaid,
                    note = dto.note,
                    createdAt = now,
                    updatedAt = now,
                    stage = if (dto.isPaid) OrderStage.PAID.name else OrderStage.ORDERED.name,
                ),
            )
            added += 1
        }
        added
    }

    private suspend fun repairCorruptedMaterialPrices(bizBookId: String, now: Long) {
        database.withTransaction {
            val confirmedTxIds = database.transactionDao().getAllOnce()
                .filter { it.deletedAt == null && it.bookId == bizBookId && it.status == "CONFIRMED" }
                .mapTo(HashSet()) { it.id }
            val allPurchaseItems = database.purchaseItemDao().getAllOnce()
                .filter { it.deletedAt == null && it.contentQty > 0.0 && it.price > 0L }
            val bizMaterials = database.materialDao().getAllOnce()
                .filter { it.deletedAt == null && it.bookId == bizBookId }
            val maxPriceByMatId = mutableMapOf<String, Double>()
            for (pi in allPurchaseItems) {
                if (pi.transactionId !in confirmedTxIds) continue
                val matId = pi.materialId ?: bizMaterials.firstOrNull {
                    it.name.trim().equals(pi.nameRaw.trim(), ignoreCase = true)
                }?.id ?: continue
                val unitPrice = pi.price.toDouble() / pi.contentQty
                val prev = maxPriceByMatId[matId] ?: 0.0
                if (unitPrice > prev) maxPriceByMatId[matId] = unitPrice
            }
            for (mat in bizMaterials) {
                val manual = mat.manualHighestUnitPrice ?: continue
                val realMax = maxPriceByMatId[mat.id] ?: continue
                if (realMax > 0.0 && manual > realMax * 2.0) {
                    val fixed = (realMax * 100.0).roundToLong() / 100.0
                    database.materialDao().upsert(mat.copy(manualHighestUnitPrice = fixed, updatedAt = now))
                }
            }
        }
    }

    private suspend fun backfillUncategorizedLegacyTransactions(bizBookId: String, now: Long) {
        database.withTransaction {
            val uncategorized = database.transactionDao().getAllOnce()
                .filter { it.deletedAt == null && it.bookId == bizBookId && it.id.startsWith("legacy-tx-") && it.categoryId == null }
            if (uncategorized.isEmpty()) return@withTransaction

            var bizCats = database.categoryDao().getAllOnce()
                .filter { it.deletedAt == null && it.bookKind == BookKind.BUSINESS.name }
            if (bizCats.isEmpty()) {
                val defaults = SeedData.defaultBusinessCategories(now).map { it.toEntity() }
                database.categoryDao().upsertAll(defaults)
                bizCats = defaults
            }
            val itemsByTxId = database.purchaseItemDao().getAllOnce()
                .filter { it.deletedAt == null }
                .groupBy { it.transactionId }
            val materialsById = database.materialDao().getAllOnce()
                .associateBy { it.id }

            for (tx in uncategorized) {
                val item = itemsByTxId[tx.id]?.firstOrNull()
                val kind = item?.materialId?.let { materialsById[it]?.kind }.orEmpty()
                val itemName = item?.nameRaw?.ifBlank { tx.note } ?: tx.note
                val resolvedCatId = resolveBusinessCategoryId(kind, itemName, bizCats)
                if (resolvedCatId != null) {
                    database.transactionDao().upsert(tx.copy(categoryId = resolvedCatId, updatedAt = now))
                }
            }
        }
    }

    private suspend fun readFilterInput(): BusinessSyncFilterInput = database.withTransaction {
        BusinessSyncFilterInput(
            books = database.bookDao().getAllOnce(),
            wallets = database.walletDao().getAllOnce(),
            partners = database.partnerDao().getAllOnce(),
            transactions = database.transactionDao().getAllOnce(),
            purchaseItems = database.purchaseItemDao().getAllOnce(),
            materials = database.materialDao().getAllOnce(),
            products = database.productDao().getAllOnce(),
            variants = database.saleVariantDao().getAllOnce(),
            orders = database.orderDao().getAllOnce(),
            recipeItems = database.recipeItemDao().getAllOnce(),
            categories = database.categoryDao().getAllOnce(),
            budgets = database.budgetDao().getAllOnce(),
            recurringTransactions = database.recurringTransactionDao().getAllOnce(),
        )
    }

    private suspend fun applyPulledRows(bizBookId: String, rows: List<SyncTableRow>) {
        // Apply parent tables before children so foreign references (e.g. purchase_items -> transactions)
        // never get dropped on a first sync.
        val orderedRows = rows.sortedWith(compareBy({ tableApplyOrder(it.tableName) }, { it.rowId }))
        database.withTransaction {
            for (row in orderedRows) {
                when (row.tableName) {
                    "books" -> {
                        val e = syncJson.decodeFromString<BookEntity>(row.payloadJson)
                        if (e.id == bizBookId && e.kind == BookKind.BUSINESS.name) {
                            database.bookDao().upsert(e)
                        }
                    }
                    "wallets" -> {
                        val e = syncJson.decodeFromString<WalletEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.walletDao().upsert(e)
                    }
                    "partners" -> {
                        val e = syncJson.decodeFromString<PartnerEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.partnerDao().upsert(e)
                    }
                    "transactions" -> {
                        val e = syncJson.decodeFromString<TransactionEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.transactionDao().upsert(e)
                    }
                    "purchase_items" -> {
                        val e = syncJson.decodeFromString<PurchaseItemEntity>(row.payloadJson)
                        val parent = database.transactionDao().getById(e.transactionId)
                        if (parent?.bookId == bizBookId) database.purchaseItemDao().upsert(e)
                    }
                    "materials" -> {
                        val e = syncJson.decodeFromString<MaterialEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.materialDao().upsert(e)
                    }
                    "products" -> {
                        val e = syncJson.decodeFromString<ProductEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.productDao().upsert(e)
                    }
                    "sale_variants" -> {
                        val e = syncJson.decodeFromString<SaleVariantEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.saleVariantDao().upsert(e)
                    }
                    "orders" -> {
                        val e = syncJson.decodeFromString<OrderEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.orderDao().upsert(e)
                    }
                    "recipe_items" -> {
                        val e = syncJson.decodeFromString<RecipeItemEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.recipeItemDao().upsert(e)
                    }
                    "categories" -> {
                        val e = syncJson.decodeFromString<CategoryEntity>(row.payloadJson)
                        if (e.bookKind == BookKind.BUSINESS.name) database.categoryDao().upsert(e)
                    }
                    "budgets" -> {
                        val e = syncJson.decodeFromString<id.kasaku.app.data.local.BudgetEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.budgetDao().upsert(e)
                    }
                    "recurring_transactions" -> {
                        val e = syncJson.decodeFromString<id.kasaku.app.data.local.RecurringTransactionEntity>(row.payloadJson)
                        if (e.bookId == bizBookId) database.recurringTransactionDao().upsert(e)
                    }
                }
            }
        }
    }

    private fun tableApplyOrder(tableName: String): Int = when (tableName) {
        "books" -> 0
        "categories", "wallets", "partners", "materials", "products" -> 1
        "sale_variants" -> 2
        "transactions" -> 3
        "purchase_items", "orders", "recipe_items", "budgets", "recurring_transactions" -> 4
        else -> 5
    }

    private fun buildDashboardSheetRows(
        bizBook: BookEntity,
        input: BusinessSyncFilterInput,
    ): List<List<String>> {
        val month = YearMonth.now(DefaultLedgerCalculator.JAKARTA_ZONE)
        val wallets = input.wallets.filter { it.deletedAt == null }.map { it.toDomain() }
        val partners = input.partners.filter { it.deletedAt == null && it.bookId == bizBook.id }.map { it.toDomain() }
        val txs = input.transactions.filter { it.deletedAt == null }.map { it.toDomain() }
        val items = input.purchaseItems.filter { it.deletedAt == null }.map { it.toDomain() }
        val materials = input.materials.filter { it.deletedAt == null }.map { it.toDomain() }
        val orders = input.orders.filter { it.deletedAt == null }.map { it.toDomain() }
        val categories = input.categories.filter { it.deletedAt == null }.map { it.toDomain() }

        val summary = ledgerCalculator.businessSummary(
            bookId = bizBook.id,
            month = month,
            wallets = wallets,
            partners = partners,
            transactions = txs,
            orders = orders,
            purchaseItems = items,
            materials = materials,
            categories = categories,
        )

        val rows = mutableListOf<List<String>>()
        rows += listOf("Metrik", "Nilai", "Keterangan")
        rows += listOf("Buku Usaha", bizBook.name, "Disinkronkan dari Kasaku")
        rows += listOf("Bulan Aktif", month.toString(), "Zona waktu Asia/Jakarta")
        rows += listOf("Kas Usaha Total", Rupiah.format(summary.cashTotal), "Saldo gabungan tabungan usaha")
        rows += listOf("Total Hak Modal", Rupiah.format(summary.totalCapitalRight), "Modal belum balik")
        rows += listOf("Surplus / Laba Belum Dibagi", Rupiah.format(summary.surplus), "Kas - Hak Modal")
        rows += listOf("Omzet Bulan Ini", Rupiah.format(summary.monthlyOmzet), "Pesanan bulan aktif")
        rows += listOf("Piutang Belum Lunas", Rupiah.format(summary.unpaidReceivables), "Pesanan status belum bayar")
        rows += listOf("", "", "")
        rows += listOf("Partner", "Hak Modal", "Total Hak Untung", "Sudah Ditarik", "Sisa Untung")
        for (p in partners) {
            val cap = summary.capitalByPartner[p.id] ?: 0L
            val earned = summary.profitEarnedByPartner[p.id] ?: (summary.profitShares[p.id] ?: 0L)
            val withdrawn = summary.profitWithdrawnByPartner[p.id] ?: 0L
            val remaining = summary.profitShares[p.id] ?: 0L
            rows += listOf(
                p.name,
                Rupiah.format(cap),
                Rupiah.format(earned),
                Rupiah.format(withdrawn),
                Rupiah.format(remaining),
            )
        }
        return rows
    }

    private fun buildTransactionSheetRows(
        bizBookId: String,
        input: BusinessSyncFilterInput,
    ): List<List<String>> {
        val walletsById = input.wallets.associateBy { it.id }
        val categoriesById = input.categories.filter { it.deletedAt == null }.associateBy { it.id }
        val rows = mutableListOf<List<String>>()
        rows += listOf("Tanggal", "Tipe", "Status", "Merchant", "Kategori", "Nominal", "Dompet", "Efek Modal", "Catatan")
        input.transactions
            .filter { it.deletedAt == null && it.bookId == bizBookId }
            .sortedByDescending { it.occurredAtMillis }
            .forEach { tx ->
                val dt = Instant.ofEpochMilli(tx.occurredAtMillis)
                    .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
                    .format(dateFormatter)
                rows += listOf(
                    dt,
                    tx.type,
                    tx.status,
                    tx.merchant,
                    categoriesById[tx.categoryId]?.name ?: "Tanpa Kategori",
                    tx.amount.toString(),
                    walletsById[tx.walletId]?.name ?: tx.walletId,
                    tx.capitalEffect,
                    tx.note,
                )
            }
        return rows
    }

    private fun buildOrderSheetRows(
        bizBookId: String,
        input: BusinessSyncFilterInput,
    ): List<List<String>> {
        val variantsById = input.variants.associateBy { it.id }
        val rows = mutableListOf<List<String>>()
        rows += listOf("Tanggal", "Pembeli", "Varian", "Qty", "Harga Satuan", "Total", "Lunas?", "Catatan", "ID Pesanan")
        input.orders
            .filter { it.deletedAt == null && it.bookId == bizBookId }
            .sortedByDescending { it.occurredAtMillis }
            .forEach { order ->
                val dt = Instant.ofEpochMilli(order.occurredAtMillis)
                    .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
                    .format(dateFormatter)
                val total = order.qty.toLong() * order.unitPrice
                rows += listOf(
                    dt,
                    order.buyer,
                    variantsById[order.variantId]?.name ?: order.variantId,
                    order.qty.toString(),
                    order.unitPrice.toString(),
                    total.toString(),
                    if (order.isPaid) "YA" else "BELUM",
                    order.note,
                    order.id,
                )
            }
        return rows
    }

    private fun buildProductionSheetRows(
        bizBook: BookEntity,
        input: BusinessSyncFilterInput,
    ): Pair<List<List<String>>, List<List<String>>> {
        val policy = runCatching { HppPricePolicy.valueOf(bizBook.hppPricePolicy) }.getOrDefault(HppPricePolicy.LATEST)
        val materials = input.materials.filter { it.deletedAt == null && it.bookId == bizBook.id }.map { it.toDomain() }
        val items = input.purchaseItems.filter { it.deletedAt == null }.map { it.toDomain() }
        val txs = input.transactions.filter { it.deletedAt == null && it.bookId == bizBook.id }.map { it.toDomain() }
        val orders = input.orders.filter { it.deletedAt == null && it.bookId == bizBook.id }.map { it.toDomain() }
        val variants = input.variants.filter { it.deletedAt == null && it.bookId == bizBook.id }.map { it.toDomain() }
        val recipes = input.recipeItems.filter { it.deletedAt == null && it.bookId == bizBook.id }.map { it.toDomain() }

        val prices = HppAndStockCalculator.computeMaterialUnitPrices(materials, items, txs, policy)
        val stocks = HppAndStockCalculator.computeMaterialStocks(materials, items, txs, orders, variants, recipes, prices)
        val materialsById = materials.associateBy { it.id }

        val stockRows = mutableListOf<List<String>>()
        stockRows += listOf("Bahan/Kemasan", "Jenis", "Satuan", "Dibeli", "Terpakai", "Sisa (Rumus)", "Status", "Harga Tertinggi/Satuan")
        stocks
            .filter { it.material.kind == MaterialKind.INGREDIENT || it.material.kind == MaterialKind.PACKAGING }
            .forEach { st ->
                val maxPrice = st.priceInfo?.highestUnitPrice ?: st.material.manualHighestUnitPrice ?: 0.0
                val effectivePurchased = st.purchasedQty + st.adjustmentQty
                val isOutOrLow = st.remainingQty <= 0.0 || st.isLowStock
                stockRows += listOf(
                    st.material.name,
                    st.material.kind.name,
                    st.material.baseUnit,
                    effectivePurchased.toString(),
                    st.consumedQty.toString(),
                    st.remainingQty.toString(),
                    if (isOutOrLow) "RESTOCK" else "AMAN",
                    String.format(Locale.US, "%.2f", maxPrice),
                )
            }

        val hppRows = mutableListOf<List<String>>()
        hppRows += listOf("Varian", "Porsi", "Harga Jual", "HPP (${policy.name})", "Margin Rp (Rumus)", "Margin % (Rumus)")
        variants.forEach { v ->
            val hpp = HppAndStockCalculator.computeVariantHpp(v, recipes, materialsById, prices)
            hppRows += listOf(
                hpp.variantName,
                hpp.portionFactor.toString(),
                hpp.sellingPrice.toString(),
                hpp.totalHpp.toString(),
                hpp.grossMargin.toString(),
                String.format(Locale.US, "%.4f", if (hpp.sellingPrice > 0L) hpp.grossMargin.toDouble() / hpp.sellingPrice.toDouble() else 0.0),
            )
        }
        return stockRows to hppRows
    }

    private fun buildReportSheetSpecs(
        dashboardRows: List<List<String>>,
        stockRows: List<List<String>>,
        hppRows: List<List<String>>,
        orderRows: List<List<String>>,
        txRows: List<List<String>>,
    ): List<SheetWriteSpec> = buildList {
        if (dashboardRows.isNotEmpty()) {
            add(
                SheetWriteSpec(
                    name = "Ringkasan & Modal",
                    headerColor = "#FFD23F",
                    rows = dashboardRows,
                ),
            )
        }
        if (stockRows.isNotEmpty()) {
            add(
                SheetWriteSpec(
                    name = "Bahan & Harga Tertinggi",
                    headerColor = "#2EC4B6",
                    rows = stockRows,
                    currencyCols = listOf(8),
                    currencyFormat = "\"Rp \"#,##0.00",
                    statusCols = listOf(7),
                    formulaColumns = listOf(FormulaColumnSpec(col = 6, template = "=D{r}-E{r}")),
                ),
            )
        }
        if (hppRows.isNotEmpty()) {
            add(
                SheetWriteSpec(
                    name = "HPP Varian",
                    headerColor = "#7B8CDE",
                    rows = hppRows,
                    currencyCols = listOf(3, 4, 5),
                    percentCols = listOf(6),
                    formulaColumns = listOf(
                        FormulaColumnSpec(col = 5, template = "=C{r}-D{r}"),
                        FormulaColumnSpec(col = 6, template = "=IF(C{r}>0,E{r}/C{r},0)"),
                    ),
                ),
            )
        }
        if (orderRows.isNotEmpty()) {
            add(
                SheetWriteSpec(
                    name = "Penjualan",
                    headerColor = "#FF6B9D",
                    rows = orderRows,
                    currencyCols = listOf(5, 6),
                    statusCols = listOf(7),
                    formulaColumns = listOf(FormulaColumnSpec(col = 6, template = "=D{r}*E{r}")),
                ),
            )
        }
        if (txRows.isNotEmpty()) {
            add(
                SheetWriteSpec(
                    name = "Transaksi Usaha",
                    headerColor = "#FFD23F",
                    rows = txRows,
                    currencyCols = listOf(6),
                    statusCols = listOf(3),
                ),
            )
        }
    }

    private fun postToBridge(url: String, payload: SheetsSyncRequest): SheetsSyncResponse {
        val jsonBody = syncJson.encodeToString(SheetsSyncRequest.serializer(), payload)
        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return SheetsSyncResponse(
                    ok = false,
                    error = "HTTP ${response.code}: ${bodyStr.take(180)}",
                )
            }
            if (bodyStr.isBlank()) {
                return SheetsSyncResponse(ok = false, error = "Respons kosong dari Google Apps Script.")
            }
            return runCatching {
                syncJson.decodeFromString(SheetsSyncResponse.serializer(), bodyStr)
            }.getOrElse { err ->
                SheetsSyncResponse(ok = false, error = "Respons bukan JSON valid: ${err.message}")
            }
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
