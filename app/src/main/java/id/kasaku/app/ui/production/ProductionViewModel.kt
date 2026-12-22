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

enum class ProductionListSort {
    DEFAULT,
    NEWEST,
    OLDEST,
}

data class ProductionStatus(
    val message: String,
    val isError: Boolean = false,
)

data class ProductionCapacityItem(
    val label: String,
    val buildableUnits: Int,
    val limitingMaterials: List<String> = emptyList(),
)

data class MaterialPriceSummary(
    val material: Material,
    val priceInfo: MaterialPriceInfo?,
    val hikeAlert: PriceHikeAlert?,
)

data class NewRecipeIngredientDraft(
    val name: String,
    val kind: MaterialKind,
    val qty: Double,
    val unit: String,
    val unitPrice: Double?,
    val existingMaterialId: String? = null,
)

data class ProductionUiState(
    val hasBusinessBook: Boolean = false,
    val businessBook: Book? = null,
    val selectedTab: ProductionTab = ProductionTab.HPP,
    val selectedProductId: String? = null,
    val searchQuery: String = "",
    val listSort: ProductionListSort = ProductionListSort.DEFAULT,
    val policy: HppPricePolicy = HppPricePolicy.LATEST,
    val materials: List<Material> = emptyList(),
    val products: List<Product> = emptyList(),
    val variants: List<SaleVariant> = emptyList(),
    val recipeItems: List<RecipeItem> = emptyList(),
    val businessWallets: List<Wallet> = emptyList(),
    val allVariantIdsOrdered: List<String> = emptyList(),
    val variantHpps: List<VariantHppResult> = emptyList(),
    val allMaterialStocks: List<MaterialStockStatus> = emptyList(),
    val materialStocks: List<MaterialStockStatus> = emptyList(),
    val capacityItems: List<ProductionCapacityItem> = emptyList(),
    val preOrderPlanning: id.kasaku.app.domain.production.PreOrderPlanningSummary? = null,
    val priceHikes: List<PriceHikeAlert> = emptyList(),
    val materialPrices: List<MaterialPriceSummary> = emptyList(),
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
    private val selectedProductFilter = MutableStateFlow<String?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val listSortFlow = MutableStateFlow(ProductionListSort.DEFAULT)
    private val statusFlow = MutableStateFlow<ProductionStatus?>(null)

    private data class UiControls(
        val tab: ProductionTab,
        val selectedProductId: String?,
        val searchQuery: String,
        val listSort: ProductionListSort,
        val status: ProductionStatus?,
    )

    private val uiControlsFlow = combine(
        selectedTab,
        selectedProductFilter,
        searchQueryFlow,
        listSortFlow,
        statusFlow,
    ) { tab, prodId, query, listSort, status ->
        UiControls(tab, prodId, query, listSort, status)
    }

    fun cycleListSort() {
        listSortFlow.value = when (listSortFlow.value) {
            ProductionListSort.DEFAULT -> ProductionListSort.NEWEST
            ProductionListSort.NEWEST -> ProductionListSort.OLDEST
            ProductionListSort.OLDEST -> ProductionListSort.DEFAULT
        }
    }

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
        uiControlsFlow,
        appPreferenceStore.hppVariantOrder,
    ) { ledger, catalog, controls, variantOrder ->
        val tab = controls.tab
        val status = controls.status
        val bizBook = ledger.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS }
        if (bizBook == null) {
            return@combine ProductionUiState(
                hasBusinessBook = false,
                selectedTab = tab,
                searchQuery = controls.searchQuery,
                status = status,
                isLoading = false,
            )
        }

        val bizMaterials = ledger.materials.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizProducts = catalog.products
            .filter { it.deletedAt == null && it.bookId == bizBook.id }
            .sortedWith(
                compareBy<Product> { prod ->
                    val low = prod.name.lowercase()
                    when {
                        low.contains("lapis") -> 0
                        low.contains("kastengel") -> 1
                        low.contains("nastar") -> 2
                        else -> 3
                    }
                }.thenBy { it.name.lowercase() },
            )
        val bizVariants = catalog.variants.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizRecipes = catalog.recipeItems.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizOrders = catalog.orders.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizTxs = ledger.transactions.filter { it.deletedAt == null && it.bookId == bizBook.id }
        val bizWallets = ledger.wallets.filter { it.deletedAt == null && !it.isArchived && it.bookId == bizBook.id }
        val policy = bizBook.hppPricePolicy

        val activeProductFilter = controls.selectedProductId?.takeIf { id ->
            bizProducts.any { it.id == id }
        }
        val query = controls.searchQuery
        val q = query.trim().lowercase()

        val prices = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = bizMaterials,
            purchaseItems = ledger.purchaseItems,
            transactions = bizTxs,
            policy = policy,
        )
        val materialsById = bizMaterials.associateBy { it.id }
        val productsById = bizProducts.associateBy { it.id }
        val orderIndexById = variantOrder.withIndex().associate { (idx, id) -> id to idx }
        val allVariantHpps = bizVariants.map { variant ->
            HppAndStockCalculator.computeVariantHpp(variant, bizRecipes, materialsById, prices)
        }.sortedWith(compareBy { orderIndexById[it.variantId] ?: Int.MAX_VALUE })

        val filteredVariantHpps = allVariantHpps.filter { vHpp ->
            val matchesProduct = activeProductFilter == null || vHpp.productId == activeProductFilter
            val prodName = productsById[vHpp.productId]?.name.orEmpty().lowercase()
            val matchesSearch = q.isEmpty() ||
                vHpp.variantName.lowercase().contains(q) ||
                prodName.contains(q) ||
                vHpp.lines.any { line -> line.materialName.lowercase().contains(q) }
            matchesProduct && matchesSearch
        }

        val allStocks = HppAndStockCalculator.computeMaterialStocks(
            materials = bizMaterials,
            purchaseItems = ledger.purchaseItems,
            transactions = bizTxs,
            orders = bizOrders,
            variants = bizVariants,
            recipeItems = bizRecipes,
            priceByMaterial = prices,
        )

        val productMaterialIds: Set<String>? = activeProductFilter?.let { pid ->
            bizRecipes.filter { it.productId == pid }.mapTo(mutableSetOf()) { it.materialId }
        }

        fun matchesMaterialFilter(mat: Material): Boolean {
            if (mat.kind == MaterialKind.UTILITY) return false
            if (productMaterialIds != null && mat.id !in productMaterialIds) return false
            if (q.isNotEmpty()) {
                val hitName = mat.name.lowercase().contains(q)
                val hitAlias = mat.aliases.any { it.lowercase().contains(q) }
                if (!hitName && !hitAlias) return false
            }
            return true
        }

        val physicalAllStocks = allStocks.filter { it.material.kind != MaterialKind.UTILITY }
        val filteredStocks = physicalAllStocks
            .filter { matchesMaterialFilter(it.material) }
            .let { list ->
                when (controls.listSort) {
                    ProductionListSort.DEFAULT -> list.sortedWith(
                        compareByDescending<MaterialStockStatus> { it.isLowStock || it.remainingQty <= 0.0 }
                            .thenBy { it.material.name.lowercase() },
                    )
                    ProductionListSort.NEWEST -> list.sortedWith(
                        compareByDescending<MaterialStockStatus> { it.material.updatedAt }
                            .thenByDescending { it.priceInfo?.lastPurchasedAtMillis ?: 0L },
                    )
                    ProductionListSort.OLDEST -> list.sortedWith(
                        compareBy<MaterialStockStatus> { it.material.updatedAt }
                            .thenBy { it.priceInfo?.lastPurchasedAtMillis ?: Long.MAX_VALUE },
                    )
                }
            }

        val allHikes = HppAndStockCalculator.computePriceHikes(bizMaterials, prices)
        val hikeByMatId = allHikes.associateBy { it.material.id }
        val filteredHikes = allHikes.filter { matchesMaterialFilter(it.material) }

        val filteredMaterialPrices = bizMaterials
            .filter { matchesMaterialFilter(it) }
            .map { mat ->
                MaterialPriceSummary(
                    material = mat,
                    priceInfo = prices[mat.id],
                    hikeAlert = hikeByMatId[mat.id],
                )
            }
            .let { list ->
                when (controls.listSort) {
                    ProductionListSort.DEFAULT -> list.sortedWith(
                        compareByDescending<MaterialPriceSummary> { it.hikeAlert != null }
                            .thenByDescending { it.hikeAlert?.changePercent ?: 0.0 }
                            .thenBy { it.material.name.lowercase() },
                    )
                    ProductionListSort.NEWEST -> list.sortedWith(
                        compareByDescending<MaterialPriceSummary> { it.priceInfo?.lastPurchasedAtMillis ?: it.material.updatedAt }
                            .thenByDescending { it.material.updatedAt },
                    )
                    ProductionListSort.OLDEST -> list.sortedWith(
                        compareBy<MaterialPriceSummary> { it.priceInfo?.lastPurchasedAtMillis ?: it.material.updatedAt }
                            .thenBy { it.material.updatedAt },
                    )
                }
            }

        val stocksByMatId = allStocks.associateBy { it.material.id }
        val capacityProducts = if (activeProductFilter != null) {
            bizProducts.filter { it.id == activeProductFilter }
        } else {
            bizProducts
        }
        val capacityItems = buildList {
            fun addCap(label: String, productId: String, factor: Double, variantId: String? = null) {
                val units = HppAndStockCalculator.computeBuildableUnits(
                    recipeItems = bizRecipes,
                    stocksByMaterialId = stocksByMatId,
                    productId = productId,
                    portionFactor = factor,
                    variantId = variantId,
                ) ?: return
                val limiting = if (units == 0) {
                    HppAndStockCalculator.computeLimitingMaterials(
                        recipeItems = bizRecipes,
                        stocksByMaterialId = stocksByMatId,
                        productId = productId,
                        portionFactor = factor,
                        variantId = variantId,
                    )
                } else {
                    emptyList()
                }
                add(ProductionCapacityItem(label, units, limiting))
            }

            for (prod in capacityProducts) {
                val prodVars = bizVariants.filter { it.productId == prod.id && it.portionFactor > 0.0 }
                if (prod.name.contains("lapis", ignoreCase = true)) {
                    val vFull = prodVars.firstOrNull { it.portionFactor >= 1.9 }
                    val vHalf = prodVars.firstOrNull { it.portionFactor in 0.9..1.1 }
                    val vQuarter = prodVars.firstOrNull { it.portionFactor in 0.4..0.6 }
                    addCap("Full Loyang (20x20x4)", prod.id, 2.0, vFull?.id)
                    addCap("Setengah Loyang (20x10x4)", prod.id, 1.0, vHalf?.id)
                    addCap("Seperempat Loyang (10x10x4)", prod.id, 0.5, vQuarter?.id)
                } else if (prodVars.isNotEmpty()) {
                    for (v in prodVars) {
                        addCap(v.name, prod.id, v.portionFactor, v.id)
                    }
                } else {
                    addCap(prod.name, prod.id, 1.0, null)
                }
            }
        }

        val preOrderPlanning = id.kasaku.app.domain.production.OrderPlanningHelper.computePreOrderPlanning(
            orders = bizOrders,
            variants = bizVariants,
            recipes = bizRecipes,
            materials = bizMaterials,
            stocks = allStocks,
        )

        ProductionUiState(
            hasBusinessBook = true,
            businessBook = bizBook,
            selectedTab = tab,
            selectedProductId = activeProductFilter,
            searchQuery = query,
            listSort = controls.listSort,
            policy = policy,
            materials = bizMaterials,
            products = bizProducts,
            variants = bizVariants,
            recipeItems = bizRecipes,
            businessWallets = bizWallets,
            allVariantIdsOrdered = allVariantHpps.map { it.variantId },
            variantHpps = filteredVariantHpps,
            allMaterialStocks = physicalAllStocks,
            materialStocks = filteredStocks,
            capacityItems = capacityItems,
            preOrderPlanning = preOrderPlanning,
            priceHikes = filteredHikes,
            materialPrices = filteredMaterialPrices,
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

    fun selectProductFilter(productId: String?) {
        selectedProductFilter.value = productId
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun clearStatus() {
        statusFlow.value = null
    }

    fun updateVariantOrder(orderedVariantIds: List<String>) {
        val fullOrder = uiState.value.allVariantIdsOrdered
        val visibleSet = orderedVariantIds.toSet()
        val mergedOrder = if (fullOrder.isEmpty() || visibleSet.size >= fullOrder.size) {
            orderedVariantIds
        } else {
            val iter = orderedVariantIds.iterator()
            fullOrder.map { id ->
                if (id in visibleSet && iter.hasNext()) iter.next() else id
            }
        }
        viewModelScope.launch {
            runCatching {
                appPreferenceStore.setHppVariantOrder(mergedOrder)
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
        stockAdjustment: Double?,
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
            stockAdjustment = stockAdjustment ?: existing?.stockAdjustment ?: 0.0,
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

    fun applyStockOpname(
        stock: MaterialStockStatus,
        newAdjustment: Double,
        toastText: String,
    ) {
        val now = clock.millis()
        val cleanAdj = kotlin.math.round(newAdjustment * 1000.0) / 1000.0
        val updated = stock.material.copy(
            stockAdjustment = cleanAdj,
            updatedAt = now,
        )
        viewModelScope.launch {
            runCatching { repository.upsertMaterial(updated) }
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

    fun deleteProduct(productId: String, toastText: String) {
        val now = clock.millis()
        viewModelScope.launch {
            runCatching { repository.softDeleteProductWithChildren(productId, now) }
                .onSuccess {
                    if (selectedProductFilter.value == productId) {
                        selectedProductFilter.value = null
                    }
                    statusFlow.value = ProductionStatus(toastText)
                }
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

    fun addOrUpdateUtilityCost(
        productId: String,
        variantId: String?,
        utilityName: String,
        costPerUnit: Long,
        toastText: String,
    ) {
        val book = uiState.value.businessBook ?: return
        val cleanName = utilityName.trim()
        if (cleanName.isBlank() || costPerUnit <= 0L) return
        val now = clock.millis()
        viewModelScope.launch {
            runCatching {
                val existingMat = uiState.value.materials.firstOrNull {
                    it.name.trim().equals(cleanName, ignoreCase = true)
                }
                val mat = if (existingMat != null) {
                    val updated = existingMat.copy(
                        kind = if (existingMat.kind == MaterialKind.OTHER) MaterialKind.OTHER else MaterialKind.UTILITY,
                        baseUnit = existingMat.baseUnit.ifBlank { "porsi" },
                        manualHighestUnitPrice = costPerUnit.toDouble(),
                        updatedAt = now,
                    )
                    repository.upsertMaterial(updated)
                    updated
                } else {
                    val created = Material(
                        id = UUID.randomUUID().toString(),
                        bookId = book.id,
                        name = cleanName,
                        kind = MaterialKind.UTILITY,
                        baseUnit = "porsi",
                        manualHighestUnitPrice = costPerUnit.toDouble(),
                        createdAt = now,
                        updatedAt = now,
                    )
                    repository.upsertMaterial(created)
                    created
                }
                val existingRec = uiState.value.recipeItems.firstOrNull {
                    it.productId == productId && it.variantId == variantId && it.materialId == mat.id
                }
                val recipe = RecipeItem(
                    id = existingRec?.id ?: UUID.randomUUID().toString(),
                    bookId = book.id,
                    productId = productId,
                    variantId = variantId,
                    materialId = mat.id,
                    qtyPerBasePortion = 1.0,
                    unit = mat.baseUnit.ifBlank { "porsi" },
                    createdAt = existingRec?.createdAt ?: now,
                    updatedAt = now,
                )
                repository.upsertRecipeItem(recipe)
            }.onSuccess {
                statusFlow.value = ProductionStatus(toastText)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
            }
        }
    }

    fun addRecipeItemWithInlineMaterial(
        productId: String,
        variantId: String?,
        existingMaterialId: String?,
        newMaterialName: String,
        newMaterialKind: MaterialKind,
        newMaterialUnitPrice: Double?,
        qty: Double,
        unit: String,
        toastText: String,
    ) {
        val book = uiState.value.businessBook ?: return
        if (productId.isBlank() || qty <= 0.0) return
        val cleanUnit = unit.trim().ifEmpty { "gram" }
        val now = clock.millis()
        viewModelScope.launch {
            runCatching {
                val resolvedMaterialId = if (!existingMaterialId.isNullOrBlank()) {
                    existingMaterialId
                } else {
                    val cleanName = newMaterialName.trim()
                    if (cleanName.isBlank()) return@runCatching
                    val matched = uiState.value.materials.firstOrNull {
                        it.name.trim().equals(cleanName, ignoreCase = true)
                    }
                    if (matched != null) {
                        if (newMaterialUnitPrice != null && newMaterialUnitPrice > 0.0 && (matched.manualHighestUnitPrice == null || matched.manualHighestUnitPrice <= 0.0)) {
                            repository.upsertMaterial(
                                matched.copy(manualHighestUnitPrice = newMaterialUnitPrice, updatedAt = now),
                            )
                        }
                        matched.id
                    } else {
                        val created = Material(
                            id = UUID.randomUUID().toString(),
                            bookId = book.id,
                            name = cleanName,
                            kind = newMaterialKind,
                            baseUnit = cleanUnit,
                            manualHighestUnitPrice = newMaterialUnitPrice?.takeIf { it > 0.0 },
                            createdAt = now,
                            updatedAt = now,
                        )
                        repository.upsertMaterial(created)
                        created.id
                    }
                }
                val item = RecipeItem(
                    id = UUID.randomUUID().toString(),
                    bookId = book.id,
                    productId = productId,
                    variantId = variantId,
                    materialId = resolvedMaterialId,
                    qtyPerBasePortion = qty,
                    unit = cleanUnit,
                    createdAt = now,
                    updatedAt = now,
                )
                repository.upsertRecipeItem(item)
            }.onSuccess {
                statusFlow.value = ProductionStatus(toastText)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                statusFlow.value = ProductionStatus(e.message ?: "Error", isError = true)
            }
        }
    }

    fun createProductWithRecipe(
        productName: String,
        variantName: String,
        sellingPrice: Long,
        portionFactor: Double,
        items: List<NewRecipeIngredientDraft>,
        toastText: String,
    ) {
        val book = uiState.value.businessBook ?: return
        val cleanProductName = productName.trim()
        val cleanVariantName = variantName.trim().ifEmpty { cleanProductName }
        if (cleanProductName.isBlank()) return
        val cleanPortion = portionFactor.takeIf { it > 0.0 } ?: 1.0
        val now = clock.millis()
        viewModelScope.launch {
            runCatching {
                val product = uiState.value.products.firstOrNull {
                    it.name.trim().equals(cleanProductName, ignoreCase = true)
                } ?: Product(
                    id = UUID.randomUUID().toString(),
                    bookId = book.id,
                    name = cleanProductName,
                    createdAt = now,
                    updatedAt = now,
                ).also { repository.upsertProduct(it) }

                val variant = SaleVariant(
                    id = UUID.randomUUID().toString(),
                    bookId = book.id,
                    productId = product.id,
                    name = cleanVariantName,
                    price = sellingPrice.coerceAtLeast(0L),
                    portionFactor = cleanPortion,
                    createdAt = now,
                    updatedAt = now,
                )
                repository.upsertSaleVariant(variant)
                selectedProductFilter.value = product.id

                val knownMats = uiState.value.materials.toMutableList()
                for (draft in items) {
                    val cleanName = draft.name.trim()
                    if (draft.qty <= 0.0 || (cleanName.isBlank() && draft.existingMaterialId.isNullOrBlank())) continue
                    val cleanUnit = draft.unit.trim().ifEmpty { if (draft.kind == MaterialKind.UTILITY) "porsi" else "gram" }
                    val existing = draft.existingMaterialId?.let { id -> knownMats.firstOrNull { it.id == id } }
                        ?: knownMats.firstOrNull { it.name.trim().equals(cleanName, ignoreCase = true) }
                    val mat = if (existing != null) {
                        if (draft.unitPrice != null && draft.unitPrice > 0.0 && (existing.manualHighestUnitPrice == null || existing.manualHighestUnitPrice <= 0.0)) {
                            val updated = existing.copy(manualHighestUnitPrice = draft.unitPrice, updatedAt = now)
                            repository.upsertMaterial(updated)
                            updated
                        } else {
                            existing
                        }
                    } else {
                        val created = Material(
                            id = UUID.randomUUID().toString(),
                            bookId = book.id,
                            name = cleanName,
                            kind = draft.kind,
                            baseUnit = cleanUnit,
                            manualHighestUnitPrice = draft.unitPrice?.takeIf { it > 0.0 },
                            createdAt = now,
                            updatedAt = now,
                        )
                        repository.upsertMaterial(created)
                        knownMats += created
                        created
                    }
                    repository.upsertRecipeItem(
                        RecipeItem(
                            id = UUID.randomUUID().toString(),
                            bookId = book.id,
                            productId = product.id,
                            variantId = null,
                            materialId = mat.id,
                            qtyPerBasePortion = draft.qty,
                            unit = cleanUnit,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                }
            }.onSuccess {
                statusFlow.value = ProductionStatus(toastText)
            }.onFailure { e ->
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
