package id.kasaku.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.BusinessSummary
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.CategoryBreakdown
import id.kasaku.app.domain.model.EquipmentCapitalSummary
import id.kasaku.app.domain.model.FundingPocket
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MonthlySummary
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.domain.production.HppAndStockCalculator
import id.kasaku.app.ui.components.IndonesianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject

data class DailyExpenseBar(
    val date: LocalDate,
    val dayLabel: String,
    val amount: Long,
    val isToday: Boolean,
)

data class PartnerSplitItem(
    val partnerId: String,
    val name: String,
    val isSelf: Boolean,
    val shareBps: Int,
    val capitalRight: Long,
    val profitEarned: Long = 0L,
    val profitWithdrawn: Long = 0L,
    val profitShare: Long,
)

data class HomeTransactionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Long,
    val type: TxType,
    val status: TxStatus,
    val capitalEffect: CapitalEffect,
    val categoryIconKey: String,
    val categoryColorKey: String,
    val categoryName: String,
    val occurredAtMillis: Long,
    val dateLabel: String,
    val merchant: String = "",
    val sourceWalletName: String = "",
    val destWalletName: String? = null,
    val note: String = "",
    val hasCategory: Boolean = true,
)

data class HomeUiState(
    val selectedBookKind: BookKind = BookKind.PERSONAL,
    val currentMonth: YearMonth = YearMonth.now(DefaultLedgerCalculator.JAKARTA_ZONE),
    val monthLabel: String = "",
    val draftCount: Int = 0,
    val personalBookName: String = "Pribadi",
    val primaryPersonalWalletName: String = "Dompet",
    val hasPersonalWallets: Boolean = false,
    val primaryPersonalWalletBalance: Long = 0L,
    val totalPersonalBalance: Long = 0L,
    val personalSummary: MonthlySummary? = null,
    val dailyExpenseBars: List<DailyExpenseBar> = emptyList(),
    val topPersonalCategories: List<CategoryBreakdown> = emptyList(),
    val recentPersonalTransactions: List<HomeTransactionItem> = emptyList(),
    val hasBusinessBook: Boolean = false,
    val businessBookName: String = "",
    val businessWalletLabel: String = "",
    val hasBusinessWallets: Boolean = false,
    val businessSummary: BusinessSummary? = null,
    val equipmentCapital: EquipmentCapitalSummary? = null,
    val businessBookId: String = "",
    val businessOperatingPool: Long = 0L,
    val canQuickTopUpCapital: Boolean = false,
    val businessWallets: List<Wallet> = emptyList(),
    val personalWallets: List<Wallet> = emptyList(),
    val partnerSplits: List<PartnerSplitItem> = emptyList(),
    val recentBusinessTransactions: List<HomeTransactionItem> = emptyList(),
    val personalExpensesByCategory: Map<String, List<HomeTransactionItem>> = emptyMap(),
    val businessExpensesByCategory: Map<String, List<HomeTransactionItem>> = emptyMap(),
    val personalBudgets: List<id.kasaku.app.domain.ledger.BudgetStatusItem> = emptyList(),
    val businessBudgets: List<id.kasaku.app.domain.ledger.BudgetStatusItem> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class HomeViewModel(
    private val repository: KasakuRepository,
    private val ledgerCalculator: LedgerCalculator,
    private val clock: Clock,
) : ViewModel() {

    @Inject
    constructor(
        repository: KasakuRepository,
        ledgerCalculator: LedgerCalculator,
    ) : this(
        repository = repository,
        ledgerCalculator = ledgerCalculator,
        clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE),
    )

    private val selectedBookKind = MutableStateFlow(BookKind.PERSONAL)

    private data class LedgerCoreData(
        val books: List<Book>,
        val wallets: List<Wallet>,
        val partners: List<Partner>,
        val categories: List<Category>,
        val transactions: List<Transaction>,
    )

    private data class BusinessDetailData(
        val purchaseItems: List<PurchaseItem>,
        val materials: List<Material>,
        val orders: List<Order>,
        val draftCount: Int,
        val variants: List<SaleVariant>,
        val recipeItems: List<RecipeItem>,
        val budgets: List<id.kasaku.app.domain.model.Budget> = emptyList(),
    )

    private val coreDataFlow = combine(
        repository.observeBooks(),
        repository.observeWallets(),
        repository.observePartners(),
        repository.observeCategories(),
        repository.observeTransactions(),
    ) { books, wallets, partners, categories, transactions ->
        LedgerCoreData(books, wallets, partners, categories, transactions)
    }

    private val catalogDataFlow = combine(
        repository.observeSaleVariants(),
        repository.observeRecipeItems(),
        repository.observeBudgets(),
    ) { variants, recipes, budgets -> Triple(variants, recipes, budgets) }

    private val businessDetailFlow = combine(
        repository.observePurchaseItems(),
        repository.observeMaterials(),
        repository.observeOrders(),
        repository.observeDraftCount(),
        catalogDataFlow,
    ) { purchaseItems, materials, orders, draftCount, (variants, recipes, budgets) ->
        BusinessDetailData(purchaseItems, materials, orders, draftCount, variants, recipes, budgets)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        selectedBookKind,
        coreDataFlow,
        businessDetailFlow,
    ) { bookKind, core, detail ->
        buildUiState(bookKind, core, detail)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = HomeUiState(
            currentMonth = YearMonth.now(clock.withZone(DefaultLedgerCalculator.JAKARTA_ZONE)),
            monthLabel = IndonesianFormatters.formatMonthYear(
                YearMonth.now(clock.withZone(DefaultLedgerCalculator.JAKARTA_ZONE)),
            ),
        ),
    )

    private var latestCore: LedgerCoreData? = null

    fun selectBookKind(kind: BookKind) {
        selectedBookKind.value = kind
    }

    fun saveEquipmentCapitalConfig(targetAmount: Long, refillPercent: Int) {
        val core = latestCore ?: return
        val bizBook = core.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS } ?: return
        val cleanTarget = targetAmount.coerceAtLeast(0L)
        val cleanBps = (refillPercent.coerceIn(0, 100) * 100)
        viewModelScope.launch {
            try {
                repository.upsertBook(
                    bizBook.copy(
                        equipmentCapitalTarget = cleanTarget,
                        capitalRefillBps = cleanBps,
                        updatedAt = clock.millis(),
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun quickTopUpCapital(amount: Long, note: String) {
        if (amount <= 0L) return
        val core = latestCore ?: return
        val personalBook = core.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.PERSONAL } ?: return
        val bizBook = core.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS } ?: return
        val personalWallet = core.wallets.firstOrNull { it.deletedAt == null && !it.isArchived && it.bookId == personalBook.id } ?: return
        val bizWallet = core.wallets.firstOrNull { it.deletedAt == null && !it.isArchived && it.bookId == bizBook.id } ?: return
        val selfPartner = core.partners.firstOrNull { it.deletedAt == null && it.bookId == bizBook.id && it.isSelf }
            ?: core.partners.firstOrNull { it.deletedAt == null && it.bookId == bizBook.id }
        val now = clock.millis()
        viewModelScope.launch {
            try {
                repository.upsertTransaction(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        type = TxType.TRANSFER,
                        status = TxStatus.CONFIRMED,
                        source = TxSource.MANUAL,
                        walletId = personalWallet.id,
                        toWalletId = bizWallet.id,
                        bookId = personalBook.id,
                        amount = amount,
                        occurredAtMillis = now,
                        merchant = bizBook.name,
                        note = note.trim().ifBlank { "Top-up Capital / Peralatan" },
                        capitalEffect = CapitalEffect.CAPITAL_IN,
                        fundingPocket = FundingPocket.CAPITAL,
                        partnerId = selfPartner?.id,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun recordProfitWithdrawal(
        partnerId: String,
        amount: Long,
        sourceWalletId: String,
        destWalletId: String?,
        note: String = "",
    ) {
        if (amount <= 0L || partnerId.isBlank() || sourceWalletId.isBlank()) return
        val core = latestCore ?: return
        val bizBook = core.books.firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS } ?: return
        val partner = core.partners.firstOrNull { it.deletedAt == null && it.id == partnerId } ?: return
        val resolvedDest = destWalletId?.takeIf { it.isNotBlank() && it != sourceWalletId }
        val now = clock.millis()
        val cleanNote = note.trim().ifBlank { "Tarik Bagi Untung - ${partner.name}" }
        viewModelScope.launch {
            try {
                repository.upsertTransaction(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        type = TxType.TRANSFER,
                        status = TxStatus.CONFIRMED,
                        source = TxSource.MANUAL,
                        walletId = sourceWalletId,
                        toWalletId = resolvedDest,
                        bookId = bizBook.id,
                        amount = amount,
                        occurredAtMillis = now,
                        merchant = "Bagi Untung - ${partner.name}",
                        note = cleanNote,
                        capitalEffect = CapitalEffect.PROFIT_SHARE,
                        fundingPocket = FundingPocket.OPERATING,
                        partnerId = partner.id,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun buildUiState(
        selectedKind: BookKind,
        core: LedgerCoreData,
        detail: BusinessDetailData,
    ): HomeUiState {
        latestCore = core
        val jakartaClock = clock.withZone(DefaultLedgerCalculator.JAKARTA_ZONE)
        val today = LocalDate.now(jakartaClock)
        val currentMonth = YearMonth.from(today)
        val monthLabel = IndonesianFormatters.formatMonthYear(currentMonth)

        val activeBooks = core.books.filter { it.deletedAt == null }
        val activeWallets = core.wallets.filter { it.deletedAt == null && !it.isArchived }
        val activePartners = core.partners.filter { it.deletedAt == null }
        val activeCategories = core.categories.filter { it.deletedAt == null }
        val activeTxs = core.transactions.filter { it.deletedAt == null }

        val personalBook = activeBooks.firstOrNull { it.kind == BookKind.PERSONAL }
        val businessBook = activeBooks.firstOrNull { it.kind == BookKind.BUSINESS }

        val walletsById = activeWallets.associateBy { it.id }
        val categoriesById = activeCategories.associateBy { it.id }

        // Personal summary & widgets
        val personalWallets = if (personalBook != null) {
            activeWallets.filter { it.bookId == personalBook.id }
        } else {
            emptyList()
        }
        val personalWalletIds = personalWallets.mapTo(HashSet()) { it.id }
        val primaryPersonalWallet = personalWallets.firstOrNull()
        val personalWalletLabel = formatWalletBadgeLabel(personalWallets)
        val primaryPersonalBalance = primaryPersonalWallet?.let {
            ledgerCalculator.walletBalance(it, activeTxs)
        } ?: 0L
        val totalPersonalBalance = personalWallets.sumOf {
            ledgerCalculator.walletBalance(it, activeTxs)
        }

        val personalSummary = personalBook?.let {
            ledgerCalculator.monthlySummary(
                bookId = it.id,
                month = currentMonth,
                transactions = activeTxs,
                categories = activeCategories,
            )
        }

        val dailyExpenseBars = build7DayExpenseBars(
            today = today,
            personalBookId = personalBook?.id,
            transactions = activeTxs,
        )

        val recentPersonalTransactions = if (personalBook != null) {
            activeTxs
                .filter { tx ->
                    tx.status == TxStatus.CONFIRMED &&
                        (
                            tx.bookId == personalBook.id ||
                                (tx.type == TxType.TRANSFER && (tx.walletId in personalWalletIds || tx.toWalletId in personalWalletIds))
                            )
                }
                .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })
                .take(8)
                .map { toHomeTxItem(it, walletsById, categoriesById) }
        } else {
            emptyList()
        }

        // Business summary & widgets
        val businessWallets = if (businessBook != null) {
            activeWallets.filter { it.bookId == businessBook.id }
        } else {
            emptyList()
        }
        val businessWalletIds = businessWallets.mapTo(HashSet()) { it.id }
        val businessWalletLabel = formatWalletBadgeLabel(businessWallets)

        val businessSummary = businessBook?.let {
            ledgerCalculator.businessSummary(
                bookId = it.id,
                month = currentMonth,
                wallets = core.wallets,
                partners = activePartners,
                transactions = activeTxs,
                orders = detail.orders,
                categories = activeCategories,
                purchaseItems = detail.purchaseItems,
                materials = detail.materials,
            )
        }

        val equipmentCapital = if (businessBook != null && businessSummary != null) {
            val bizMaterials = detail.materials.filter { it.deletedAt == null && it.bookId == businessBook.id }
            val bizMaterialsById = bizMaterials.associateBy { it.id }
            val bizVariants = detail.variants.filter { it.deletedAt == null && it.bookId == businessBook.id }
            val bizVariantsById = bizVariants.associateBy { it.id }
            val bizRecipes = detail.recipeItems.filter { it.deletedAt == null && it.bookId == businessBook.id }
            val unitPrices = HppAndStockCalculator.computeMaterialUnitPrices(
                materials = bizMaterials,
                purchaseItems = detail.purchaseItems.filter { it.deletedAt == null },
                transactions = activeTxs.filter { it.bookId == businessBook.id },
                policy = businessBook.hppPricePolicy,
            )
            val variantHppMap = bizVariants.associate { v ->
                v.id to HppAndStockCalculator.computeVariantHpp(v, bizRecipes, bizMaterialsById, unitPrices).totalHpp
            }
            val orderHppByOrderId = detail.orders
                .filter { it.deletedAt == null && it.bookId == businessBook.id }
                .associate { ord ->
                    val perUnitHpp = variantHppMap[ord.variantId]
                        ?: bizVariantsById[ord.variantId]?.let { v ->
                            HppAndStockCalculator.computeVariantHpp(v, bizRecipes, bizMaterialsById, unitPrices).totalHpp
                        } ?: 0L
                    ord.id to (perUnitHpp * ord.qty.toLong())
                }
            DefaultLedgerCalculator.computeEquipmentCapitalSummary(
                book = businessBook,
                wallets = core.wallets,
                transactions = activeTxs,
                orderHppByOrderId = orderHppByOrderId,
            )
        } else {
            null
        }
        val businessOperatingPool = if (businessSummary != null && equipmentCapital != null) {
            val protectedProfit = businessSummary.surplus.coerceAtLeast(0L)
            (businessSummary.cashTotal - protectedProfit - equipmentCapital.balance).coerceAtLeast(0L)
        } else {
            0L
        }
        val canQuickTopUpCapital = personalWallets.isNotEmpty() && businessWallets.isNotEmpty()

        val partnerSplits = if (businessBook != null && businessSummary != null) {
            activePartners
                .filter { it.bookId == businessBook.id }
                .map { partner ->
                    PartnerSplitItem(
                        partnerId = partner.id,
                        name = partner.name,
                        isSelf = partner.isSelf,
                        shareBps = partner.shareBps,
                        capitalRight = businessSummary.capitalByPartner[partner.id] ?: partner.openingCapital,
                        profitEarned = businessSummary.profitEarnedByPartner[partner.id]
                            ?: (businessSummary.profitShares[partner.id] ?: 0L),
                        profitWithdrawn = businessSummary.profitWithdrawnByPartner[partner.id] ?: 0L,
                        profitShare = businessSummary.profitShares[partner.id] ?: 0L,
                    )
                }
        } else {
            emptyList()
        }

        val recentBusinessTransactions = if (businessBook != null) {
            activeTxs
                .filter { tx ->
                    tx.status == TxStatus.CONFIRMED &&
                        (
                            tx.bookId == businessBook.id ||
                                tx.walletId in businessWalletIds ||
                                (tx.toWalletId != null && tx.toWalletId in businessWalletIds)
                            )
                }
                .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })
                .take(8)
                .map { toHomeTxItem(it, walletsById, categoriesById) }
        } else {
            emptyList()
        }

        val personalExpensesByCategory = if (personalBook != null) {
            activeTxs
                .filter { tx ->
                    tx.status == TxStatus.CONFIRMED &&
                        tx.type == TxType.EXPENSE &&
                        tx.bookId == personalBook.id &&
                        YearMonth.from(Instant.ofEpochMilli(tx.occurredAtMillis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE)) == currentMonth
                }
                .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })
                .groupBy { it.categoryId ?: "__uncategorized__" }
                .mapValues { (_, list) -> list.map { toHomeTxItem(it, walletsById, categoriesById) } }
        } else {
            emptyMap()
        }

        val businessExpensesByCategory = if (businessBook != null) {
            activeTxs
                .filter { tx ->
                    tx.status == TxStatus.CONFIRMED &&
                        tx.type == TxType.EXPENSE &&
                        tx.bookId == businessBook.id &&
                        YearMonth.from(Instant.ofEpochMilli(tx.occurredAtMillis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE)) == currentMonth
                }
                .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.createdAt })
                .groupBy { it.categoryId ?: "__uncategorized__" }
                .mapValues { (_, list) -> list.map { toHomeTxItem(it, walletsById, categoriesById) } }
        } else {
            emptyMap()
        }

        val personalBudgets = if (personalBook != null) {
            id.kasaku.app.domain.ledger.BudgetCalculator.computeForMonth(
                bookId = personalBook.id,
                month = currentMonth,
                budgets = detail.budgets,
                transactions = activeTxs,
                categories = activeCategories,
            )
        } else {
            emptyList()
        }
        val businessBudgets = if (businessBook != null) {
            id.kasaku.app.domain.ledger.BudgetCalculator.computeForMonth(
                bookId = businessBook.id,
                month = currentMonth,
                budgets = detail.budgets,
                transactions = activeTxs,
                categories = activeCategories,
            )
        } else {
            emptyList()
        }

        return HomeUiState(
            selectedBookKind = selectedKind,
            currentMonth = currentMonth,
            monthLabel = monthLabel,
            draftCount = detail.draftCount,
            personalBookName = personalBook?.name ?: "Pribadi",
            primaryPersonalWalletName = personalWalletLabel,
            hasPersonalWallets = personalWallets.isNotEmpty(),
            primaryPersonalWalletBalance = primaryPersonalBalance,
            totalPersonalBalance = totalPersonalBalance,
            personalSummary = personalSummary,
            dailyExpenseBars = dailyExpenseBars,
            topPersonalCategories = personalSummary?.expenseByCategory?.take(4) ?: emptyList(),
            recentPersonalTransactions = recentPersonalTransactions,
            hasBusinessBook = businessBook != null,
            businessBookName = businessBook?.name ?: "",
            businessWalletLabel = businessWalletLabel,
            hasBusinessWallets = businessWallets.isNotEmpty(),
            businessSummary = businessSummary,
            equipmentCapital = equipmentCapital,
            businessBookId = businessBook?.id.orEmpty(),
            businessOperatingPool = businessOperatingPool,
            canQuickTopUpCapital = canQuickTopUpCapital,
            businessWallets = businessWallets,
            personalWallets = personalWallets,
            partnerSplits = partnerSplits,
            recentBusinessTransactions = recentBusinessTransactions,
            personalExpensesByCategory = personalExpensesByCategory,
            businessExpensesByCategory = businessExpensesByCategory,
            personalBudgets = personalBudgets,
            businessBudgets = businessBudgets,
            isLoading = false,
        )
    }

    private fun build7DayExpenseBars(
        today: LocalDate,
        personalBookId: String?,
        transactions: List<Transaction>,
    ): List<DailyExpenseBar> {
        val windowDates = (0L..6L).map { offset -> today.minusDays(6L - offset) }
        if (personalBookId == null) {
            return windowDates.map { date ->
                DailyExpenseBar(
                    date = date,
                    dayLabel = shortIndonesianDay(date.dayOfWeek),
                    amount = 0L,
                    isToday = date == today,
                )
            }
        }

        val startDate = windowDates.first()
        val totalsByDate = HashMap<LocalDate, Long>()
        for (tx in transactions) {
            if (tx.deletedAt != null || tx.status != TxStatus.CONFIRMED) continue
            if (tx.bookId != personalBookId || tx.type != TxType.EXPENSE) continue
            val txDate = Instant.ofEpochMilli(tx.occurredAtMillis)
                .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
                .toLocalDate()
            if (!txDate.isBefore(startDate) && !txDate.isAfter(today)) {
                totalsByDate[txDate] = (totalsByDate[txDate] ?: 0L) + tx.amount
            }
        }

        return windowDates.map { date ->
            DailyExpenseBar(
                date = date,
                dayLabel = shortIndonesianDay(date.dayOfWeek),
                amount = totalsByDate[date] ?: 0L,
                isToday = date == today,
            )
        }
    }

    private fun toHomeTxItem(
        tx: Transaction,
        walletsById: Map<String, Wallet>,
        categoriesById: Map<String, Category>,
    ): HomeTransactionItem {
        val category = tx.categoryId?.let { categoriesById[it] }
        val sourceWalletName = walletsById[tx.walletId]?.name ?: "Dompet"
        val destWalletName = tx.toWalletId?.let { walletsById[it]?.name }

        val title = when {
            tx.merchant.isNotBlank() -> tx.merchant
            tx.type == TxType.TRANSFER -> {
                if (destWalletName != null) "$sourceWalletName -> $destWalletName" else "Transfer"
            }
            category != null -> category.name
            tx.note.isNotBlank() -> tx.note
            else -> when (tx.type) {
                TxType.EXPENSE -> "Pengeluaran"
                TxType.INCOME -> "Pemasukan"
                TxType.TRANSFER -> "Transfer"
            }
        }

        val categoryName = when {
            tx.type == TxType.TRANSFER -> when (tx.capitalEffect) {
                CapitalEffect.CAPITAL_IN -> "Setor Modal"
                CapitalEffect.CAPITAL_OUT -> "Ambil Modal"
                CapitalEffect.PROFIT_SHARE -> "Bagi Untung"
                CapitalEffect.NONE -> "Transfer"
            }
            category != null -> category.name
            else -> "Tanpa Kategori"
        }

        val iconKey = when {
            tx.type == TxType.TRANSFER -> "wallet"
            category != null -> category.iconKey
            else -> "tag"
        }
        val colorKey = when {
            tx.type == TxType.TRANSFER -> when (tx.capitalEffect) {
                CapitalEffect.CAPITAL_IN -> "yellow"
                CapitalEffect.CAPITAL_OUT -> "periwinkle"
                CapitalEffect.PROFIT_SHARE -> "teal"
                CapitalEffect.NONE -> "periwinkle"
            }
            category != null -> category.colorKey
            else -> "yellow"
        }

        val dateLabel = IndonesianFormatters.formatShortDateTime(tx.occurredAtMillis)

        val subtitleParts = buildList {
            add(sourceWalletName)
            if (tx.type == TxType.TRANSFER && destWalletName != null) {
                add("ke $destWalletName")
            } else {
                add(categoryName)
            }
            if (tx.note.isNotBlank() && tx.note != title) {
                add(tx.note)
            }
        }

        return HomeTransactionItem(
            id = tx.id,
            title = title,
            subtitle = subtitleParts.joinToString(" · "),
            amount = tx.amount,
            type = tx.type,
            status = tx.status,
            capitalEffect = tx.capitalEffect,
            categoryIconKey = iconKey,
            categoryColorKey = colorKey,
            categoryName = categoryName,
            occurredAtMillis = tx.occurredAtMillis,
            dateLabel = dateLabel,
            merchant = tx.merchant,
            sourceWalletName = walletsById[tx.walletId]?.name.orEmpty(),
            destWalletName = destWalletName,
            note = tx.note,
            hasCategory = category != null,
        )
    }

    private fun formatWalletBadgeLabel(wallets: List<Wallet>): String = when {
        wallets.isEmpty() -> "Belum ada dompet"
        wallets.size == 1 -> wallets.first().name
        else -> "${wallets.first().name} +${wallets.size - 1}"
    }

    companion object {
        private fun shortIndonesianDay(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Sen"
            DayOfWeek.TUESDAY -> "Sel"
            DayOfWeek.WEDNESDAY -> "Rab"
            DayOfWeek.THURSDAY -> "Kam"
            DayOfWeek.FRIDAY -> "Jum"
            DayOfWeek.SATURDAY -> "Sab"
            DayOfWeek.SUNDAY -> "Min"
        }
    }
}
