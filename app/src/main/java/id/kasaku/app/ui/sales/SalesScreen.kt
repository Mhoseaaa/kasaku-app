package id.kasaku.app.ui.sales

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
        onMarkPaid = { orderId -> viewModel.markOrderPaid(orderId) },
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
    onMarkPaid: (String) -> Unit,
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
    var isPaidArchiveExpanded by remember { mutableStateOf(false) }
    var isCustomersExpanded by remember { mutableStateOf(false) }
    val displayError = when (uiState.errorCode) {
        SalesErrorCode.MISSING_WALLET_FOR_PAID -> strings.sales.errorMissingWalletForPaid
        SalesErrorCode.MARK_PAID_FAILED -> strings.sales.errorMarkPaidFailed
        SalesErrorCode.MARK_PROCESSED_FAILED -> strings.sales.errorProcessFailed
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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 128.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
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
                val sortChipLabel = when (uiState.sortMode) {
                    SalesSortMode.NEWEST -> if (isId) "Terbaru" else "Newest"
                    SalesSortMode.RECENTLY_UPDATED -> if (isId) "Diubah" else "Updated"
                    SalesSortMode.OLDEST -> if (isId) "Terlama" else "Oldest"
                }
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
                    sortLabelOverride = sortChipLabel,
                    sortHighlighted = uiState.sortMode != SalesSortMode.NEWEST,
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
                val activeOrders = uiState.orders.filter { it.stage != OrderStage.PAID }
                val paidOrders = uiState.orders.filter { it.stage == OrderStage.PAID }
                val archiveExpanded = isPaidArchiveExpanded || uiState.searchQuery.isNotBlank()

                items(
                    items = activeOrders,
                    key = { it.id },
                ) { order ->
                    Box(modifier = Modifier.animateItem()) {
                        SalesOrderCard(
                            order = order,
                            onMarkProcessed = { onMarkProcessed(order.id) },
                            onMarkPaid = { onMarkPaid(order.id) },
                            onClick = { onEditOrderClick(order) },
                        )
                    }
                }

                if (paidOrders.isNotEmpty()) {
                    val paidArchiveTotal = paidOrders.sumOf { it.totalAmount }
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
                                            "Arsip Lunas (${paidOrders.size})"
                                        } else {
                                            "Paid Archive (${paidOrders.size})"
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = if (isId) {
                                            "Total ${Rupiah.format(paidArchiveTotal)}  •  Ketuk untuk ${if (archiveExpanded) "tutup" else "lihat"}"
                                        } else {
                                            "Total ${Rupiah.format(paidArchiveTotal)}  •  Tap to ${if (archiveExpanded) "hide" else "expand"}"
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
                                paidOrders.forEach { order ->
                                    SalesOrderCard(
                                        order = order,
                                        onMarkProcessed = { onMarkProcessed(order.id) },
                                        onMarkPaid = { onMarkPaid(order.id) },
                                        onClick = { onEditOrderClick(order) },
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
                            onMarkProcessed = { onMarkProcessed(order.id) },
                            onMarkPaid = { onMarkPaid(order.id) },
                            onClick = { onEditOrderClick(order) },
                        )
                    }
                }
            }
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
    onMarkProcessed: () -> Unit,
    onMarkPaid: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    val stageColor = when (order.stage) {
        OrderStage.ORDERED -> colors.yellow
        OrderStage.PROCESSED -> colors.periwinkle
        OrderStage.PAID -> colors.teal
    }
    val badgeColor by animateColorAsState(
        targetValue = stageColor,
        animationSpec = if (reducedMotion) snap() else tween(200),
        label = "orderBadgeColor",
    )
    val badgeLabel = when (order.stage) {
        OrderStage.ORDERED -> strings.sales.badgeOrdered
        OrderStage.PROCESSED -> strings.sales.badgeProcessed
        OrderStage.PAID -> strings.sales.badgePaid
    }
    val variantLabel = if (order.hasVariantMatch) order.variantLabel else strings.sales.variantFallback
    val dateLabel = if (order.occurredAtMillis > 0L) {
        IndonesianFormatters.formatShortDate(order.occurredAtMillis, strings.language)
    } else {
        order.dateLabel
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = badgeColor,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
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
                    if (!order.isPaid) {
                        val zone = id.kasaku.app.domain.ledger.DefaultLedgerCalculator.JAKARTA_ZONE
                        val dueDate = java.time.Instant.ofEpochMilli(dueMillis).atZone(zone).toLocalDate()
                        val isOverdue = dueDate.isBefore(LocalDate.now(zone))
                        val dueText = IndonesianFormatters.formatShortDate(dueMillis, strings.language)
                        val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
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
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeColor)
                        .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.onMemphisAccent,
                        maxLines = 1,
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

        when (order.stage) {
            OrderStage.ORDERED -> {
                Spacer(modifier = Modifier.height(12.dp))
                SalesOrderActionButton(
                    label = strings.sales.processCta,
                    icon = MemphisIcon.RefreshCycle,
                    containerColor = colors.periwinkle,
                    onClick = onMarkProcessed,
                )
            }
            OrderStage.PROCESSED -> {
                Spacer(modifier = Modifier.height(12.dp))
                SalesOrderActionButton(
                    label = strings.sales.markPaidCta,
                    icon = MemphisIcon.Check,
                    containerColor = colors.teal,
                    onClick = onMarkPaid,
                )
            }
            OrderStage.PAID -> Unit
        }
    }
}

@Composable
private fun SalesOrderActionButton(
    label: String,
    icon: MemphisIcon,
    containerColor: Color,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(2.dp, colors.border, RoundedCornerShape(12.dp))
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MemphisVectorIcon(
                icon = icon,
                tint = colors.onMemphisAccent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.onMemphisAccent,
            )
        }
    }
}
