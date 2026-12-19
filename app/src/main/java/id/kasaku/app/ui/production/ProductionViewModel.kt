package id.kasaku.app.ui.production

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.domain.production.HppAndStockCalculator
import id.kasaku.app.domain.production.MaterialPriceInfo
import id.kasaku.app.domain.production.MaterialStockStatus
import id.kasaku.app.domain.production.PriceHikeAlert
import id.kasaku.app.domain.production.VariantHppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.util.UUID
import javax.inject.Inject

enum class ProductionTab {
    HPP,
    STOCK,
    PRICE_HIKES,
}

data class ProductionStatus(
    val message: String,
    val isError: Boolean = false,
)

data class ProductionCapacityItem(
    val label: String,
    val buildableUnits: Int,
)

data class ProductionUiState(
    val hasBusinessBook: Boolean = false,
    val businessBook: Book? = null,
    val selectedTab: ProductionTab = ProductionTab.HPP,
    val policy: HppPricePolicy = HppPricePolicy.LATEST,
    val materials: List<Material> = emptyList(),
    val products: List<Product> = emptyList(),
    val variants: List<SaleVariant> = emptyList(),
    val recipeItems: List<RecipeItem> = emptyList(),
    val businessWallets: List<Wallet> = emptyList(),
    val variantHpps: List<VariantHppResult> = emptyList(),
    val materialStocks: List<MaterialStockStatus> = emptyList(),
    val capacityItems: List<ProductionCapacityItem> = emptyList(),
    val priceHikes: List<PriceHikeAlert> = emptyList(),
    val priceByMaterial: Map<String, MaterialPriceInfo> = emptyMap(),
    val status: ProductionStatus? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
class ProductionViewModel @Inject constructor(
    private val repository: KasakuRepository,
    private val appPreferenceStore: AppPreferenceStore,
) : ViewModel() {

    private val clock: Clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE)
    private val selectedTab = MutableStateFlow(ProductionTab.HPP)
    private val statusFlow = MutableStateFlow<ProductionStatus?>(null)

    private data class LedgerCore(
        val books: List<Book>,
        val wallets: List<Wallet>,
        val transactions: List<Transaction>,
        val purchaseItems: List<PurchaseItem>,
        val materials: List<Material>,
    )

    private data class CatalogCore(
        val products: List<Product>,
        val variants: List<SaleVariant>,
        val orders: List<Order>,
        val recipeItems: List<RecipeItem>,
    )

    private val ledgerCoreFlow = combine(
        repository.observeBooks(),
        repository.observeWallets(),
        repository.observeTransactions(),
        repository.observePurchaseItems(),
        repository.observeMaterials(),
    ) { books, wallets, txs, items, mats ->
        LedgerCore(books, wallets, txs, items, mats)
    }

    private val catalogCoreFlow = combine(
        repository.observeProducts(),
        repository.observeSaleVariants(),
        repository.observeOrders(),
        repository.observeRecipeItems(),
    ) { products, variants, orders, recipes ->
        CatalogCore(products, variants, orders, recipes)
    }

    val uiState: StateFlow<ProductionUiState> = combine(
        ledgerCoreFlow,
        catalogCoreFlow,
        selectedTab,
        statusFlow,
        appPreferenceStore.hppVariantOrder,
    ) { ledger, catalog, tab, status, variantOrder ->
        val bizBook = ledger.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS }
        if (bizBook == null) {
            return@combine ProductionUiState(
                hasBusinessBook = false,
                selectedTab = tab,
                status = status,
                isLoading = false,
            )
        }

        val bizMaterials = ledger.materials.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizProducts = catalog.products.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizVariants = catalog.variants.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizRecipes = catalog.recipeItems.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizOrders = catalog.orders.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizTxs = ledger.transactions.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizWallets = ledger.wallets.filter { it.deletedAt == null && !it.isArchived && it.bookId == bizBook.id }
        val policy = bizBook.hppPricePolicy

        val prices = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = bizMaterials,
            purchaseItems = ledger.purchaseItems,
            transactions = bizTxs,
            policy = policy,
        )
        val materialsById = bizMaterials.associateBy { it.id }
        val orderIndexById = variantOrder.withIndex().associate { (idx, id) -> id to idx }
        val variantHpps = bizVariants.map { variant ->
            HppAndStockCalculator.computeVariantHpp(variant, bizRecipes, materialsById, prices)
        }.sortedWith(compareBy { orderIndexById[it.variantId] ?: Int.MAX_VALUE })
        val stocks = HppAndStockCalculator.computeMaterialStocks(
            materials = bizMaterials,
            purchaseItems = ledger.purchaseItems,
            transactions = bizTxs,
            orders = bizOrders,
            variants = bizVariants,
            recipeItems = bizRecipes,
            priceByMaterial = prices,
        ).sortedWith(compareByDescending<MaterialStockStatus> { it.isLowStock }.thenBy { it.material.name.lowercase() })

        val hikes = HppAndStockCalculator.computePriceHikes(bizMaterials, prices)

        val stocksByMatId = stocks.associateBy { it.material.id }
        val capacityItems = buildList {
            val lapis = bizProducts.firstOrNull { it.name.contains("lapis", ignoreCase = true) }
            if (lapis != null) {
                HppAndStockCalculator.computeBuildableUnits(bizRecipes, stocksByMatId, lapis.id, 2.0)?.let {
                    add(ProductionCapacityItem("Full Loyang (20x20x4)", it))
                }
                HppAndStockCalculator.computeBuildableUnits(bizRecipes, stocksByMatId, lapis.id, 1.0)?.let {
                    add(ProductionCapacityItem("Setengah Loyang (20x10x4)", it))
                }
                HppAndStockCalculator.computeBuildableUnits(bizRecipes, stocksByMatId, lapis.id, 0.5)?.let {
                    add(ProductionCapacityItem("Seperempat Loyang (10x10x4)", it))
                }
            }
            val nastar = bizProducts.firstOrNull { it.name.contains("nastar", ignoreCase = true) }
            if (nastar != null) {
                HppAndStockCalculator.computeBuildableUnits(bizRecipes, stocksByMatId, nastar.id, 1.0)?.let {
                    add(ProductionCapacityItem("Nastar (Toples 500gr)", it))
                }
            }
            val kastengels = bizProducts.firstOrNull { it.name.contains("kastengel", ignoreCase = true) }
            if (kastengels != null) {
                HppAndStockCalculator.computeBuildableUnits(bizRecipes, stocksByMatId, kastengels.id, 1.0)?.let {
                    add(ProductionCapacityItem("Kastengels (Toples 500gr)", it))
                }
            }
        }

        ProductionUiState(
            hasBusinessBook = true,
            businessBook = bizBook,
            selectedTab = tab,
            policy = policy,
            materials = bizMaterials,
            products = bizProducts,
            variants = bizVariants,
            recipeItems = bizRecipes,
            businessWallets = bizWallets,
            variantHpps = variantHpps,
            materialStocks = stocks,
            capacityItems = capacityItems,
            priceHikes = hikes,
            priceByMaterial = prices,
            status = status,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ProductionUiState(),
    )

    fun selectTab(tab: ProductionTab) {
        selectedTab.value = tab
    }

    fun clearStatus() {
        statusFlow.value = null
    }

    fun updateVariantOrder(orderedVariantIds: List<String>) {
        viewModelScope.launch {
            runCatching {
                appPreferenceStore.setHppVariantOrder(orderedVariantIds)
            }.onFailure { e ->
                if (e is CancellationException) throw e
            }
        }
    }

    fun setPricePolicy(policy: HppPricePolicy) {
        val book = uiState.value.businessBook ?: return
        viewModelScope.launch {
            runCatching {
                repository.upsertBook(
                    book.copy(
                        hppPricePolicy = policy,
                        updatedAt = clock.millis(),
                    ),
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
                statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
            }
        }
    }

    fun saveMaterial(
        editingId: String?,
        name: String,
        kind: MaterialKind,
        baseUnit: String,
        lowStockThreshold: Double,
        manualHighestUnitPrice: Double?,
        aliasesRaw: String,
        toastText: String,
    ) {
        val book = uiState.value.businessBook ?: return
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val now = clock.millis()
        val existing = editingId?.let { id -> uiState.value.materials.firstOrNull { it.id == id } }
        val aliases = aliasesRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val entity = Material(
            id = existing?.id ?: UUID.randomUUID().toString(),
            bookId = book.id,
            name = cleanName,
            kind = kind,
            baseUnit = baseUnit.trim().ifEmpty { "gram" },
            aliases = aliases,
            lowStockThreshold = lowStockThreshold.coerceAtLeast(0.0),
            manualHighestUnitPrice = manualHighestUnitPrice?.takeIf { it > 0.0 },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        viewModelScope.launch {
            runCatching { repository.upsertMaterial(entity) }
                .onSuccess { statusFlow.value = ProductionStatus(toastText) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
                }
        }
    }

    fun deleteMaterial(materialId: String, toastText: String) {
        val now = clock.millis()
        viewModelScope.launch {
            runCatching { repository.softDeleteMaterial(materialId, now) }
                .onSuccess { statusFlow.value = ProductionStatus(toastText) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
                }
        }
    }

    fun saveRecipeItem(
        editingId: String?,
        productId: String,
        variantId: String?,
        materialId: String,
        qtyPerBasePortion: Double,
        unit: String,
        toastText: String,
    ) {
        val book = uiState.value.businessBook ?: return
        if (qtyPerBasePortion <= 0.0) return
        val now = clock.millis()
        val existing = editingId?.let { id -> uiState.value.recipeItems.firstOrNull { it.id == id } }
        val item = RecipeItem(
            id = existing?.id ?: UUID.randomUUID().toString(),
            bookId = book.id,
            productId = productId,
            variantId = variantId,
            materialId = materialId,
            qtyPerBasePortion = qtyPerBasePortion,
            unit = unit.trim().ifEmpty { "gram" },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        viewModelScope.launch {
            runCatching { repository.upsertRecipeItem(item) }
                .onSuccess { statusFlow.value = ProductionStatus(toastText) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
                }
        }
    }

    fun deleteRecipeItem(recipeItemId: String, toastText: String) {
        val now = clock.millis()
        viewModelScope.launch {
            runCatching { repository.softDeleteRecipeItem(recipeItemId, now) }
                .onSuccess { statusFlow.value = ProductionStatus(toastText) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
                }
        }
    }

    fun recordRestock(
        material: Material,
        walletId: String,
        qty: Double,
        totalPrice: Long,
        toastText: String,
    ) {
        val book = uiState.value.businessBook ?: return
        if (qty <= 0.0 || totalPrice <= 0L) return
        val now = clock.millis()
        val txId = UUID.randomUUID().toString()
        val tx = Transaction(
            id = txId,
            type = TxType.EXPENSE,
            status = TxStatus.CONFIRMED,
            source = TxSource.MANUAL,
            walletId = walletId,
            bookId = book.id,
            amount = totalPrice,
            occurredAtMillis = now,
            merchant = "Restock ${material.name}",
            note = "$qty ${material.baseUnit}",
            capitalEffect = CapitalEffect.NONE,
            createdAt = now,
            updatedAt = now,
        )
        val pi = PurchaseItem(
            id = UUID.randomUUID().toString(),
            transactionId = txId,
            materialId = material.id,
            nameRaw = material.name,
            qtyLabel = "$qty ${material.baseUnit}",
            contentQty = qty,
            contentUnit = material.baseUnit,
            price = totalPrice,
            createdAt = now,
            updatedAt = now,
        )
        viewModelScope.launch {
            runCatching { repository.saveTransactionWithItems(tx, listOf(pi)) }
                .onSuccess { statusFlow.value = ProductionStatus(toastText) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
                }
        }
    }
}
