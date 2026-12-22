package id.kasaku.app.ui.history

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.ui.components.AnimatedRupiahText
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.MemphisBarChart
import id.kasaku.app.ui.components.MemphisBarEntry
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisPillSwitch
import id.kasaku.app.ui.components.MemphisSquiggle
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisBookKindTransition
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme
import java.time.YearMonth

@Composable
fun HistoryScreen(
    onOpenMonthDetail: (bookId: String, yearMonth: YearMonth) -> Unit,
    onOpenSettings: () -> Unit,
    activeBookKind: BookKind = BookKind.PERSONAL,
    onBookKindChanged: (BookKind) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    LaunchedEffect(activeBookKind) {
        viewModel.selectBookKind(activeBookKind)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    HistoryScreenContent(
        uiState = uiState,
        onSelectBookKind = { kind ->
            viewModel.selectBookKind(kind)
            onBookKindChanged(kind)
        },
        onOpenMonthDetail = onOpenMonthDetail,
        onOpenSettings = onOpenSettings,
        onToggleSortOrder = viewModel::toggleSortOrder,
        modifier = modifier,
    )
}

@Composable
internal fun HistoryScreenContent(
    uiState: HistoryUiState,
    onSelectBookKind: (BookKind) -> Unit,
    onOpenMonthDetail: (bookId: String, yearMonth: YearMonth) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSortOrder: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.history.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                MemphisPillSwitch(
                    selected = uiState.selectedBookKind,
                    onSelect = onSelectBookKind,
                    personalLabel = strings.bookPersonal,
                    businessLabel = strings.bookBusiness,
                    modifier = Modifier.width(196.dp),
                )
            }
            MemphisSquiggle(
                color = colors.periwinkle,
                amplitude = 3.dp,
                wavelength = 18.dp,
            )
            if (uiState.hasActiveBook && uiState.months.size > 1) {
                val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    id.kasaku.app.ui.components.MemphisChip(
                        selected = !uiState.sortNewestFirst,
                        onClick = onToggleSortOrder,
                        label = if (uiState.sortNewestFirst) {
                            if (isId) "Terbaru" else "Newest"
                        } else {
                            if (isId) "Terlama" else "Oldest"
                        },
                        selectedColor = colors.teal,
                        unselectedColor = colors.surface,
                    )
                }
            }
        }

        AnimatedContent(
            targetState = uiState.selectedBookKind,
            transitionSpec = memphisBookKindTransition(reducedMotion),
            label = "historyBookKindSwitch",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { bookKind ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 128.dp + navBarBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!uiState.hasActiveBook) {
                    item(key = "history_no_book") {
                        MemphisCard(
                            containerColor = colors.surface,
                            contentColor = colors.ink,
                            accentStripeColor = colors.teal,
                            cornerRadius = 18.dp,
                        ) {
                            Text(
                                text = if (bookKind == BookKind.BUSINESS) {
                                    strings.history.noBusinessBookTitle
                                } else {
                                    strings.history.noPersonalBookTitle
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.ink,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.history.noBookSubtitle,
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
                } else if (uiState.months.isEmpty()) {
                    item(key = "history_empty") {
                        MemphisCard(
                            containerColor = colors.surface,
                            contentColor = colors.ink,
                            cornerRadius = 18.dp,
                        ) {
                            Text(
                                text = strings.history.emptyTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.ink,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.historyEmptySubtitle(uiState.activeBookName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.mutedInk,
                            )
                        }
                    }
                } else {
                    items(
                        items = uiState.months,
                        key = { "${it.bookId}_${it.yearMonth}" },
                    ) { monthItem ->
                        Box(modifier = Modifier.animateItem()) {
                            HistoryMonthCard(
                                item = monthItem,
                                bookKind = bookKind,
                                onClick = { onOpenMonthDetail(monthItem.bookId, monthItem.yearMonth) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryMonthCard(
    item: HistoryMonthItem,
    bookKind: BookKind,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val accent = if (bookKind == BookKind.BUSINESS) colors.teal else colors.yellow
    val barColors = listOf(colors.yellow, colors.teal, colors.coral, colors.periwinkle)
    val sparkEntries = item.weeklyExpenseBuckets.mapIndexed { idx, amount ->
        MemphisBarEntry(
            label = "${strings.history.weekPrefix}${idx + 1}",
            value = amount,
            color = barColors[idx % barColors.size],
        )
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = accent,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = IndonesianFormatters.formatMonthYear(item.yearMonth, strings.language),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = strings.txCountBadge(item.summary.transactionCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mutedInk,
                )
            }
            MemphisVectorIcon(
                icon = MemphisIcon.ArrowRight,
                tint = colors.ink,
                modifier = Modifier.size(20.dp),
            )
        }

        if (item.summary.wasEditedAfterMonthEnd) {
            Spacer(modifier = Modifier.height(8.dp))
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
        }

        Spacer(modifier = Modifier.height(12.dp))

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
                    .background(colors.surfaceElevated)
                    .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = strings.history.expenseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedInk,
                )
                AnimatedRupiahText(
                    amount = item.summary.totalExpense,
                    style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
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
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = strings.history.incomeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onMemphisAccent.copy(alpha = 0.85f),
                )
                AnimatedRupiahText(
                    amount = item.summary.totalIncome,
                    style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        MemphisBarChart(
            entries = sparkEntries,
            chartHeight = 64.dp,
            emptyLabel = strings.history.noExpenses,
        )
    }
}
