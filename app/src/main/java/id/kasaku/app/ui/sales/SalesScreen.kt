package id.kasaku.app.ui.sales

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.ui.components.AnimatedRupiahText
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.ListFilterToolbar
import id.kasaku.app.ui.components.MemphisButton
import java.time.LocalDate
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisSquiggle
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme

@Composable
fun SalesScreen(
    onOpenSettings: () -> Unit,
    onOpenProduction: () -> Unit = {},
    openAddSheetInitially: Boolean = false,
    onConsumedInitialAdd: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SalesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf(false) }
    var showBulkSheet by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<SalesOrderItem?>(null) }

    LaunchedEffect(openAddSheetInitially, uiState.hasBusinessBook) {
        if (openAddSheetInitially && uiState.hasBusinessBook) {
            editingOrder = null
            showSheet = true
            onConsumedInitialAdd()
        }
    }

    SalesScreenContent(
        uiState = uiState,
        onSelectFilter = viewModel::selectFilter,
        onToggleMonthFilter = viewModel::toggleMonthFilter,
        onSearchQueryChange = viewModel::setSearchQuery,
        onDateRangeSelected = viewModel::setDateRange,
        onToggleSortOrder = viewModel::toggleSortOrder,
        onMarkProcessed = { orderId -> viewModel.markOrderProcessed(orderId) },
        onMarkDelivered = { orderId -> viewModel.markOrderDelivered(orderId) },
        onMarkPaid = { orderId -> viewModel.markOrderPaid(orderId) },
        onBulkAdvance = { ids -> viewModel.bulkAdvanceDeliveryStage(ids) },
        onBulkMarkPaid = { ids, walletId -> viewModel.bulkMarkPaid(ids, walletId) },
        onBulkDelete = { ids -> viewModel.bulkDeleteOrders(ids) },
        onAddOrderClick = {
            editingOrder = null
            showSheet = true
        },
        onBulkAddClick = { showBulkSheet = true },
        onEditOrderClick = { order ->
            editingOrder = order
            showSheet = true
        },
        onOpenSettings = onOpenSettings,
        onOpenProduction = onOpenProduction,
        onDismissError = viewModel::clearError,
        modifier = modifier,
    )

    if (showSheet) {
        SalesOrderBottomSheet(
            editingOrder = editingOrder,
            variants = uiState.variants,
            wallets = uiState.wallets,
            defaultWalletId = uiState.defaultBusinessWalletId,
            customerSuggestions = uiState.customerSummaries.map { it.displayName },
            onDismiss = {
                showSheet = false
                editingOrder = null
            },
            onSave = { buyer, variantId, qty, unitPrice, isPaid, walletId, note, dueAtMillis ->
                viewModel.saveOrder(
                    editingOrderId = editingOrder?.id,
                    buyer = buyer,
                    variantId = variantId,
                    qty = qty,
                    unitPrice = unitPrice,
                    isPaid = isPaid,
                    walletId = walletId,
                    occurredAtMillis = editingOrder?.occurredAtMillis ?: System.currentTimeMillis(),
                    note = note,
                    dueAtMillis = dueAtMillis,
                )
                showSheet = false
                editingOrder = null
            },
            onDelete = { orderId ->
                viewModel.deleteOrder(orderId)
                showSheet = false
                editingOrder = null
            },
        )
    }

    if (showBulkSheet) {
        BulkSalesOrderBottomSheet(
            variants = uiState.variants,
            wallets = uiState.wallets,
            defaultWalletId = uiState.defaultBusinessWalletId,
            onDismiss = { showBulkSheet = false },
            onSaveAll = { drafts, walletId ->
                viewModel.saveBulkOrders(drafts = drafts, walletId = walletId)
                showBulkSheet = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SalesScreenContent(
    uiState: SalesUiState,
    onSelectFilter: (SalesFilter) -> Unit,
    onToggleMonthFilter: () -> Unit,
    onSearchQueryChange: (String) -> Unit = {},
    onDateRangeSelected: (LocalDate?, LocalDate?) -> Unit = { _, _ -> },
    onToggleSortOrder: () -> Unit = {},
    onMarkProcessed: (String) -> Unit = {},
    onMarkDelivered: (String) -> Unit = {},
    onMarkPaid: (String) -> Unit,
    onBulkAdvance: (Set<String>) -> Unit = {},
    onBulkMarkPaid: (Set<String>, String?) -> Unit = { _, _ -> },
    onBulkDelete: (Set<String>) -> Unit = {},
    onAddOrderClick: () -> Unit,
    onBulkAddClick: () -> Unit = {},
    onEditOrderClick: (SalesOrderItem) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProduction: () -> Unit = {},
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
    val reducedMotion = rememberReducedMotion()
    val haptic = LocalHapticFeedback.current
    var isPaidArchiveExpanded by remember { mutableStateOf(false) }
    var isCustomersExpanded by remember { mutableStateOf(false) }
    var selectedOrderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showBulkPaidDialog by remember { mutableStateOf(false) }
    val isSelectionMode = selectedOrderIds.isNotEmpty()

    LaunchedEffect(uiState.orders) {
        val validIds = uiState.orders.map { it.id }.toSet()
        val pruned = selectedOrderIds.intersect(validIds)
        if (pruned.size != selectedOrderIds.size) {
            selectedOrderIds = pruned
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedOrderIds = emptySet()
    }

    val toggleSelection: (String) -> Unit = { id ->
        selectedOrderIds = if (id in selectedOrderIds) {
            selectedOrderIds - id
        } else {
            selectedOrderIds + id
        }
    }
    val startOrToggleSelection: (String) -> Unit = { id ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toggleSelection(id)
    }

    val displayError = when (uiState.errorCode) {
        SalesErrorCode.MISSING_WALLET_FOR_PAID -> strings.sales.errorMissingWalletForPaid
        SalesErrorCode.MARK_PAID_FAILED -> strings.sales.errorMarkPaidFailed
        SalesErrorCode.MARK_PROCESSED_FAILED -> strings.sales.errorProcessFailed
        SalesErrorCode.MARK_DELIVERED_FAILED ->
            uiState.errorMessage?.takeIf { it.isNotBlank() }
                ?: if (isId) "Gagal menandai pesanan sudah diantar." else "Failed to mark order as delivered."
        SalesErrorCode.MISSING_BUSINESS_BOOK -> strings.sales.errorMissingBusinessBook
        SalesErrorCode.BUYER_REQUIRED -> strings.sales.errorBuyerRequired
        SalesErrorCode.MIN_QTY -> strings.sales.errorMinQty
        SalesErrorCode.UNIT_PRICE_POSITIVE -> strings.sales.errorUnitPricePositive
        SalesErrorCode.MISSING_WALLET_ON_PAID_SAVE -> strings.sales.errorMissingWalletOnPaidSave
        SalesErrorCode.SAVE_FAILED -> uiState.errorMessage?.takeIf { it.isNotBlank() } ?: strings.sales.errorSaveFailed
        SalesErrorCode.DELETE_FAILED -> uiState.errorMessage?.takeIf { it.isNotBlank() } ?: strings.sales.errorDeleteFailed
        null -> uiState.errorMessage
    }
    val monthChipLabel = uiState.selectedMonth?.let {
        IndonesianFormatters.formatShortMonthYear(it, strings.language)
    } ?: strings.sales.allMonths
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = (if (isSelectionMode) 224.dp else 128.dp) + navBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        item(key = "sales_header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.sales.title,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                            maxLines = 1,
                        )
                        if (uiState.hasBusinessBook && uiState.businessBookName.isNotBlank()) {
                            Text(
                                text = uiState.businessBookName,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.mutedInk,
                            )
                        }
                    }
                    if (uiState.hasBusinessBook) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MemphisChip(
                                selected = true,
                                onClick = onOpenProduction,
                                label = strings.production.openFromSalesCta,
                                selectedColor = colors.teal,
                            )
                            MemphisChip(
                                selected = uiState.selectedMonth != null,
                                onClick = onToggleMonthFilter,
                                label = monthChipLabel,
                                selectedColor = colors.periwinkle,
                                unselectedColor = colors.surface,
                            )
                        }
                    }
                }
                MemphisSquiggle(
                    color = colors.teal,
                    amplitude = 3.dp,
                    wavelength = 18.dp,
                )
            }
        }

        if (displayError != null) {
            item(key = "sales_error") {
                MemphisCard(
                    containerColor = colors.coral,
                    contentColor = colors.onMemphisAccent,
                    cornerRadius = 14.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(12.dp),
                    onClick = onDismissError,
                ) {
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.onMemphisAccent,
                    )
                }
            }
        }

        if (!uiState.hasBusinessBook) {
            item(key = "sales_no_business") {
                MemphisCard(
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    accentStripeColor = colors.teal,
                    showDots = true,
                    dotsColor = colors.teal,
                    cornerRadius = 20.dp,
                ) {
                    Text(
                        text = strings.sales.noBusinessTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.sales.noBusinessSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedInk,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    MemphisButton(
                        onClick = onOpenSettings,
                        containerColor = colors.teal,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MemphisVectorIcon(
                            icon = MemphisIcon.Settings,
                            tint = colors.onMemphisAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.actionOpenSettings)
                    }
                }
            }
        } else {
            item(key = "sales_summary_strip") {
                SalesSummaryStrip(
                    paidTotal = uiState.paidTotal,
                    unpaidTotal = uiState.unpaidTotal,
                )
            }

            if (uiState.customerSummaries.isNotEmpty()) {
                item(key = "sales_customers_crm") {
                    MemphisCard(
                        containerColor = colors.surface,
                        contentColor = colors.ink,
                        accentStripeColor = colors.periwinkle,
                        cornerRadius = 16.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(12.dp),
                        onClick = { isCustomersExpanded = !isCustomersExpanded },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isId) {
                                    "Pelanggan (${uiState.customerSummaries.size})"
                                } else {
                                    "Customers (${uiState.customerSummaries.size})"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.ink,
                            )
                            MemphisVectorIcon(
                                icon = MemphisIcon.ChevronRight,
                                tint = colors.ink,
                                modifier = Modifier.size(16.dp).rotate(if (isCustomersExpanded) 90f else 0f),
                            )
                        }
                        AnimatedVisibility(visible = isCustomersExpanded) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                uiState.customerSummaries.take(15).forEach { c ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.background)
                                            .clickable { onSearchQueryChange(c.displayName) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = c.displayName,
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                color = colors.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val lastDate = IndonesianFormatters.formatShortDate(c.lastOrderAtMillis, strings.language)
                                            Text(
                                                text = if (isId) "${c.orderCount} pesanan · Terakhir $lastDate" else "${c.orderCount} orders · Last $lastDate",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.mutedInk,
                                            )
                                        }
                                        Text(
                                            text = Rupiah.format(c.totalSpent),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = colors.ink,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "sales_search_date_sort") {
                ListFilterToolbar(
                    searchQuery = uiState.searchQuery,
                    onSearchQueryChange = onSearchQueryChange,
                    searchPlaceholder = if (strings.language == id.kasaku.app.data.preferences.AppLanguage.EN) {
                        "Search buyer or variant..."
                    } else {
                        "Cari nama pembeli / varian..."
                    },
                    dateFrom = uiState.dateFrom,
                    dateTo = uiState.dateTo,
                    onDateRangeSelected = onDateRangeSelected,
                    sortNewestFirst = uiState.sortNewestFirst,
                    onToggleSortOrder = onToggleSortOrder,
                )
            }

            item(key = "sales_filters") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val countFor = { f: SalesFilter ->
                        when (f) {
                            SalesFilter.SEMUA -> uiState.allCount
                            SalesFilter.BELUM_BAYAR -> uiState.unpaidCount
                            SalesFilter.LUNAS -> uiState.paidCount
                        }
                    }
                    val labelFor = { f: SalesFilter ->
                        when (f) {
                            SalesFilter.SEMUA -> strings.sales.filterAll
                            SalesFilter.BELUM_BAYAR -> strings.sales.filterUnpaid
                            SalesFilter.LUNAS -> strings.sales.filterPaid
                        }
                    }
                    val colorFor = { f: SalesFilter ->
                        when (f) {
                            SalesFilter.SEMUA -> colors.yellow
                            SalesFilter.BELUM_BAYAR -> colors.coral
                            SalesFilter.LUNAS -> colors.teal
                        }
                    }
                    SalesFilter.entries.forEach { filter ->
                        MemphisChip(
                            selected = uiState.selectedFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = "${labelFor(filter)} (${countFor(filter)})",
                            selectedColor = colorFor(filter),
                        )
                    }
                }
            }

            item(key = "sales_add_button") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MemphisButton(
                        onClick = onAddOrderClick,
                        containerColor = colors.yellow,
                        modifier = Modifier.weight(1f),
                    ) {
                        MemphisVectorIcon(
                            icon = MemphisIcon.Add,
                            tint = colors.onMemphisAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.sales.addOrderCta.uppercase(),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                        )
                    }
                    MemphisButton(
                        onClick = onBulkAddClick,
                        containerColor = colors.periwinkle,
                    ) {
                        Text(
                            text = if (isId) "+ MASSAL" else "+ BULK",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                        )
                    }
                }
            }

            if (uiState.orders.isEmpty()) {
                item(key = "sales_empty") {
                    MemphisCard(
                        containerColor = colors.surface,
                        contentColor = colors.ink,
                        cornerRadius = 18.dp,
                    ) {
                        Text(
                            text = when (uiState.selectedFilter) {
                                SalesFilter.SEMUA -> strings.sales.emptyAll
                                SalesFilter.BELUM_BAYAR -> strings.sales.emptyUnpaid
                                SalesFilter.LUNAS -> strings.sales.emptyPaid
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.sales.emptyHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedInk,
                        )
                    }
                }
            } else if (uiState.selectedFilter == SalesFilter.SEMUA) {
                val activeOrders = uiState.orders.filter { !it.isCompleted }
                val completedOrders = uiState.orders.filter { it.isCompleted }
                val archiveExpanded = isPaidArchiveExpanded || uiState.searchQuery.isNotBlank()

                items(
                    items = activeOrders,
                    key = { it.id },
                ) { order ->
                    Box(modifier = Modifier.animateItem()) {
                        SalesOrderCard(
                            order = order,
                            isSelected = order.id in selectedOrderIds,
                            isSelectionMode = isSelectionMode,
                            onMarkProcessed = { onMarkProcessed(order.id) },
                            onMarkDelivered = { onMarkDelivered(order.id) },
                            onMarkPaid = { onMarkPaid(order.id) },
                            onClick = {
                                if (isSelectionMode) {
                                    toggleSelection(order.id)
                                } else {
                                    onEditOrderClick(order)
                                }
                            },
                            onLongClick = { startOrToggleSelection(order.id) },
                        )
                    }
                }

                if (completedOrders.isNotEmpty()) {
                    val completedArchiveTotal = completedOrders.sumOf { it.totalAmount }
                    item(key = "sales_paid_archive_header") {
                        MemphisCard(
                            containerColor = colors.surface,
                            contentColor = colors.ink,
                            accentStripeColor = colors.teal,
                            cornerRadius = 18.dp,
                            shadowOffset = 3.dp,
                            contentPadding = PaddingValues(14.dp),
                            onClick = { isPaidArchiveExpanded = !isPaidArchiveExpanded },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = if (isId) {
                                            "Arsip Selesai (${completedOrders.size})"
                                        } else {
                                            "Completed Archive (${completedOrders.size})"
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = if (isId) {
                                            "Total ${Rupiah.format(completedArchiveTotal)}  •  Ketuk untuk ${if (archiveExpanded) "tutup" else "lihat"}"
                                        } else {
                                            "Total ${Rupiah.format(completedArchiveTotal)}  •  Tap to ${if (archiveExpanded) "hide" else "expand"}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedInk,
                                    )
                                }
                                MemphisVectorIcon(
                                    icon = MemphisIcon.ChevronRight,
                                    tint = colors.ink,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(if (archiveExpanded) 90f else 0f),
                                )
                            }
                        }
                    }

                    item(key = "sales_paid_archive_body") {
                        AnimatedVisibility(
                            visible = archiveExpanded,
                            enter = if (reducedMotion) fadeIn(tween(80)) else expandVertically(tween(220)) + fadeIn(tween(180)),
                            exit = if (reducedMotion) fadeOut(tween(80)) else shrinkVertically(tween(180)) + fadeOut(tween(140)),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                completedOrders.forEach { order ->
                                    SalesOrderCard(
                                        order = order,
                                        isSelected = order.id in selectedOrderIds,
                                        isSelectionMode = isSelectionMode,
                                        onMarkProcessed = { onMarkProcessed(order.id) },
                                        onMarkDelivered = { onMarkDelivered(order.id) },
                                        onMarkPaid = { onMarkPaid(order.id) },
                                        onClick = {
                                            if (isSelectionMode) {
                                                toggleSelection(order.id)
                                            } else {
                                                onEditOrderClick(order)
                                            }
                                        },
                                        onLongClick = { startOrToggleSelection(order.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = uiState.orders,
                    key = { it.id },
                ) { order ->
                    Box(modifier = Modifier.animateItem()) {
                        SalesOrderCard(
                            order = order,
                            isSelected = order.id in selectedOrderIds,
                            isSelectionMode = isSelectionMode,
                            onMarkProcessed = { onMarkProcessed(order.id) },
                            onMarkDelivered = { onMarkDelivered(order.id) },
                            onMarkPaid = { onMarkPaid(order.id) },
                            onClick = {
                                if (isSelectionMode) {
                                    toggleSelection(order.id)
                                } else {
                                    onEditOrderClick(order)
                                }
                            },
                            onLongClick = { startOrToggleSelection(order.id) },
                        )
                    }
                }
            }
        }
    }

        val selectedOrders = remember(uiState.orders, selectedOrderIds) {
            uiState.orders.filter { it.id in selectedOrderIds }
        }
        val advanceableCount = selectedOrders.count { !it.isDelivered }
        val unpaidSelectedCount = selectedOrders.count { !it.isPaid }
        val selectableIds = remember(uiState.orders, uiState.selectedFilter, isPaidArchiveExpanded, uiState.searchQuery) {
            if (uiState.selectedFilter == SalesFilter.SEMUA && !isPaidArchiveExpanded && uiState.searchQuery.isBlank()) {
                uiState.orders.filter { !it.isCompleted }.map { it.id }.toSet()
            } else {
                uiState.orders.map { it.id }.toSet()
            }
        }

        AnimatedVisibility(
            visible = isSelectionMode,
            enter = if (reducedMotion) fadeIn(tween(80)) else slideInVertically(tween(200)) { it } + fadeIn(tween(150)),
            exit = if (reducedMotion) fadeOut(tween(80)) else slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    bottom = 92.dp + navBottomPadding,
                ),
        ) {
            MemphisCard(
                containerColor = colors.surfaceElevated,
                contentColor = colors.ink,
                borderColor = colors.teal,
                borderWidth = 2.5.dp,
                cornerRadius = 18.dp,
                shadowOffset = 4.dp,
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isId) {
                            "${selectedOrders.size} dipilih"
                        } else {
                            "${selectedOrders.size} selected"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val allSelected = selectableIds.isNotEmpty() && selectableIds.all { it in selectedOrderIds }
                        MemphisChip(
                            selected = allSelected,
                            onClick = {
                                selectedOrderIds = if (allSelected) emptySet() else selectableIds
                            },
                            label = if (allSelected) {
                                if (isId) "Kosongkan" else "Clear"
                            } else {
                                if (isId) "Pilih Semua" else "Select All"
                            },
                            selectedColor = colors.periwinkle,
                            unselectedColor = colors.surface,
                        )
                        MemphisChip(
                            selected = false,
                            onClick = { selectedOrderIds = emptySet() },
                            label = if (isId) "Batal" else "Cancel",
                            unselectedColor = colors.surface,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (advanceableCount > 0) {
                        SalesOrderActionButton(
                            label = if (isId) "Lanjut ($advanceableCount)" else "Next ($advanceableCount)",
                            icon = MemphisIcon.ArrowRight,
                            containerColor = colors.periwinkle,
                            onClick = {
                                onBulkAdvance(selectedOrderIds)
                                selectedOrderIds = emptySet()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (unpaidSelectedCount > 0) {
                        SalesOrderActionButton(
                            label = if (isId) "Lunas ($unpaidSelectedCount)" else "Paid ($unpaidSelectedCount)",
                            icon = MemphisIcon.Check,
                            containerColor = colors.teal,
                            onClick = { showBulkPaidDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SalesOrderActionButton(
                        label = if (isId) "Hapus (${selectedOrders.size})" else "Delete (${selectedOrders.size})",
                        icon = MemphisIcon.Delete,
                        containerColor = colors.coral,
                        onClick = { showBulkDeleteConfirm = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (showBulkDeleteConfirm && selectedOrders.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { showBulkDeleteConfirm = false },
                containerColor = colors.surface,
                titleContentColor = colors.ink,
                textContentColor = colors.mutedInk,
                title = {
                    Text(
                        text = if (isId) {
                            "Hapus ${selectedOrders.size} pesanan terpilih?"
                        } else {
                            "Delete ${selectedOrders.size} selected orders?"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    )
                },
                text = {
                    Text(
                        text = if (isId) {
                            "Pesanan yang dihapus (termasuk transaksi pemasukan terkait jika sudah lunas) masih bisa dikembalikan di Setelan."
                        } else {
                            "Deleted orders (including linked income transactions if already paid) can still be restored from Settings."
                        },
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onBulkDelete(selectedOrderIds)
                            selectedOrderIds = emptySet()
                            showBulkDeleteConfirm = false
                        },
                    ) {
                        Text(
                            text = if (isId) "Hapus" else "Delete",
                            color = colors.coral,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkDeleteConfirm = false }) {
                        Text(
                            text = if (isId) "Batal" else "Cancel",
                            color = colors.mutedInk,
                        )
                    }
                },
            )
        }

        if (showBulkPaidDialog && unpaidSelectedCount > 0) {
            var chosenWalletId by remember(uiState.defaultBusinessWalletId, showBulkPaidDialog) {
                mutableStateOf(uiState.defaultBusinessWalletId)
            }
            val unpaidTotalSelected = selectedOrders.filter { !it.isPaid }.sumOf { it.totalAmount }
            AlertDialog(
                onDismissRequest = { showBulkPaidDialog = false },
                containerColor = colors.surface,
                titleContentColor = colors.ink,
                textContentColor = colors.mutedInk,
                title = {
                    Text(
                        text = if (isId) {
                            "Tandai $unpaidSelectedCount pesanan lunas?"
                        } else {
                            "Mark $unpaidSelectedCount orders as paid?"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isId) {
                                "Total pemasukan ${Rupiah.format(unpaidTotalSelected)} akan dicatat ke dompet:"
                            } else {
                                "Total income ${Rupiah.format(unpaidTotalSelected)} will be recorded to wallet:"
                            },
                            color = colors.mutedInk,
                        )
                        if (uiState.wallets.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                uiState.wallets.forEach { wallet ->
                                    MemphisChip(
                                        selected = chosenWalletId == wallet.id,
                                        onClick = { chosenWalletId = wallet.id },
                                        label = wallet.name,
                                        selectedColor = colors.teal,
                                        unselectedColor = colors.surfaceElevated,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onBulkMarkPaid(selectedOrderIds, chosenWalletId)
                            selectedOrderIds = emptySet()
                            showBulkPaidDialog = false
                        },
                    ) {
                        Text(
                            text = if (isId) "Tandai Lunas" else "Mark Paid",
                            color = colors.teal,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkPaidDialog = false }) {
                        Text(
                            text = if (isId) "Batal" else "Cancel",
                            color = colors.mutedInk,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun SalesSummaryStrip(
    paidTotal: Long,
    unpaidTotal: Long,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SalesSummaryMetricBlock(
                dotColor = colors.teal,
                label = strings.sales.paidTotalLabel,
                amount = paidTotal,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            SalesSummaryMetricBlock(
                dotColor = colors.coral,
                label = strings.sales.unpaidTotalLabel,
                amount = unpaidTotal,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SalesSummaryMetricBlock(
    dotColor: Color,
    label: String,
    amount: Long,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated)
            .border(1.5.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(1.5.dp, colors.border, CircleShape),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedInk,
                maxLines = 1,
            )
        }
        AnimatedRupiahText(
            amount = amount,
            style = MemphisTheme.numericTypography.amountCard,
            color = colors.ink,
        )
    }
}

@Composable
private fun SalesOrderCard(
    order: SalesOrderItem,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onMarkProcessed: () -> Unit,
    onMarkDelivered: () -> Unit = {},
    onMarkPaid: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
    val reducedMotion = rememberReducedMotion()

    val deliveryColor = when {
        order.isDelivered -> colors.teal
        order.stage == OrderStage.ORDERED -> colors.yellow
        else -> colors.periwinkle
    }
    val deliveryLabel = when {
        order.isDelivered -> if (isId) "Diantar" else "Delivered"
        order.stage == OrderStage.ORDERED -> strings.sales.badgeOrdered
        else -> strings.sales.badgeProcessed
    }
    val paymentColor = if (order.isPaid) colors.teal else colors.coral
    val paymentLabel = if (order.isPaid) {
        strings.sales.badgePaid
    } else {
        if (isId) "Belum Bayar" else "Unpaid"
    }

    val stripeTarget = when {
        isSelected -> colors.teal
        order.isCompleted -> colors.teal
        order.isDelivered && !order.isPaid -> colors.coral
        order.stage == OrderStage.ORDERED -> colors.yellow
        else -> colors.periwinkle
    }
    val stripeColor by animateColorAsState(
        targetValue = stripeTarget,
        animationSpec = if (reducedMotion) snap() else tween(200),
        label = "orderStripeColor",
    )
    val variantLabel = if (order.hasVariantMatch) order.variantLabel else strings.sales.variantFallback
    val dateLabel = if (order.occurredAtMillis > 0L) {
        IndonesianFormatters.formatShortDate(order.occurredAtMillis, strings.language)
    } else {
        order.dateLabel
    }

    MemphisCard(
        containerColor = if (isSelected) colors.surfaceElevated else colors.surface,
        contentColor = colors.ink,
        borderColor = if (isSelected) colors.teal else colors.border,
        borderWidth = if (isSelected) 3.dp else 2.dp,
        accentStripeColor = stripeColor,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp, top = 2.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.teal else colors.background)
                        .border(2.dp, if (isSelected) colors.teal else colors.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        MemphisVectorIcon(
                            icon = MemphisIcon.Check,
                            tint = colors.onMemphisAccent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = order.buyer,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${order.qty}x $variantLabel",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (order.note.isNotBlank()) "$dateLabel · ${order.note}" else dateLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                order.dueAtMillis?.let { dueMillis ->
                    if (!order.isDelivered) {
                        val zone = id.kasaku.app.domain.ledger.DefaultLedgerCalculator.JAKARTA_ZONE
                        val dueDate = java.time.Instant.ofEpochMilli(dueMillis).atZone(zone).toLocalDate()
                        val isOverdue = dueDate.isBefore(LocalDate.now(zone))
                        val dueText = IndonesianFormatters.formatShortDate(dueMillis, strings.language)
                        Text(
                            text = if (isId) "Kirim: $dueText${if (isOverdue) " (Terlambat)" else ""}" else "Due: $dueText${if (isOverdue) " (Overdue)" else ""}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isOverdue) colors.coral else colors.periwinkle,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SalesStatusPill(
                        label = deliveryLabel,
                        containerColor = deliveryColor,
                    )
                    SalesStatusPill(
                        label = paymentLabel,
                        containerColor = paymentColor,
                    )
                }
                Text(
                    text = Rupiah.format(order.totalAmount),
                    style = MemphisTheme.numericTypography.amountCard,
                    color = colors.ink,
                    maxLines = 1,
                )
            }
        }

        if (!isSelectionMode && !order.isCompleted) {
            val showDeliveryBtn = !order.isDelivered
            val showPaidBtn = !order.isPaid
            if (showDeliveryBtn || showPaidBtn) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showDeliveryBtn) {
                        if (order.stage == OrderStage.ORDERED) {
                            SalesOrderActionButton(
                                label = if (showPaidBtn) {
                                    if (isId) "Proses" else "Process"
                                } else {
                                    strings.sales.processCta
                                },
                                icon = MemphisIcon.RefreshCycle,
                                containerColor = colors.periwinkle,
                                onClick = onMarkProcessed,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            SalesOrderActionButton(
                                label = if (showPaidBtn) {
                                    if (isId) "Diantar" else "Delivered"
                                } else {
                                    if (isId) "Tandai Diantar" else "Mark Delivered"
                                },
                                icon = MemphisIcon.ArrowRight,
                                containerColor = colors.yellow,
                                onClick = onMarkDelivered,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (showPaidBtn) {
                        SalesOrderActionButton(
                            label = if (showDeliveryBtn) {
                                if (isId) "Lunas" else "Mark Paid"
                            } else {
                                strings.sales.markPaidCta
                            },
                            icon = MemphisIcon.Check,
                            containerColor = colors.teal,
                            onClick = onMarkPaid,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SalesStatusPill(
    label: String,
    containerColor: Color,
) {
    val colors = MemphisTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.onMemphisAccent,
            maxLines = 1,
        )
    }
}

@Composable
private fun SalesOrderActionButton(
    label: String,
    icon: MemphisIcon,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(2.dp, colors.border, RoundedCornerShape(12.dp))
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            MemphisVectorIcon(
                icon = icon,
                tint = colors.onMemphisAccent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.onMemphisAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
