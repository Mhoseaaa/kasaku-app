package id.kasaku.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.BusinessSummary
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.CategoryBreakdown
import id.kasaku.app.domain.model.EquipmentCapitalSummary
import id.kasaku.app.domain.model.MonthlySummary
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.ui.components.RupiahThousandVisualTransformation
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.ui.components.AnimatedRupiahText
import id.kasaku.app.ui.components.CategoryGlyph
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.KasakuLogoMark
import id.kasaku.app.ui.components.MemphisBarChart
import id.kasaku.app.ui.components.MemphisBarEntry
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisMotionSpecs
import id.kasaku.app.ui.components.MemphisPieChart
import id.kasaku.app.ui.components.MemphisPieSlice
import id.kasaku.app.ui.components.MemphisPillSwitch
import id.kasaku.app.ui.components.MemphisProgressBar
import id.kasaku.app.ui.components.MemphisSquiggle
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisBookKindTransition
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme

@Composable
fun HomeScreen(
    onOpenDrafts: () -> Unit,
    onEditTx: (String) -> Unit,
    activeBookKind: BookKind = BookKind.PERSONAL,
    onOpenSales: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onAddTransaction: (BookKind) -> Unit = {},
    onAddSaleOrder: () -> Unit = {},
    onBookKindChanged: (BookKind) -> Unit = {},
    availableUpdateVersion: String? = null,
    syncStatus: id.kasaku.app.sync.SheetsSyncStatus = id.kasaku.app.sync.SheetsSyncStatus.Idle(),
    onManualSync: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    LaunchedEffect(activeBookKind) {
        viewModel.selectBookKind(activeBookKind)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    HomeScreenContent(
        uiState = uiState,
        onSelectBookKind = { kind ->
            viewModel.selectBookKind(kind)
            onBookKindChanged(kind)
        },
        onOpenDrafts = onOpenDrafts,
        onEditTx = onEditTx,
        onOpenSales = onOpenSales,
        onOpenSettings = onOpenSettings,
        onAddTransaction = onAddTransaction,
        onAddSaleOrder = onAddSaleOrder,
        onSaveCapitalConfig = viewModel::saveEquipmentCapitalConfig,
        onQuickTopUpCapital = viewModel::quickTopUpCapital,
        onWithdrawProfit = viewModel::recordProfitWithdrawal,
        availableUpdateVersion = availableUpdateVersion,
        syncStatus = syncStatus,
        onManualSync = onManualSync,
        modifier = modifier,
    )
}

@Composable
internal fun HomeScreenContent(
    uiState: HomeUiState,
    onSelectBookKind: (BookKind) -> Unit,
    onOpenDrafts: () -> Unit,
    onEditTx: (String) -> Unit,
    onOpenSales: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddTransaction: (BookKind) -> Unit,
    onAddSaleOrder: () -> Unit = {},
    onSaveCapitalConfig: (Long, Int) -> Unit = { _, _ -> },
    onQuickTopUpCapital: (Long, String) -> Unit = { _, _ -> },
    onWithdrawProfit: (partnerId: String, amount: Long, sourceWalletId: String, destWalletId: String?, note: String) -> Unit = { _, _, _, _, _ -> },
    availableUpdateVersion: String? = null,
    syncStatus: id.kasaku.app.sync.SheetsSyncStatus = id.kasaku.app.sync.SheetsSyncStatus.Idle(),
    onManualSync: () -> Unit = {},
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        ) {
            HomeTopHeader(
                selectedKind = uiState.selectedBookKind,
                onSelectKind = onSelectBookKind,
            )
        }

        AnimatedContent(
            targetState = uiState.selectedBookKind,
            transitionSpec = memphisBookKindTransition(reducedMotion),
            label = "homeBookKindSwitch",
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!availableUpdateVersion.isNullOrBlank()) {
                    item(key = "update_available_banner") {
                        UpdateAvailableBanner(
                            versionName = availableUpdateVersion,
                            onClick = onOpenSettings,
                        )
                    }
                }

                item(key = "draft_banner") {
                    AnimatedVisibility(
                        visible = uiState.draftCount > 0,
                        enter = if (reducedMotion) fadeIn(tween(90)) else expandVertically(tween(220, easing = MemphisMotionSpecs.EmphasizedDecelerate)) + fadeIn(tween(180)),
                        exit = if (reducedMotion) fadeOut(tween(90)) else shrinkVertically(tween(180, easing = MemphisMotionSpecs.EmphasizedAccelerate)) + fadeOut(tween(140)),
                    ) {
                        DraftQueueBanner(
                            draftCount = uiState.draftCount,
                            onClick = onOpenDrafts,
                        )
                    }
                }

                when (bookKind) {
                    BookKind.PERSONAL -> {
                        item(key = "personal_hero") {
                            PersonalHeroCard(
                                monthLabel = IndonesianFormatters.formatMonthYear(uiState.currentMonth, strings.language),
                                walletName = if (uiState.hasPersonalWallets) uiState.primaryPersonalWalletName else strings.noWalletYet,
                                totalBalance = uiState.totalPersonalBalance,
                                summary = uiState.personalSummary,
                            )
                        }

                        item(key = "personal_chart") {
                            PersonalDailyChartCard(
                                bars = uiState.dailyExpenseBars,
                                topCategories = uiState.topPersonalCategories,
                            )
                        }

                        if (uiState.personalBudgets.isNotEmpty()) {
                            item(key = "personal_budgets") {
                                BudgetStatusCard(budgets = uiState.personalBudgets)
                            }
                        }

                        item(key = "personal_pie_chart") {
                            CategoryPieChartCard(
                                title = strings.home.pieChartTitle,
                                breakdown = uiState.personalSummary?.expenseByCategory.orEmpty(),
                                transactionsByCategory = uiState.personalExpensesByCategory,
                                onEditTx = onEditTx,
                            )
                        }

                        item(key = "personal_recent_header") {
                            SectionHeaderRow(
                                title = strings.home.recentTitle,
                                badgeText = if (uiState.recentPersonalTransactions.isNotEmpty()) {
                                    strings.txCountBadge(uiState.recentPersonalTransactions.size)
                                } else {
                                    null
                                },
                                scanCtaLabel = strings.capture.scanCta,
                                onScanClick = onOpenDrafts,
                            )
                        }

                        if (uiState.recentPersonalTransactions.isEmpty()) {
                            item(key = "personal_empty") {
                                EmptyTransactionsCard(
                                    title = strings.home.personalEmptyTitle,
                                    subtitle = strings.home.personalEmptySubtitle,
                                    accentColor = colors.yellow,
                                    ctaLabel = strings.home.addTxCta,
                                    onCtaClick = { onAddTransaction(BookKind.PERSONAL) },
                                )
                            }
                        } else {
                            items(
                                items = uiState.recentPersonalTransactions,
                                key = { it.id },
                            ) { tx ->
                                Box(modifier = Modifier.animateItem()) {
                                    HomeTransactionRow(
                                        item = tx,
                                        onClick = { onEditTx(tx.id) },
                                    )
                                }
                            }
                        }
                    }

                    BookKind.BUSINESS -> {
                        if (!uiState.hasBusinessBook || uiState.businessSummary == null) {
                            item(key = "business_empty_setup") {
                                EmptyBusinessSetupCard(
                                    onOpenSettings = onOpenSettings,
                                )
                            }
                        } else {
                            val bizSummary = uiState.businessSummary

                            item(key = "business_hero") {
                                BusinessHeroCard(
                                    walletLabel = if (uiState.hasBusinessWallets) uiState.businessWalletLabel else strings.noWalletYet,
                                    summary = bizSummary,
                                    partnerSplits = uiState.partnerSplits,
                                    businessWallets = uiState.businessWallets,
                                    personalWallets = uiState.personalWallets,
                                    onWithdrawProfit = onWithdrawProfit,
                                )
                            }

                            item(key = "business_kpi") {
                                BusinessKpiRow(
                                    omzet = bizSummary.monthlyOmzet,
                                    unpaidReceivables = bizSummary.unpaidReceivables,
                                    onOpenSales = onOpenSales,
                                )
                            }

                            uiState.equipmentCapital?.let { capSummary ->
                                item(key = "business_equipment_capital") {
                                    EquipmentCapitalCard(
                                        summary = capSummary,
                                        operatingPool = uiState.businessOperatingPool,
                                        canQuickTopUp = uiState.canQuickTopUpCapital,
                                        onSaveConfig = onSaveCapitalConfig,
                                        onQuickTopUp = onQuickTopUpCapital,
                                    )
                                }
                            }

                            item(key = "business_add_sale_order") {
                                MemphisButton(
                                    onClick = onAddSaleOrder,
                                    containerColor = colors.yellow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    MemphisVectorIcon(
                                        icon = MemphisIcon.Add,
                                        tint = colors.onMemphisAccent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = strings.home.recordSaleCta,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    )
                                }
                            }

                            item(key = "business_costs") {
                                BusinessMonthlyCostCard(
                                    costs = bizSummary.costByCategory,
                                    transactionsByCategory = uiState.businessExpensesByCategory,
                                    onEditTx = onEditTx,
                                )
                            }

                            item(key = "business_pie_chart") {
                                CategoryPieChartCard(
                                    title = strings.home.pieChartBusinessTitle,
                                    breakdown = bizSummary.costByCategory,
                                    transactionsByCategory = uiState.businessExpensesByCategory,
                                    onEditTx = onEditTx,
                                )
                            }

                            item(key = "business_sync_status") {
                                SyncStatusPillRow(
                                    syncStatus = syncStatus,
                                    onTapSync = onManualSync,
                                )
                            }

                            if (uiState.businessBudgets.isNotEmpty()) {
                                item(key = "business_budgets") {
                                    BudgetStatusCard(budgets = uiState.businessBudgets)
                                }
                            }

                            item(key = "business_recent_header") {
                                SectionHeaderRow(
                                    title = strings.home.recentBusinessTitle,
                                    badgeText = if (uiState.recentBusinessTransactions.isNotEmpty()) {
                                        strings.txCountBadge(uiState.recentBusinessTransactions.size)
                                    } else {
                                        null
                                    },
                                    scanCtaLabel = strings.capture.scanCta,
                                    onScanClick = onOpenDrafts,
                                )
                            }

                            if (uiState.recentBusinessTransactions.isEmpty()) {
                                item(key = "business_recent_empty") {
                                    EmptyTransactionsCard(
                                        title = strings.home.businessEmptyTxTitle,
                                        subtitle = strings.home.businessEmptyTxSubtitle,
                                        accentColor = colors.teal,
                                        ctaLabel = strings.home.addBusinessTxCta,
                                        onCtaClick = { onAddTransaction(BookKind.BUSINESS) },
                                    )
                                }
                            } else {
                                items(
                                    items = uiState.recentBusinessTransactions,
                                    key = { it.id },
                                ) { tx ->
                                    Box(modifier = Modifier.animateItem()) {
                                        HomeTransactionRow(
                                            item = tx,
                                            onClick = { onEditTx(tx.id) },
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

@Composable
private fun HomeTopHeader(
    selectedKind: BookKind,
    onSelectKind: (BookKind) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KasakuLogoMark(size = 42.dp)
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        MemphisPillSwitch(
            selected = selectedKind,
            onSelect = onSelectKind,
            personalLabel = strings.bookPersonal,
            businessLabel = strings.bookBusiness,
            modifier = Modifier.width(196.dp),
        )
    }
}

@Composable
private fun UpdateAvailableBanner(
    versionName: String,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val isId = MemphisTheme.strings.language == AppLanguage.ID
    val cleanVersion = versionName.trim().removePrefix("v").removePrefix("V")
    MemphisCard(
        containerColor = colors.yellow,
        contentColor = colors.onMemphisAccent,
        cornerRadius = 16.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        onClick = onClick,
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
                    text = if (isId) "Update v$cleanVersion tersedia" else "Update v$cleanVersion available",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.onMemphisAccent,
                )
                Text(
                    text = if (isId) "Ketuk untuk buka Setelan & install" else "Tap to open Settings and install",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onMemphisAccent.copy(alpha = 0.8f),
                )
            }
            MemphisVectorIcon(
                icon = MemphisIcon.ArrowRight,
                tint = colors.onMemphisAccent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DraftQueueBanner(
    draftCount: Int,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    MemphisCard(
        containerColor = colors.periwinkle,
        contentColor = colors.onMemphisAccent,
        cornerRadius = 16.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.yellow)
                    .border(2.dp, colors.border, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                MemphisVectorIcon(
                    icon = MemphisIcon.Spark,
                    tint = colors.onMemphisAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.draftBannerTitle(draftCount),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.onMemphisAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = strings.home.draftBannerSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onMemphisAccent.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MemphisVectorIcon(
                icon = MemphisIcon.ArrowRight,
                tint = colors.onMemphisAccent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun PersonalHeroCard(
    monthLabel: String,
    walletName: String,
    totalBalance: Long,
    summary: MonthlySummary?,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val expense = summary?.totalExpense ?: 0L
    val income = summary?.totalIncome ?: 0L

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        showDots = true,
        dotsColor = colors.yellow,
        accentStripeColor = colors.yellow,
        cornerRadius = 20.dp,
        shadowOffset = 4.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surfaceElevated)
                    .border(1.5.dp, colors.border, RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.yellow)
                    .border(1.5.dp, colors.border, RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = walletName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = strings.home.thisMonthExpense,
            style = MaterialTheme.typography.labelLarge,
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(4.dp))
        AnimatedRupiahText(
            amount = expense,
            style = MemphisTheme.numericTypography.amountHero,
            color = colors.ink,
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatSubBlock(
                label = strings.home.incomeLabel,
                amount = income,
                containerColor = colors.teal,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            StatSubBlock(
                label = strings.home.balanceLabel,
                amount = totalBalance,
                containerColor = colors.surfaceElevated,
                useOnAccentInk = false,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun StatSubBlock(
    label: String,
    amount: Long,
    containerColor: Color,
    modifier: Modifier = Modifier,
    useOnAccentInk: Boolean = true,
) {
    val colors = MemphisTheme.colors
    val textColor = if (useOnAccentInk) colors.onMemphisAccent else colors.ink
    val labelColor = if (useOnAccentInk) colors.onMemphisAccent.copy(alpha = 0.8f) else colors.mutedInk

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .border(2.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            maxLines = 1,
        )
        AnimatedRupiahText(
            amount = amount,
            style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
            color = textColor,
        )
    }
}

@Composable
private fun CategoryPieChartCard(
    title: String,
    breakdown: List<CategoryBreakdown>,
    transactionsByCategory: Map<String, List<HomeTransactionItem>> = emptyMap(),
    onEditTx: (String) -> Unit = {},
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val shapes = listOf("square", "circle", "triangle", "diamond")
    var expandedKey by remember { mutableStateOf<String?>(null) }
    val slices = remember(breakdown, colors) {
        breakdown.mapIndexed { idx, item ->
            MemphisPieSlice(
                id = item.categoryId ?: "${item.categoryName}_$idx",
                label = item.categoryName,
                amount = item.total,
                color = colors.resolveAccent(item.colorKey),
                shapeKey = shapes[idx % shapes.size],
            )
        }
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = colors.periwinkle,
        cornerRadius = 18.dp,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(6.dp))
        MemphisSquiggle(color = colors.teal, amplitude = 3.dp, wavelength = 18.dp)
        Spacer(modifier = Modifier.height(12.dp))
        MemphisPieChart(
            slices = slices,
            otherLabel = strings.home.pieOtherLabel,
            emptyLabel = strings.home.pieChartEmpty,
        )
        if (breakdown.isNotEmpty() && transactionsByCategory.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                breakdown.forEach { item ->
                    val key = item.categoryId ?: "__uncategorized__"
                    val isOpen = expandedKey == key
                    val items = transactionsByCategory[key].orEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceElevated)
                            .border(1.5.dp, if (isOpen) colors.resolveAccent(item.colorKey) else colors.border, RoundedCornerShape(12.dp))
                            .clickable { expandedKey = if (isOpen) null else key }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${item.categoryName} (${item.transactionCount})",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = Rupiah.format(item.total),
                                style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                                color = colors.ink,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            MemphisVectorIcon(
                                icon = MemphisIcon.ArrowRight,
                                tint = colors.mutedInk,
                                modifier = Modifier.size(14.dp).rotate(if (isOpen) 90f else 0f),
                            )
                        }
                        AnimatedVisibility(visible = isOpen) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items.forEach { tx ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.surface)
                                            .clickable { onEditTx(tx.id) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tx.note.ifBlank { tx.title },
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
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
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonalDailyChartCard(
    bars: List<DailyExpenseBar>,
    topCategories: List<CategoryBreakdown>,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val maxAmount = bars.maxOfOrNull { it.amount } ?: 0L
    val chartEntries = bars.map { bar ->
        val barColor = when {
            bar.amount > 0L && bar.amount == maxAmount -> colors.coral
            bar.isToday -> colors.yellow
            else -> colors.teal
        }
        MemphisBarEntry(
            label = IndonesianFormatters.shortDayName(bar.date.dayOfWeek, strings.language),
            value = bar.amount,
            color = barColor,
            valueLabel = if (bar.amount > 0L) {
                IndonesianFormatters.formatCompactRupiah(bar.amount, strings.language)
            } else {
                null
            },
        )
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        cornerRadius = 18.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = strings.home.dailyChartTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
            )
            Text(
                text = strings.home.last7Days,
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedInk,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        MemphisSquiggle(color = colors.coral, amplitude = 3.dp, wavelength = 18.dp)
        Spacer(modifier = Modifier.height(10.dp))

        MemphisBarChart(
            entries = chartEntries,
            chartHeight = 128.dp,
            emptyLabel = strings.home.noExpense7Days,
        )

        if (topCategories.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = strings.home.topCategories,
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedInk,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topCategories.forEach { cat ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.resolveAccent(cat.colorKey))
                            .border(1.5.dp, colors.border, RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "${cat.categoryName} · ${IndonesianFormatters.formatCompactRupiah(cat.total, strings.language)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onMemphisAccent,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusinessHeroCard(
    walletLabel: String,
    summary: BusinessSummary,
    partnerSplits: List<PartnerSplitItem>,
    businessWallets: List<Wallet> = emptyList(),
    personalWallets: List<Wallet> = emptyList(),
    onWithdrawProfit: (partnerId: String, amount: Long, sourceWalletId: String, destWalletId: String?, note: String) -> Unit = { _, _, _, _, _ -> },
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID
    val hasPositiveSurplus = summary.surplus > 0L
    val hasAnyWithdrawn = partnerSplits.any { it.profitWithdrawn > 0L }
    var withdrawTargetPartnerId by remember { mutableStateOf<String?>(null) }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = colors.teal,
        showDots = true,
        dotsColor = colors.teal,
        cornerRadius = 20.dp,
        shadowOffset = 4.dp,
    ) {
        Text(
            text = "${strings.home.businessCashPrefix} · ${walletLabel.uppercase()}",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.mutedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        AnimatedRupiahText(
            amount = summary.cashTotal,
            style = MemphisTheme.numericTypography.amountHero,
            color = colors.ink,
        )

        Spacer(modifier = Modifier.height(14.dp))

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
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.yellow)
                    .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = strings.home.capitalRightLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                )
                AnimatedRupiahText(
                    amount = summary.totalCapitalRight,
                    style = MemphisTheme.numericTypography.amountCard,
                    color = colors.onMemphisAccent,
                )
                Text(
                    text = strings.home.workingCapitalLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onMemphisAccent.copy(alpha = 0.8f),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (hasPositiveSurplus) colors.teal else colors.coral)
                    .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = strings.home.profitSurplusLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                )
                AnimatedRupiahText(
                    amount = summary.surplus,
                    style = MemphisTheme.numericTypography.amountCard,
                    color = colors.onMemphisAccent,
                )
                Text(
                    text = if (hasPositiveSurplus) strings.home.readyToSplit else strings.home.notBreakEven,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onMemphisAccent.copy(alpha = 0.8f),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceElevated)
                .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.home.profitSplitTitle,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
                if (partnerSplits.isNotEmpty() && businessWallets.isNotEmpty() && (hasPositiveSurplus || hasAnyWithdrawn)) {
                    val defaultPartnerId = partnerSplits.firstOrNull { !it.isSelf }?.partnerId
                        ?: partnerSplits.first().partnerId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.teal)
                            .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                            .clickable { withdrawTargetPartnerId = defaultPartnerId }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (isId) "Tarik Untung" else "Withdraw",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.onMemphisAccent,
                        )
                    }
                }
            }

            if ((!hasPositiveSurplus && !hasAnyWithdrawn) || partnerSplits.isEmpty()) {
                Text(
                    text = if (partnerSplits.isEmpty()) {
                        strings.home.addPartnerHint
                    } else {
                        strings.home.notBreakEven
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedInk,
                )
            } else {
                partnerSplits.forEach { split ->
                    val pct = split.shareBps / 100
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = businessWallets.isNotEmpty()) {
                                withdrawTargetPartnerId = split.partnerId
                            }
                            .padding(vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${split.name} ($pct%)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (split.profitWithdrawn > 0L) {
                                    if (isId) "Sisa ${Rupiah.format(split.profitShare)}" else "Left ${Rupiah.format(split.profitShare)}"
                                } else {
                                    Rupiah.format(split.profitShare)
                                },
                                style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                                color = if (split.profitShare < 0L) colors.coral else colors.ink,
                            )
                        }
                        if (split.profitWithdrawn > 0L) {
                            Text(
                                text = if (isId) {
                                    "Hak ${Rupiah.format(split.profitEarned)} · Ditarik ${Rupiah.format(split.profitWithdrawn)}"
                                } else {
                                    "Earned ${Rupiah.format(split.profitEarned)} · Taken ${Rupiah.format(split.profitWithdrawn)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedInk,
                            )
                        }
                    }
                }
            }
        }
    }

    val activeWithdrawPartnerId = withdrawTargetPartnerId
    if (activeWithdrawPartnerId != null && partnerSplits.isNotEmpty() && businessWallets.isNotEmpty()) {
        ProfitWithdrawalDialog(
            initialPartnerId = activeWithdrawPartnerId,
            partnerSplits = partnerSplits,
            businessWallets = businessWallets,
            personalWallets = personalWallets,
            onDismiss = { withdrawTargetPartnerId = null },
            onConfirm = { partnerId, amount, sourceWalletId, destWalletId, note ->
                onWithdrawProfit(partnerId, amount, sourceWalletId, destWalletId, note)
                withdrawTargetPartnerId = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfitWithdrawalDialog(
    initialPartnerId: String,
    partnerSplits: List<PartnerSplitItem>,
    businessWallets: List<Wallet>,
    personalWallets: List<Wallet>,
    onDismiss: () -> Unit,
    onConfirm: (partnerId: String, amount: Long, sourceWalletId: String, destWalletId: String?, note: String) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID

    var selectedPartnerId by remember(initialPartnerId) { mutableStateOf(initialPartnerId) }
    val selectedPartner = partnerSplits.firstOrNull { it.partnerId == selectedPartnerId } ?: partnerSplits.first()
    var amountText by remember(selectedPartnerId) { mutableStateOf("") }
    var sourceWalletId by remember(businessWallets) { mutableStateOf(businessWallets.first().id) }
    var destWalletId by remember(selectedPartnerId, personalWallets) {
        mutableStateOf(
            if (selectedPartner.isSelf) personalWallets.firstOrNull()?.id else null,
        )
    }
    var noteText by remember(selectedPartnerId) { mutableStateOf("") }

    val parsedAmount = amountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val remainingAfter = selectedPartner.profitShare - parsedAmount
    val isOverdrawn = parsedAmount > 0L && remainingAfter < 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.ink,
        textContentColor = colors.ink,
        title = {
            Text(
                text = if (isId) "Catat Penarikan Untung" else "Record Profit Withdrawal",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isId) "Pilih Partner" else "Select Partner",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.mutedInk,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    partnerSplits.forEach { split ->
                        MemphisChip(
                            selected = split.partnerId == selectedPartner.partnerId,
                            onClick = { selectedPartnerId = split.partnerId },
                            label = "${split.name} (${split.shareBps / 100}%)",
                            selectedColor = colors.teal,
                            unselectedColor = colors.surfaceElevated,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isId) "Total hak untung" else "Total earned",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedInk,
                        )
                        Text(
                            text = Rupiah.format(selectedPartner.profitEarned),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isId) "Sudah ditarik" else "Already withdrawn",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedInk,
                        )
                        Text(
                            text = Rupiah.format(selectedPartner.profitWithdrawn),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isId) "Sisa hak sekarang" else "Current remaining",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        Text(
                            text = Rupiah.format(selectedPartner.profitShare),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (selectedPartner.profitShare >= 0L) colors.teal else colors.coral,
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        amountText = input.filter { it.isDigit() }.take(12)
                    },
                    label = { Text(if (isId) "Nominal Ditarik (Rp)" else "Withdrawal Amount (Rp)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    visualTransformation = RupiahThousandVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = memphisTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (selectedPartner.profitShare > 0L) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val rem = selectedPartner.profitShare
                        listOf(
                            "25%" to (rem * 25L / 100L),
                            "50%" to (rem / 2L),
                            (if (isId) "Semua Sisa" else "All Left") to rem,
                        ).forEach { (label, presetVal) ->
                            if (presetVal > 0L) {
                                MemphisChip(
                                    selected = parsedAmount == presetVal,
                                    onClick = { amountText = presetVal.toString() },
                                    label = label,
                                    selectedColor = colors.yellow,
                                    unselectedColor = colors.surfaceElevated,
                                )
                            }
                        }
                    }
                }

                if (parsedAmount > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isOverdrawn) colors.coral.copy(alpha = 0.18f) else colors.teal.copy(alpha = 0.16f))
                            .border(
                                1.5.dp,
                                if (isOverdrawn) colors.coral else colors.teal,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isId) "Sisa setelah ditarik" else "Remaining after",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        Text(
                            text = Rupiah.format(remainingAfter),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (isOverdrawn) colors.coral else colors.teal,
                        )
                    }
                    if (isOverdrawn) {
                        Text(
                            text = if (isId) {
                                "Nominal melebihi sisa hak untung ${selectedPartner.name} (sisa akan minus)."
                            } else {
                                "Amount exceeds ${selectedPartner.name}'s remaining share (balance will go negative)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.coral,
                        )
                    }
                }

                if (businessWallets.size > 1) {
                    Text(
                        text = if (isId) "Dari Dompet Usaha" else "From Business Wallet",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.mutedInk,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        businessWallets.forEach { w ->
                            MemphisChip(
                                selected = sourceWalletId == w.id,
                                onClick = { sourceWalletId = w.id },
                                label = w.name,
                                selectedColor = colors.periwinkle,
                                unselectedColor = colors.surfaceElevated,
                            )
                        }
                    }
                }

                Text(
                    text = if (isId) "Tujuan Transfer" else "Destination",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.mutedInk,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MemphisChip(
                        selected = destWalletId == null,
                        onClick = { destWalletId = null },
                        label = if (isId) "Rekening Luar" else "External Account",
                        selectedColor = colors.periwinkle,
                        unselectedColor = colors.surfaceElevated,
                    )
                    personalWallets.forEach { w ->
                        MemphisChip(
                            selected = destWalletId == w.id,
                            onClick = { destWalletId = w.id },
                            label = w.name,
                            selectedColor = colors.teal,
                            unselectedColor = colors.surfaceElevated,
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(if (isId) "Catatan (opsional)" else "Note (optional)") },
                    singleLine = true,
                    colors = memphisTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedAmount > 0L,
                onClick = {
                    onConfirm(
                        selectedPartner.partnerId,
                        parsedAmount,
                        sourceWalletId,
                        destWalletId,
                        noteText,
                    )
                },
            ) {
                Text(
                    text = if (isId) "Simpan Penarikan" else "Save Withdrawal",
                    color = if (parsedAmount > 0L) colors.teal else colors.mutedInk,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isId) "Batal" else "Cancel",
                    color = colors.mutedInk,
                )
            }
        },
    )
}

@Composable
private fun BusinessKpiRow(
    omzet: Long,
    unpaidReceivables: Long,
    onOpenSales: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MemphisCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            containerColor = colors.surface,
            contentColor = colors.ink,
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text(
                text = strings.home.monthlyOmzetLabel,
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedInk,
            )
            Spacer(modifier = Modifier.height(6.dp))
            AnimatedRupiahText(
                amount = omzet,
                style = MemphisTheme.numericTypography.amountCard,
                color = colors.ink,
            )
        }

        MemphisCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            containerColor = if (unpaidReceivables > 0L) colors.coral else colors.surface,
            contentColor = if (unpaidReceivables > 0L) colors.onMemphisAccent else colors.ink,
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(14.dp),
            onClick = onOpenSales,
        ) {
            val subInk = if (unpaidReceivables > 0L) {
                colors.onMemphisAccent.copy(alpha = 0.85f)
            } else {
                colors.mutedInk
            }
            val mainInk = if (unpaidReceivables > 0L) colors.onMemphisAccent else colors.ink
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.home.unpaidLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = subInk,
                )
                MemphisVectorIcon(
                    icon = MemphisIcon.ArrowRight,
                    tint = mainInk,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            AnimatedRupiahText(
                amount = unpaidReceivables,
                style = MemphisTheme.numericTypography.amountCard,
                color = mainInk,
            )
        }
    }
}

@Composable
private fun BusinessMonthlyCostCard(
    costs: List<CategoryBreakdown>,
    transactionsByCategory: Map<String, List<HomeTransactionItem>> = emptyMap(),
    onEditTx: (String) -> Unit = {},
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val maxCost = costs.maxOfOrNull { it.total }?.coerceAtLeast(1L) ?: 1L
    var expandedKey by remember { mutableStateOf<String?>(null) }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        cornerRadius = 18.dp,
    ) {
        Text(
            text = strings.home.businessMonthlyCostTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (costs.isEmpty()) {
            Text(
                text = strings.home.businessNoCostThisMonth,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedInk,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                costs.forEach { item ->
                    val key = item.categoryId ?: "__uncategorized__"
                    val isOpen = expandedKey == key
                    val items = transactionsByCategory[key].orEmpty()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expandedKey = if (isOpen) null else key }
                            .padding(vertical = 2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${item.categoryName} (${item.transactionCount})",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Rupiah.format(item.total),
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
                            progress = (item.total.toFloat() / maxCost.toFloat()).coerceIn(0f, 1f),
                            fillColor = colors.resolveAccent(item.colorKey),
                            height = 14.dp,
                        )
                        AnimatedVisibility(visible = isOpen && items.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items.forEach { tx ->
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

@Composable
private fun SyncStatusPillRow(
    syncStatus: id.kasaku.app.sync.SheetsSyncStatus = id.kasaku.app.sync.SheetsSyncStatus.Idle(),
    onTapSync: () -> Unit = {},
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID
    val (label, dotColor) = when (syncStatus) {
        is id.kasaku.app.sync.SheetsSyncStatus.Syncing ->
            (if (isId) "Menyinkronkan ke Google Sheets..." else "Syncing to Google Sheets...") to colors.yellow
        is id.kasaku.app.sync.SheetsSyncStatus.Offline ->
            (if (isId) "Offline — menunggu koneksi" else "Offline — waiting for connection") to colors.coral
        is id.kasaku.app.sync.SheetsSyncStatus.Error ->
            (if (isId) "Sync gagal — ketuk coba lagi" else "Sync failed — tap to retry") to colors.coral
        is id.kasaku.app.sync.SheetsSyncStatus.Idle -> {
            if (syncStatus.lastSyncedAtMillis > 0L) {
                val t = IndonesianFormatters.formatShortDateTime(syncStatus.lastSyncedAtMillis, strings.language)
                (if (isId) "Auto-sync aktif · Terakhir $t" else "Auto-sync on · Last $t") to colors.teal
            } else {
                strings.home.syncLocalBanner to colors.periwinkle
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceElevated)
            .border(1.5.dp, colors.border, RoundedCornerShape(24.dp))
            .clickable(onClick = onTapSync)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BudgetStatusCard(
    budgets: List<id.kasaku.app.domain.ledger.BudgetStatusItem>,
) {
    val colors = MemphisTheme.colors
    val isId = MemphisTheme.strings.language == AppLanguage.ID
    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = if (budgets.any { it.isOver }) colors.coral else if (budgets.any { it.isWarning }) colors.yellow else colors.teal,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Text(
            text = if (isId) "Budget Bulan Ini" else "Monthly Budgets",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            budgets.forEach { b ->
                val barColor = when {
                    b.isOver -> colors.coral
                    b.isWarning -> colors.yellow
                    else -> colors.teal
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${b.label}${if (b.isOver) " (OVER)" else if (b.isWarning) " (${b.percent}%)" else ""}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        Text(
                            text = "${Rupiah.format(b.spent)} / ${Rupiah.format(b.limit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedInk,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.background)
                            .border(1.dp, colors.border, RoundedCornerShape(5.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(b.fraction)
                                .background(barColor),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyBusinessSetupCard(
    onOpenSettings: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = colors.teal,
        showDots = true,
        dotsColor = colors.teal,
        cornerRadius = 20.dp,
        shadowOffset = 4.dp,
    ) {
        Text(
            text = strings.home.businessEmptySetupTitle,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = strings.home.businessEmptySetupSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(16.dp))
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
            Text(text = strings.home.openBusinessSettingsCta)
        }
    }
}

@Composable
private fun EmptyTransactionsCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    ctaLabel: String,
    onCtaClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        cornerRadius = 18.dp,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(14.dp))
        MemphisButton(
            onClick = onCtaClick,
            containerColor = accentColor,
            modifier = Modifier.fillMaxWidth(),
        ) {
            MemphisVectorIcon(
                icon = MemphisIcon.Add,
                tint = colors.onMemphisAccent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = ctaLabel)
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    badgeText: String? = null,
    scanCtaLabel: String? = null,
    onScanClick: (() -> Unit)? = null,
) {
    val colors = MemphisTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
            if (badgeText != null) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mutedInk,
                )
            }
        }
        if (scanCtaLabel != null && onScanClick != null) {
            MemphisChip(
                selected = true,
                onClick = onScanClick,
                label = scanCtaLabel,
                selectedColor = colors.periwinkle,
            )
        }
    }
}

@Composable
private fun HomeTransactionRow(
    item: HomeTransactionItem,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val amountPrefix = when (item.type) {
        TxType.INCOME -> "+"
        TxType.EXPENSE -> "-"
        TxType.TRANSFER -> ""
    }
    val displayTitle = if (item.sourceWalletName.isNotBlank() || item.merchant.isNotBlank() || item.note.isNotBlank()) {
        val walletLabel = item.sourceWalletName.ifBlank { strings.walletDefaultName }
        when {
            item.merchant.isNotBlank() -> item.merchant
            item.type == TxType.TRANSFER -> {
                if (item.destWalletName != null) "$walletLabel · ${item.destWalletName}" else strings.txTransfer
            }
            item.hasCategory -> item.categoryName
            item.note.isNotBlank() -> item.note
            else -> when (item.type) {
                TxType.EXPENSE -> strings.txExpense
                TxType.INCOME -> strings.txIncome
                TxType.TRANSFER -> strings.txTransfer
            }
        }
    } else {
        item.title
    }
    val resolvedCategory = when {
        item.type == TxType.TRANSFER -> when (item.capitalEffect) {
            CapitalEffect.CAPITAL_IN -> strings.capitalInLabel
            CapitalEffect.CAPITAL_OUT -> strings.capitalOutLabel
            CapitalEffect.PROFIT_SHARE -> strings.capitalProfitShareBadge
            CapitalEffect.NONE -> strings.txTransfer
        }
        item.hasCategory -> item.categoryName
        else -> strings.uncategorized
    }
    val displaySubtitle = if (item.sourceWalletName.isNotBlank()) {
        buildList {
            add(item.sourceWalletName)
            if (item.type == TxType.TRANSFER && item.destWalletName != null) {
                add("${strings.transferToPrefix} ${item.destWalletName}")
            } else {
                add(resolvedCategory)
            }
            if (item.note.isNotBlank() && item.note != displayTitle) {
                add(item.note)
            }
        }.joinToString(" · ")
    } else {
        item.subtitle
    }
    val displayDate = if (item.occurredAtMillis > 0L) {
        IndonesianFormatters.formatShortDateTime(item.occurredAtMillis, strings.language)
    } else {
        item.dateLabel
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        cornerRadius = 16.dp,
        shadowOffset = 2.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CategoryGlyph(
                iconKey = item.categoryIconKey,
                colorKey = item.categoryColorKey,
                size = 42.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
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
                    maxLines = 1,
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "$amountPrefix${Rupiah.format(item.amount)}",
                    style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                    maxLines = 1,
                )
                val showTypeBadge = item.type == TxType.INCOME || item.type == TxType.TRANSFER
                val showCapitalBadge = item.capitalEffect != CapitalEffect.NONE
                if (showTypeBadge || showCapitalBadge) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showTypeBadge) {
                            val (typeLabel, typeColor) = when (item.type) {
                                TxType.INCOME -> strings.txIncomeBadge to colors.teal
                                TxType.TRANSFER -> strings.txTransfer to colors.periwinkle
                                TxType.EXPENSE -> "" to colors.surfaceElevated
                            }
                            TransactionRowBadge(label = typeLabel, containerColor = typeColor)
                        }
                        if (showCapitalBadge) {
                            val effectLabel = when (item.capitalEffect) {
                                CapitalEffect.CAPITAL_IN -> strings.capitalInBadge
                                CapitalEffect.CAPITAL_OUT -> strings.capitalOutBadge
                                CapitalEffect.PROFIT_SHARE -> strings.capitalProfitShareBadge
                                CapitalEffect.NONE -> ""
                            }
                            val effectColor = when (item.capitalEffect) {
                                CapitalEffect.CAPITAL_IN -> colors.yellow
                                CapitalEffect.CAPITAL_OUT -> colors.periwinkle
                                CapitalEffect.PROFIT_SHARE -> colors.teal
                                CapitalEffect.NONE -> colors.surfaceElevated
                            }
                            TransactionRowBadge(label = effectLabel, containerColor = effectColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionRowBadge(
    label: String,
    containerColor: Color,
) {
    val colors = MemphisTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.onMemphisAccent,
            maxLines = 1,
        )
    }
}

@Composable
private fun EquipmentCapitalCard(
    summary: EquipmentCapitalSummary,
    operatingPool: Long,
    canQuickTopUp: Boolean,
    onSaveConfig: (target: Long, refillPercent: Int) -> Unit,
    onQuickTopUp: (amount: Long, note: String) -> Unit,
) {
    val colors = MemphisTheme.colors
    val isId = MemphisTheme.strings.language == AppLanguage.ID
    var showConfigDialog by remember { mutableStateOf(false) }
    var showTopUpDialog by remember { mutableStateOf(false) }

    val refillPct = summary.refillBps / 100
    val statusLabel = when {
        !summary.isConfigured -> if (isId) "BELUM DIATUR" else "NOT SET"
        summary.isRefillActive -> if (isId) "REFILL $refillPct% AKTIF" else "REFILL $refillPct% ON"
        else -> if (isId) "PENUH 100%" else "FULL 100%"
    }
    val statusColor = when {
        !summary.isConfigured -> colors.periwinkle
        summary.isRefillActive -> colors.yellow
        else -> colors.teal
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = statusColor,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isId) "Capital & Peralatan" else "Equipment Capital",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
            TransactionRowBadge(label = statusLabel, containerColor = statusColor)
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (summary.isConfigured) {
            val pctInt = (summary.progressFraction * 100f).toInt()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.background)
                    .border(1.5.dp, colors.border, RoundedCornerShape(6.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(summary.progressFraction)
                        .background(statusColor),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${Rupiah.format(summary.balance)} / ${Rupiah.format(summary.target)} ($pctInt%)",
                style = MemphisTheme.numericTypography.amountRow.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isId) "Dana Bahan Baku" else "Operating Pool",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedInk,
                )
                Text(
                    text = Rupiah.format(operatingPool),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
            }
            if (summary.borrowedFromOperating > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isId) "Tarik dari Bahan Baku" else "Borrowed from Operating",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.coral,
                    )
                    Text(
                        text = Rupiah.format(summary.borrowedFromOperating),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.coral,
                    )
                }
            }
            if (summary.totalRefilledFromSales > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isId) "Terkumpul dari 30% modal" else "Refilled from sales modal",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                    )
                    Text(
                        text = Rupiah.format(summary.totalRefilledFromSales),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.teal,
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isId) {
                    "Refill diambil dari $refillPct% HPP/modal pesanan PAID sampai 100%. Keuntungan berdua tidak tersentuh."
                } else {
                    "Refills from $refillPct% of paid-order HPP/modal until 100%. Shared profit is never touched."
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedInk,
            )
        } else {
            Text(
                text = if (isId) {
                    "Atur target Capital awal agar pembelian peralatan terpisah dari Dana Bahan Baku dan otomatis terisi ulang 30% dari modal."
                } else {
                    "Set an Equipment Capital target to separate tool purchases from operating funds and auto-refill 30% from HPP."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisButton(
                onClick = { showConfigDialog = true },
                containerColor = colors.periwinkle,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (isId) "ATUR TARGET" else "SET TARGET",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    maxLines = 1,
                )
            }
            MemphisButton(
                onClick = { showTopUpDialog = true },
                containerColor = colors.teal,
                enabled = canQuickTopUp,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (isId) "+ ISI CAPITAL" else "+ TOP UP",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    maxLines = 1,
                )
            }
        }
    }

    if (showConfigDialog) {
        var targetInput by remember { mutableStateOf(summary.target.takeIf { it > 0L }?.toString().orEmpty()) }
        var pctInput by remember { mutableStateOf(refillPct.toString()) }
        AlertDialog(
            onDismissRequest = { showConfigDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.ink,
            title = {
                Text(
                    text = if (isId) "Atur Target Capital" else "Set Capital Target",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it.filter(Char::isDigit) },
                        label = { Text(if (isId) "Target Capital Awal (Rp)" else "Target Capital (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = RupiahThousandVisualTransformation(),
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pctInput,
                        onValueChange = { pctInput = it.filter(Char::isDigit).take(3) },
                        label = { Text(if (isId) "Persen Refill dari Modal (%)" else "Refill % from HPP/Modal") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val t = Rupiah.parse(targetInput) ?: 0L
                        val p = pctInput.toIntOrNull()?.coerceIn(0, 100) ?: 30
                        onSaveConfig(t, p)
                        showConfigDialog = false
                    },
                ) {
                    Text(if (isId) "SIMPAN" else "SAVE", fontWeight = FontWeight.ExtraBold, color = colors.ink)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfigDialog = false }) {
                    Text(if (isId) "BATAL" else "CANCEL", color = colors.mutedInk)
                }
            },
        )
    }

    if (showTopUpDialog) {
        var amountInput by remember { mutableStateOf("") }
        var noteInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTopUpDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.ink,
            title = {
                Text(
                    text = if (isId) "Isi Dana ke Capital" else "Top Up Equipment Capital",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isId) {
                            "Transfer dana pribadi langsung ke Capital/Peralatan tanpa mengganggu Dana Bahan Baku."
                        } else {
                            "Transfer personal funds directly to Capital/Equipment without affecting operating funds."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it.filter(Char::isDigit) },
                        label = { Text(if (isId) "Nominal (Rp)" else "Amount (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = RupiahThousandVisualTransformation(),
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text(if (isId) "Catatan (opsional)" else "Note (optional)") },
                        singleLine = true,
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val amt = Rupiah.parse(amountInput) ?: 0L
                        if (amt > 0L) {
                            onQuickTopUp(amt, noteInput)
                            showTopUpDialog = false
                        }
                    },
                ) {
                    Text(if (isId) "SETOR CAPITAL" else "TOP UP", fontWeight = FontWeight.ExtraBold, color = colors.ink)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTopUpDialog = false }) {
                    Text(if (isId) "BATAL" else "CANCEL", color = colors.mutedInk)
                }
            },
        )
    }
}
