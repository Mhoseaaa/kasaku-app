package id.kasaku.app.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.ui.components.AnimatedRupiahText
import id.kasaku.app.ui.components.CategoryGlyph
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.ListFilterToolbar
import id.kasaku.app.ui.components.MemphisBarChart
import java.time.Instant
import java.time.LocalDate
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.ui.components.MemphisBarEntry
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisPieChart
import id.kasaku.app.ui.components.MemphisPieSlice
import id.kasaku.app.ui.components.MemphisProgressBar
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.theme.MemphisTheme
import java.time.YearMonth

@Composable
fun MonthDetailScreen(
    bookId: String,
    yearMonth: YearMonth,
    onBack: () -> Unit,
    onEditTx: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val detailFlow = remember(bookId, yearMonth) {
        viewModel.monthDetailFlow(bookId = bookId, yearMonth = yearMonth)
    }
    val uiState by detailFlow.collectAsStateWithLifecycle(
        initialValue = MonthDetailUiState(bookId = bookId, yearMonth = yearMonth),
    )

    MonthDetailContent(
        uiState = uiState,
        onBack = onBack,
        onEditTx = onEditTx,
        modifier = modifier,
    )
}

@Composable
internal fun MonthDetailContent(
    uiState: MonthDetailUiState,
    onBack: () -> Unit,
    onEditTx: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val summary = uiState.summary
    val accentColor = if (uiState.bookKind == BookKind.BUSINESS) colors.teal else colors.yellow
    var searchQuery by remember { mutableStateOf("") }
    var dateFrom by remember { mutableStateOf<LocalDate?>(null) }
    var dateTo by remember { mutableStateOf<LocalDate?>(null) }
    var sortNewestFirst by remember { mutableStateOf(true) }

    val filteredTransactions = remember(uiState.transactions, searchQuery, dateFrom, dateTo, sortNewestFirst) {
        val q = searchQuery.trim().lowercase()
        val matched = uiState.transactions.filter { tx ->
            val d = if (tx.occurredAtMillis > 0L) {
                Instant.ofEpochMilli(tx.occurredAtMillis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE).toLocalDate()
            } else {
                null
            }
            val inDate = (dateFrom == null || (d != null && !d.isBefore(dateFrom))) &&
                (dateTo == null || (d != null && !d.isAfter(dateTo)))
            val matchesQuery = q.isEmpty() ||
                tx.title.lowercase().contains(q) ||
                tx.merchant.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.categoryName.lowercase().contains(q) ||
                tx.subtitle.lowercase().contains(q)
            inDate && matchesQuery
        }
        if (sortNewestFirst) matched.sortedByDescending { it.occurredAtMillis } else matched.sortedBy { it.occurredAtMillis }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "detail_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = strings.actionBack
                        }
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    MemphisVectorIcon(
                        icon = MemphisIcon.Back,
                        tint = colors.ink,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = IndonesianFormatters.formatMonthYear(uiState.yearMonth, strings.language),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = uiState.bookName.ifBlank { strings.bookDefaultName },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedInk,
                    )
                }
            }
        }

        if (summary != null) {
            item(key = "detail_summary") {
                MemphisCard(
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    accentStripeColor = accentColor,
                    cornerRadius = 18.dp,
                    shadowOffset = 3.dp,
                ) {
                    if (summary.wasEditedAfterMonthEnd) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.periwinkle)
                                .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = strings.history.editedAfterMonthEnd,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onMemphisAccent,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.coral)
                                .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                        ) {
                            Text(
                                text = strings.history.expenseLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onMemphisAccent.copy(alpha = 0.85f),
                            )
                            AnimatedRupiahText(
                                amount = summary.totalExpense,
                                style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                                color = colors.onMemphisAccent,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.teal)
                                .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                        ) {
                            Text(
                                text = strings.history.incomeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onMemphisAccent.copy(alpha = 0.85f),
                            )
                            AnimatedRupiahText(
                                amount = summary.totalIncome,
                                style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                                color = colors.onMemphisAccent,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.history.detailNetCashflow,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.mutedInk,
                        )
                        Text(
                            text = Rupiah.format(summary.netCashflow, showSign = true),
                            style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                    }
                }
            }

            item(key = "detail_weekly_chart") {
                val barColors = listOf(colors.yellow, colors.teal, colors.coral, colors.periwinkle)
                val entries = uiState.weeklyExpenseBuckets.mapIndexed { idx, value ->
                    MemphisBarEntry(
                        label = "${strings.history.detailWeekLabelPrefix} ${idx + 1}",
                        value = value,
                        color = barColors[idx % barColors.size],
                    )
                }
                MemphisCard(
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    cornerRadius = 18.dp,
                ) {
                    Text(
                        text = strings.history.detailWeeklyChartTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.ink,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MemphisBarChart(
                        entries = entries,
                        chartHeight = 96.dp,
                        emptyLabel = strings.history.noExpenses,
                    )
                }
            }

            if (summary.expenseByCategory.isNotEmpty()) {
                item(key = "detail_categories") {
                    val maxCat = summary.expenseByCategory.maxOf { it.total }.coerceAtLeast(1L)
                    MemphisCard(
                        containerColor = colors.surface,
                        contentColor = colors.ink,
                        cornerRadius = 18.dp,
                    ) {
                        Text(
                            text = strings.history.detailCategoryBreakdownTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val shapes = listOf("square", "circle", "triangle", "diamond")
                        val pieSlices = remember(summary.expenseByCategory, colors) {
                            summary.expenseByCategory.mapIndexed { idx, c ->
                                MemphisPieSlice(
                                    id = c.categoryId ?: "${c.categoryName}_$idx",
                                    label = c.categoryName,
                                    amount = c.total,
                                    color = colors.resolveAccent(c.colorKey),
                                    shapeKey = shapes[idx % shapes.size],
                                )
                            }
                        }
                        MemphisPieChart(
                            slices = pieSlices,
                            otherLabel = strings.home.pieOtherLabel,
                            emptyLabel = strings.home.pieChartEmpty,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        var expandedCategoryKey by remember { mutableStateOf<String?>(null) }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            summary.expenseByCategory.forEach { cat ->
                                val catKey = cat.categoryId ?: "__uncategorized__"
                                val isOpen = expandedCategoryKey == catKey
                                val matchedTxs = uiState.transactions.filter { tx ->
                                    tx.type == TxType.EXPENSE && (
                                        (cat.categoryId == null && !tx.hasCategory) ||
                                            (cat.categoryId != null && tx.categoryName.equals(cat.categoryName, ignoreCase = true))
                                        )
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { expandedCategoryKey = if (isOpen) null else catKey }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${cat.categoryName} (${cat.transactionCount})",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.ink,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = Rupiah.format(cat.total),
                                            style = MemphisTheme.numericTypography.amountRow,
                                            color = colors.ink,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        MemphisVectorIcon(
                                            icon = MemphisIcon.ArrowRight,
                                            tint = colors.mutedInk,
                                            modifier = Modifier.size(14.dp).rotate(if (isOpen) 90f else 0f),
                                        )
                                    }
                                    MemphisProgressBar(
                                        progress = (cat.total.toFloat() / maxCat.toFloat()).coerceIn(0f, 1f),
                                        fillColor = colors.resolveAccent(cat.colorKey),
                                        height = 12.dp,
                                    )
                                    AnimatedVisibility(visible = isOpen && matchedTxs.isNotEmpty()) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            matchedTxs.forEach { tx ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(colors.surfaceElevated)
                                                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                                                        .clickable { onEditTx(tx.id) }
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = tx.note.ifBlank { tx.title },
                                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                            color = colors.ink,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = tx.dateLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.mutedInk,
                                                        )
                                                    }
                                                    Text(
                                                        text = Rupiah.format(tx.amount),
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
                    }
                }
            }
        }

        item(key = "detail_tx_filters") {
            ListFilterToolbar(
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                searchPlaceholder = if (strings.language == id.kasaku.app.data.preferences.AppLanguage.EN) {
                    "Search merchant, note, category..."
                } else {
                    "Cari nama, catatan, atau kategori..."
                },
                dateFrom = dateFrom,
                dateTo = dateTo,
                onDateRangeSelected = { from, to ->
                    dateFrom = from
                    dateTo = to
                },
                sortNewestFirst = sortNewestFirst,
                onToggleSortOrder = { sortNewestFirst = !sortNewestFirst },
            )
        }

        item(key = "detail_tx_header") {
            Text(
                text = strings.monthDetailTxListHeader(filteredTransactions.size),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
        }

        if (filteredTransactions.isEmpty()) {
            item(key = "detail_tx_empty") {
                MemphisCard(
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    cornerRadius = 16.dp,
                ) {
                    Text(
                        text = strings.history.detailEmptyTx,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedInk,
                    )
                }
            }
        } else {
            items(
                items = filteredTransactions,
                key = { it.id },
            ) { tx ->
                val prefix = when (tx.type) {
                    TxType.INCOME -> "+"
                    TxType.EXPENSE -> "-"
                    TxType.TRANSFER -> ""
                }
                val displayTitle = if (tx.sourceWalletName.isNotBlank() || tx.merchant.isNotBlank() || tx.note.isNotBlank()) {
                    val walletLabel = tx.sourceWalletName.ifBlank { strings.walletDefaultName }
                    when {
                        tx.merchant.isNotBlank() -> tx.merchant
                        tx.type == TxType.TRANSFER && tx.destWalletName != null -> "$walletLabel · ${tx.destWalletName}"
                        tx.hasCategory -> tx.categoryName
                        tx.note.isNotBlank() -> tx.note
                        else -> when (tx.type) {
                            TxType.EXPENSE -> strings.txExpense
                            TxType.INCOME -> strings.txIncome
                            TxType.TRANSFER -> strings.txTransfer
                        }
                    }
                } else {
                    tx.title
                }
                val categoryLabel = when {
                    tx.type == TxType.TRANSFER -> strings.txTransfer
                    tx.hasCategory -> tx.categoryName
                    else -> strings.uncategorized
                }
                val displaySubtitle = if (tx.sourceWalletName.isNotBlank()) {
                    buildList {
                        add(tx.sourceWalletName)
                        add(categoryLabel)
                        if (tx.note.isNotBlank() && tx.note != displayTitle) add(tx.note)
                    }.joinToString(" · ")
                } else {
                    tx.subtitle
                }
                val displayDate = if (tx.occurredAtMillis > 0L) {
                    IndonesianFormatters.formatShortDateTime(tx.occurredAtMillis, strings.language)
                } else {
                    tx.dateLabel
                }

                Box(modifier = Modifier.animateItem()) {
                    MemphisCard(
                        containerColor = colors.surface,
                        contentColor = colors.ink,
                        cornerRadius = 16.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        onClick = { onEditTx(tx.id) },
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CategoryGlyph(
                            iconKey = tx.categoryIconKey,
                            colorKey = tx.categoryColorKey,
                            size = 40.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = displaySubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = displayDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedInk,
                            )
                        }
                        Text(
                            text = "$prefix${Rupiah.format(tx.amount)}",
                            style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                            maxLines = 1,
                        )
                    }
                }
                }
            }
        }
    }
}
