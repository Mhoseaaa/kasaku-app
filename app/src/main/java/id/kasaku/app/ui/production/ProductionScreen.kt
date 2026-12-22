package id.kasaku.app.ui.production

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.domain.production.HppLineBreakdown
import id.kasaku.app.domain.production.MaterialStockStatus
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisMotionSpecs
import id.kasaku.app.ui.components.MemphisSquiggle
import id.kasaku.app.ui.components.MemphisSwipeActionRow
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.RupiahThousandVisualTransformation
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductionScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProductionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()

    var displayedStatus by remember { mutableStateOf<ProductionStatus?>(null) }
    LaunchedEffect(uiState.status) {
        val current = uiState.status
        if (current != null) {
            displayedStatus = current
            delay(3000L)
            viewModel.clearStatus()
        }
    }

    var showMaterialDialog by remember { mutableStateOf(false) }
    var editingMaterial by remember { mutableStateOf<Material?>(null) }
    var showRecipeDialog by remember { mutableStateOf(false) }
    var recipePreselectedProductId by remember { mutableStateOf<String?>(null) }
    var showCreateProductRecipeDialog by remember { mutableStateOf(false) }
    var utilityDialogTarget by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var restockMaterial by remember { mutableStateOf<Material?>(null) }
    var opnameStock by remember { mutableStateOf<MaterialStockStatus?>(null) }
    var deleteProductCandidate by remember { mutableStateOf<Product?>(null) }
    var stockKindFilter by remember { mutableStateOf<MaterialKind?>(null) }
    var expandedVariantId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteLabel by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var localVariantHpps by remember { mutableStateOf(uiState.variantHpps) }
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val reorderableListState = rememberReorderableLazyListState(
        lazyListState = listState,
        scrollThresholdPadding = PaddingValues(bottom = navigationBarBottom),
    ) { from, to ->
        val fromId = (from.key as? String)?.removePrefix("hpp_") ?: return@rememberReorderableLazyListState
        val toId = (to.key as? String)?.removePrefix("hpp_") ?: return@rememberReorderableLazyListState
        val fromIdx = localVariantHpps.indexOfFirst { it.variantId == fromId }
        val toIdx = localVariantHpps.indexOfFirst { it.variantId == toId }
        if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
            localVariantHpps = localVariantHpps.toMutableList().apply {
                add(toIdx, removeAt(fromIdx))
            }
        }
    }
    LaunchedEffect(uiState.variantHpps, reorderableListState.isAnyItemDragging) {
        if (!reorderableListState.isAnyItemDragging) {
            localVariantHpps = uiState.variantHpps
        }
    }

    fun persistVariantOrder() {
        viewModel.updateVariantOrder(localVariantHpps.map { it.variantId })
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 36.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "prod_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MemphisChip(
                            selected = false,
                            onClick = onBack,
                            label = strings.actionBack,
                            unselectedColor = colors.surface,
                        )
                        Text(
                            text = strings.production.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    MemphisSquiggle(color = colors.teal, amplitude = 3.dp, wavelength = 18.dp)
                }
            }

            if (!uiState.hasBusinessBook) {
                item(key = "prod_no_biz") {
                    MemphisCard(
                        containerColor = colors.surface,
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Text(
                            text = strings.production.noBusinessTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.production.noBusinessSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedInk,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        MemphisButton(
                            onClick = onOpenSettings,
                            containerColor = colors.teal,
                        ) {
                            Text(strings.actionOpenSettings)
                        }
                    }
                }
            } else {
                item(key = "prod_tabs") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MemphisChip(
                            selected = uiState.selectedTab == ProductionTab.HPP,
                            onClick = { viewModel.selectTab(ProductionTab.HPP) },
                            label = "${strings.production.tabHpp} (${uiState.variantHpps.size})",
                            selectedColor = colors.yellow,
                        )
                        MemphisChip(
                            selected = uiState.selectedTab == ProductionTab.STOCK,
                            onClick = { viewModel.selectTab(ProductionTab.STOCK) },
                            label = "${strings.production.tabStock} (${uiState.materialStocks.size})",
                            selectedColor = colors.teal,
                        )
                        MemphisChip(
                            selected = uiState.selectedTab == ProductionTab.PRICE_HIKES,
                            onClick = { viewModel.selectTab(ProductionTab.PRICE_HIKES) },
                            label = "${strings.production.tabPriceHikes} (${uiState.materialPrices.size})",
                            selectedColor = colors.coral,
                        )
                        if (uiState.selectedTab != ProductionTab.HPP) {
                            val isId = strings.language == AppLanguage.ID
                            val sortLabel = when (uiState.listSort) {
                                ProductionListSort.DEFAULT -> if (isId) "Urutan: Prioritas" else "Sort: Priority"
                                ProductionListSort.NEWEST -> if (isId) "Urutan: Terbaru" else "Sort: Newest"
                                ProductionListSort.OLDEST -> if (isId) "Urutan: Terlama" else "Sort: Oldest"
                            }
                            MemphisChip(
                                selected = uiState.listSort != ProductionListSort.DEFAULT,
                                onClick = viewModel::cycleListSort,
                                label = sortLabel,
                                selectedColor = colors.periwinkle,
                                unselectedColor = colors.surface,
                            )
                        }
                    }
                }

                item(key = "prod_product_filter_and_search") {
                    val isId = strings.language == AppLanguage.ID
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MemphisChip(
                                selected = uiState.selectedProductId == null,
                                onClick = { viewModel.selectProductFilter(null) },
                                label = if (isId) "Semua" else "All",
                                selectedColor = colors.periwinkle,
                            )
                            uiState.products.forEach { product ->
                                MemphisChip(
                                    selected = uiState.selectedProductId == product.id,
                                    onClick = {
                                        val next = if (uiState.selectedProductId == product.id) null else product.id
                                        viewModel.selectProductFilter(next)
                                    },
                                    label = product.name,
                                    selectedColor = colors.yellow,
                                )
                            }
                            MemphisChip(
                                selected = true,
                                onClick = { showCreateProductRecipeDialog = true },
                                label = "+ ADD",
                                selectedColor = colors.teal,
                            )
                            val activeProduct = uiState.products.firstOrNull { it.id == uiState.selectedProductId }
                            if (activeProduct != null) {
                                MemphisChip(
                                    selected = true,
                                    onClick = { deleteProductCandidate = activeProduct },
                                    label = if (isId) "HAPUS" else "DELETE",
                                    selectedColor = colors.coral,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            placeholder = {
                                Text(
                                    text = if (isId) {
                                        "Cari bahan, kemasan, atau varian..."
                                    } else {
                                        "Search ingredients, packaging, or variants..."
                                    },
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = memphisTextFieldColors(),
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    TextButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Text(
                                            text = "×",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = colors.ink,
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                when (uiState.selectedTab) {
                    ProductionTab.HPP -> {
                        item(key = "hpp_policy") {
                            MemphisCard(
                                containerColor = colors.surface,
                                contentPadding = PaddingValues(14.dp),
                            ) {
                                Text(
                                    text = strings.production.policyLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.ink,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        HppPricePolicy.HIGHEST to strings.production.policyHighest,
                                        HppPricePolicy.LATEST to strings.production.policyLatest,
                                        HppPricePolicy.AVERAGE to strings.production.policyAverage,
                                    ).forEach { (policy, label) ->
                                        MemphisChip(
                                            selected = uiState.policy == policy,
                                            onClick = { viewModel.setPricePolicy(policy) },
                                            label = label,
                                            selectedColor = colors.yellow,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                val isId = strings.language == AppLanguage.ID
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MemphisButton(
                                        onClick = { showCreateProductRecipeDialog = true },
                                        containerColor = colors.yellow,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        MemphisVectorIcon(
                                            icon = MemphisIcon.Add,
                                            tint = colors.onMemphisAccent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isId) "Resep Baru" else "New Recipe",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    MemphisButton(
                                        onClick = {
                                            recipePreselectedProductId = uiState.selectedProductId ?: uiState.products.firstOrNull()?.id
                                            showRecipeDialog = true
                                        },
                                        enabled = uiState.products.isNotEmpty(),
                                        containerColor = colors.teal,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        MemphisVectorIcon(
                                            icon = MemphisIcon.Add,
                                            tint = colors.onMemphisAccent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isId) "Item Resep" else "Recipe Item",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        if (localVariantHpps.isEmpty()) {
                            item(key = "hpp_empty") {
                                EmptyCard(
                                    title = strings.production.hppEmptyTitle,
                                    subtitle = strings.production.hppEmptySubtitle,
                                )
                            }
                        } else {
                            item(key = "hpp_reorder_hint") {
                                Text(
                                    text = if (strings.language == id.kasaku.app.data.preferences.AppLanguage.ID) {
                                        "Ketuk kartu untuk buka rincian • Tahan & geser untuk urutkan"
                                    } else {
                                        "Tap card to expand • Hold & drag to reorder"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.mutedInk,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            items(localVariantHpps, key = { "hpp_${it.variantId}" }) { res ->
                                val isExpanded = expandedVariantId == res.variantId
                                val summaryText = if (strings.language == AppLanguage.ID) {
                                    "HPP ${Rupiah.format(res.totalHpp)}  |  Jual ${Rupiah.format(res.sellingPrice)}  |  Margin ${String.format(Locale.US, "%.0f%%", res.marginPercent)}"
                                } else {
                                    "COGS ${Rupiah.format(res.totalHpp)}  |  Sell ${Rupiah.format(res.sellingPrice)}  |  Margin ${String.format(Locale.US, "%.0f%%", res.marginPercent)}"
                                }
                                ReorderableItem(
                                    state = reorderableListState,
                                    key = "hpp_${res.variantId}",
                                    modifier = Modifier.fillMaxWidth(),
                                ) { isDragging ->
                                    MemphisCard(
                                        modifier = if (isDragging) {
                                            Modifier.graphicsLayer {
                                                scaleX = 1.02f
                                                scaleY = 1.02f
                                            }
                                        } else {
                                            Modifier
                                        },
                                        containerColor = colors.surface,
                                        borderColor = if (isDragging) colors.yellow else colors.border,
                                        contentPadding = PaddingValues(14.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    expandedVariantId = if (isExpanded) null else res.variantId
                                                },
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            // Immediate vertical drag handle (no long-press required when grabbing the grip!)
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .draggableHandle(
                                                        onDragStarted = {
                                                            expandedVariantId = null
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDragStopped = { persistVariantOrder() },
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                            ) {
                                                repeat(3) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(14.dp)
                                                            .height(2.dp)
                                                            .clip(RoundedCornerShape(50))
                                                            .background(colors.mutedInk.copy(alpha = 0.7f)),
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .longPressDraggableHandle(
                                                        onDragStarted = {
                                                            expandedVariantId = null
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDragStopped = { persistVariantOrder() },
                                                    ),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = res.variantName,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                                        color = colors.ink,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    MemphisBadge(
                                                        text = "${strings.production.portionPrefix} ${formatQty(res.portionFactor)}",
                                                        containerColor = colors.periwinkle,
                                                        contentColor = colors.onMemphisAccent,
                                                    )
                                                }
                                                Text(
                                                    text = summaryText,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = colors.mutedInk,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val activeQuery = uiState.searchQuery.trim()
                                                if (!isExpanded && activeQuery.isNotEmpty()) {
                                                    val matchedLines = res.lines.filter {
                                                        it.materialName.contains(activeQuery, ignoreCase = true)
                                                    }
                                                    if (matchedLines.isNotEmpty()) {
                                                        Text(
                                                            text = matchedLines.joinToString(" • ") {
                                                                "${it.materialName}: ${formatQtyWithUnit(it.effectiveQty, it.unit)} (${Rupiah.format(it.lineCost)})"
                                                            },
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                            color = colors.ink,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                            MemphisVectorIcon(
                                                icon = MemphisIcon.ChevronRight,
                                                tint = colors.mutedInk,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .rotate(if (isExpanded) 90f else 0f),
                                            )
                                        }
                                        AnimatedVisibility(visible = isExpanded) {
                                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    MetricMiniBox(
                                                        label = strings.production.hppTotalLabel,
                                                        value = Rupiah.format(res.totalHpp),
                                                        bg = colors.yellow,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    MetricMiniBox(
                                                        label = strings.production.sellingPriceLabel,
                                                        value = Rupiah.format(res.sellingPrice),
                                                        bg = colors.teal,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    MetricMiniBox(
                                                        label = "${strings.production.marginLabel} (${String.format(Locale.US, "%.0f%%", res.marginPercent)})",
                                                        value = Rupiah.format(res.grossMargin),
                                                        bg = if (res.grossMargin >= 0L) colors.periwinkle else colors.coral,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                if (res.missingPriceMaterials.isNotEmpty()) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = "${strings.production.missingPriceWarningPrefix} ${res.missingPriceMaterials.joinToString(", ")}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.mutedInk,
                                                    )
                                                }
                                                val isId = strings.language == AppLanguage.ID
                                                val coreLines = res.lines.filter {
                                                    it.materialKind == MaterialKind.INGREDIENT || it.materialKind == MaterialKind.PACKAGING
                                                }
                                                val overheadLines = res.lines.filter {
                                                    it.materialKind == MaterialKind.UTILITY || it.materialKind == MaterialKind.OTHER
                                                }
                                                val coreSubtotal = coreLines.sumOf { it.lineCost }
                                                val overheadSubtotal = overheadLines.sumOf { it.lineCost }

                                                if (coreLines.isNotEmpty()) {
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Text(
                                                            text = if (isId) "Bahan Baku & Kemasan" else "Ingredients & Packaging",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                            color = colors.ink,
                                                        )
                                                        Text(
                                                            text = Rupiah.format(coreSubtotal),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                            color = colors.mutedInk,
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    coreLines.forEach { line ->
                                                        HppLineRow(
                                                            line = line,
                                                            deleteLabel = strings.settings.swipeDeleteLabel,
                                                            onDelete = {
                                                                pendingDeleteLabel = line.materialName to {
                                                                    viewModel.deleteRecipeItem(line.recipeItemId, strings.production.deletedToast)
                                                                }
                                                            },
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = if (isId) "Tambahan Lain (Listrik, Air, Alat)" else "Overhead (Electricity, Water, Tools)",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                        color = colors.ink,
                                                    )
                                                    Text(
                                                        text = Rupiah.format(overheadSubtotal),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                        color = colors.mutedInk,
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                if (overheadLines.isEmpty()) {
                                                    Text(
                                                        text = if (isId) {
                                                            "Belum ada biaya listrik/air/lainnya"
                                                        } else {
                                                            "No electricity/water/overhead added yet"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.mutedInk,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                                    )
                                                } else {
                                                    overheadLines.forEach { line ->
                                                        HppLineRow(
                                                            line = line,
                                                            deleteLabel = strings.settings.swipeDeleteLabel,
                                                            onDelete = {
                                                                pendingDeleteLabel = line.materialName to {
                                                                    viewModel.deleteRecipeItem(line.recipeItemId, strings.production.deletedToast)
                                                                }
                                                            },
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    MemphisChip(
                                                        selected = true,
                                                        onClick = {
                                                            utilityDialogTarget = res.productId to res.variantId
                                                        },
                                                        label = if (isId) "+ Listrik & Air / Lainnya" else "+ Utilities / Overhead",
                                                        selectedColor = colors.yellow,
                                                    )
                                                    MemphisChip(
                                                        selected = false,
                                                        onClick = {
                                                            recipePreselectedProductId = res.productId
                                                            showRecipeDialog = true
                                                        },
                                                        label = if (isId) "+ Bahan / Bumbu" else "+ Ingredient / Spice",
                                                        unselectedColor = colors.surfaceElevated,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ProductionTab.STOCK -> {
                        uiState.preOrderPlanning?.takeIf { it.pendingOrderCount > 0 || it.shoppingShortages.isNotEmpty() }?.let { po ->
                            item(key = "stock_preorder_shopping") {
                                val isId = strings.language == AppLanguage.ID
                                MemphisCard(
                                    containerColor = colors.surface,
                                    accentStripeColor = if (po.shoppingShortages.isNotEmpty()) colors.coral else colors.yellow,
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Text(
                                        text = if (isId) "Kebutuhan PO & Daftar Belanja" else "Pre-Order Needs & Shopping List",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.ink,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (isId) {
                                            "${po.pendingOrderCount} PO menunggu produksi  •  ${po.dueNext7DaysCount} kirim 7 hari  •  ${po.overdueCount} lewat jadwal"
                                        } else {
                                            "${po.pendingOrderCount} pending POs  •  ${po.dueNext7DaysCount} due in 7d  •  ${po.overdueCount} overdue"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (po.overdueCount > 0) colors.coral else colors.mutedInk,
                                    )
                                    if (po.shoppingShortages.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        po.shoppingShortages.forEach { item ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = item.materialName,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                    color = colors.ink,
                                                )
                                                Text(
                                                    text = if (isId) {
                                                        "Kurang ${formatQtyWithUnit(item.shortageQty, item.unit)}"
                                                    } else {
                                                        "Short ${formatQtyWithUnit(item.shortageQty, item.unit)}"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = colors.coral,
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (isId) "Stok cukup untuk semua PO yang menunggu." else "Stock covers all pending pre-orders.",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.teal,
                                        )
                                    }
                                }
                            }
                        }
                        if (uiState.capacityItems.isNotEmpty()) {
                            item(key = "stock_capacity_card") {
                                MemphisCard(
                                    containerColor = colors.surface,
                                    accentStripeColor = colors.teal,
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    val isId = strings.language == AppLanguage.ID
                                    Text(
                                        text = if (isId) "Estimasi Kapasitas Produksi" else "Production Capacity Estimate",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.ink,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        uiState.capacityItems.forEach { cap ->
                                            val bg = if (cap.buildableUnits > 0) colors.teal else colors.coral
                                            Column(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(bg)
                                                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = "${cap.label}: ${cap.buildableUnits} pcs",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = colors.onMemphisAccent,
                                                )
                                                if (cap.buildableUnits == 0 && cap.limitingMaterials.isNotEmpty()) {
                                                    val prefix = if (isId) "Kurang" else "Short"
                                                    Text(
                                                        text = "$prefix: ${cap.limitingMaterials.joinToString(", ")}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.onMemphisAccent.copy(alpha = 0.85f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "stock_add_btn") {
                            MemphisButton(
                                onClick = {
                                    editingMaterial = null
                                    showMaterialDialog = true
                                },
                                containerColor = colors.yellow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                MemphisVectorIcon(
                                    icon = MemphisIcon.Add,
                                    tint = colors.onMemphisAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.production.addMaterialCta)
                            }
                        }
                        item(key = "stock_filter_chips") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                memphisChipStockFilters(
                                    stockKindFilter = stockKindFilter,
                                    onSelect = { stockKindFilter = it },
                                    hasOtherKind = uiState.materialStocks.any { it.material.kind == MaterialKind.OTHER },
                                )
                            }
                        }
                        val filteredStocks = if (stockKindFilter == null) {
                            uiState.materialStocks
                        } else {
                            uiState.materialStocks.filter { it.material.kind == stockKindFilter }
                        }
                        if (filteredStocks.isEmpty()) {
                            item(key = "stock_empty") {
                                EmptyCard(
                                    title = strings.production.stockEmptyTitle,
                                    subtitle = strings.production.stockEmptySubtitle,
                                )
                            }
                        } else {
                            val stockRows = filteredStocks.chunked(2)
                            items(stockRows, key = { row -> "stock_row_${row.first().material.id}" }) { rowStocks ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    rowStocks.forEach { stock ->
                                        StockGridCard(
                                            stock = stock,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                editingMaterial = stock.material
                                                showMaterialDialog = true
                                            },
                                            onRestock = { restockMaterial = stock.material },
                                            onOpname = { opnameStock = stock },
                                            onDelete = {
                                                pendingDeleteLabel = stock.material.name to {
                                                    viewModel.deleteMaterial(stock.material.id, strings.production.deletedToast)
                                                }
                                            },
                                        )
                                    }
                                    if (rowStocks.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    ProductionTab.PRICE_HIKES -> {
                        val isId = strings.language == AppLanguage.ID
                        if (uiState.priceHikes.isNotEmpty()) {
                            item(key = "prices_hike_summary") {
                                MemphisCard(
                                    containerColor = colors.coral,
                                    contentColor = colors.onMemphisAccent,
                                    contentPadding = PaddingValues(12.dp),
                                ) {
                                    Text(
                                        text = if (isId) {
                                            "${uiState.priceHikes.size} bahan mengalami kenaikan harga pada pembelian terakhir"
                                        } else {
                                            "${uiState.priceHikes.size} material(s) increased in price on latest purchase"
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.onMemphisAccent,
                                    )
                                }
                            }
                        }
                        if (uiState.materialPrices.isEmpty()) {
                            item(key = "hikes_empty") {
                                EmptyCard(
                                    title = strings.production.priceHikesEmptyTitle,
                                    subtitle = strings.production.priceHikesEmptySubtitle,
                                )
                            }
                        } else {
                            items(uiState.materialPrices, key = { "price_${it.material.id}" }) { entry ->
                                val mat = entry.material
                                val info = entry.priceInfo
                                val hike = entry.hikeAlert
                                val highest = info?.highestUnitPrice ?: mat.manualHighestUnitPrice ?: 0.0
                                val avg = info?.averageUnitPrice ?: highest
                                val latest = info?.latestUnitPrice ?: highest
                                val kindLabel = when (mat.kind) {
                                    MaterialKind.INGREDIENT -> strings.production.kindIngredient
                                    MaterialKind.PACKAGING -> strings.production.kindPackaging
                                    MaterialKind.UTILITY -> strings.production.kindUtility
                                    MaterialKind.OTHER -> strings.production.kindOther
                                }
                                MemphisCard(
                                    containerColor = colors.surface,
                                    contentPadding = PaddingValues(14.dp),
                                    onClick = {
                                        editingMaterial = mat
                                        showMaterialDialog = true
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = mat.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = colors.ink,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (hike != null) {
                                                MemphisBadge(
                                                    text = "+${String.format(Locale.US, "%.1f%%", hike.changePercent)}",
                                                    containerColor = colors.coral,
                                                    contentColor = colors.onMemphisAccent,
                                                )
                                            }
                                            MemphisBadge(
                                                text = kindLabel,
                                                containerColor = if (mat.kind == MaterialKind.PACKAGING) colors.teal else colors.yellow,
                                                contentColor = colors.onMemphisAccent,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val priceLine = if (highest > 0.0) {
                                        if (isId) {
                                            "Tertinggi ${formatUnitRupiah(highest)}/${mat.baseUnit}  •  Rata-rata ${formatUnitRupiah(avg)}/${mat.baseUnit}  •  Terakhir ${formatUnitRupiah(latest)}/${mat.baseUnit}"
                                        } else {
                                            "Max ${formatUnitRupiah(highest)}/${mat.baseUnit}  •  Avg ${formatUnitRupiah(avg)}/${mat.baseUnit}  •  Latest ${formatUnitRupiah(latest)}/${mat.baseUnit}"
                                        }
                                    } else {
                                        if (isId) "Belum ada data harga — ketuk untuk isi harga" else "No price yet — tap to set price"
                                    }
                                    Text(
                                        text = priceLine,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.ink,
                                    )
                                    if (hike != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${strings.production.priceFromPrefix}: ${formatUnitRupiah(hike.previousUnitPrice)}/${mat.baseUnit} -> ${strings.production.priceToPrefix}: ${formatUnitRupiah(hike.latestUnitPrice)}/${mat.baseUnit}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.mutedInk,
                                        )
                                    } else if (info != null && info.sampleCount > 0) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (isId) "Tercatat ${info.sampleCount}x pembelian" else "${info.sampleCount} recorded purchase(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.mutedInk,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.status != null,
            enter = if (reducedMotion) fadeIn(tween(90)) else slideInVertically(tween(240, easing = MemphisMotionSpecs.EmphasizedDecelerate)) { -it } + fadeIn(tween(180)),
            exit = if (reducedMotion) fadeOut(tween(90)) else slideOutVertically(tween(180, easing = MemphisMotionSpecs.EmphasizedAccelerate)) { -it } + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            val active = uiState.status ?: displayedStatus
            if (active != null) {
                MemphisCard(
                    containerColor = if (active.isError) colors.coral else colors.teal,
                    contentColor = colors.onMemphisAccent,
                    cornerRadius = 16.dp,
                    shadowOffset = 4.dp,
                    onClick = viewModel::clearStatus,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = active.message,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.onMemphisAccent,
                    )
                }
            }
        }
    }

    val candidateToDelete = deleteProductCandidate
    if (candidateToDelete != null) {
        val isId = strings.language == AppLanguage.ID
        AlertDialog(
            onDismissRequest = { deleteProductCandidate = null },
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.ink,
            title = {
                Text(
                    text = if (isId) "Hapus Filter Produk?" else "Delete Product Filter?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            },
            text = {
                Text(
                    text = if (isId) {
                        "Apakah anda yakin buang produk \"${candidateToDelete.name}\" ini? Varian & resep terkait ikut disembunyikan dan bisa dikembalikan lewat Settings -> Restore Deleted Items."
                    } else {
                        "Delete product \"${candidateToDelete.name}\"? Linked variants & recipes will be hidden and can be restored in Settings -> Restore Deleted Items."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProduct(
                            productId = candidateToDelete.id,
                            toastText = if (isId) "Produk \"${candidateToDelete.name}\" dihapus." else "Product \"${candidateToDelete.name}\" deleted.",
                        )
                        deleteProductCandidate = null
                    },
                ) {
                    Text(
                        text = if (isId) "HAPUS" else "DELETE",
                        fontWeight = FontWeight.ExtraBold,
                        color = memphisDestructiveInk(),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteProductCandidate = null }) {
                    Text(if (isId) "BATAL" else "CANCEL", color = colors.mutedInk)
                }
            },
        )
    }

    if (showMaterialDialog) {
        val editingStock = editingMaterial?.let { m ->
            uiState.allMaterialStocks.firstOrNull { it.material.id == m.id }
        }
        MaterialEditorDialog(
            editing = editingMaterial,
            editingStock = editingStock,
            onDismiss = { showMaterialDialog = false },
            onSave = { name, kind, unit, threshold, highestPrice, stockAdjustment, aliases ->
                viewModel.saveMaterial(
                    editingId = editingMaterial?.id,
                    name = name,
                    kind = kind,
                    baseUnit = unit,
                    lowStockThreshold = threshold,
                    manualHighestUnitPrice = highestPrice,
                    stockAdjustment = stockAdjustment,
                    aliasesRaw = aliases,
                    toastText = strings.production.savedToast,
                )
                showMaterialDialog = false
            },
        )
    }

    if (showRecipeDialog) {
        RecipeItemEditorDialog(
            products = uiState.products,
            variants = uiState.variants,
            materials = uiState.materials,
            initialProductId = recipePreselectedProductId,
            onDismiss = { showRecipeDialog = false },
            onSave = { productId, variantId, existingMatId, newMatName, newMatKind, newMatUnitPrice, qty, unit ->
                viewModel.addRecipeItemWithInlineMaterial(
                    productId = productId,
                    variantId = variantId,
                    existingMaterialId = existingMatId,
                    newMaterialName = newMatName,
                    newMaterialKind = newMatKind,
                    newMaterialUnitPrice = newMatUnitPrice,
                    qty = qty,
                    unit = unit,
                    toastText = strings.production.savedToast,
                )
                showRecipeDialog = false
            },
        )
    }

    if (showCreateProductRecipeDialog) {
        CreateProductRecipeDialog(
            existingMaterials = uiState.materials,
            priceByMaterial = uiState.priceByMaterial,
            onDismiss = { showCreateProductRecipeDialog = false },
            onSave = { productName, variantName, sellingPrice, portionFactor, items ->
                viewModel.createProductWithRecipe(
                    productName = productName,
                    variantName = variantName,
                    sellingPrice = sellingPrice,
                    portionFactor = portionFactor,
                    items = items,
                    toastText = strings.production.savedToast,
                )
                showCreateProductRecipeDialog = false
            },
        )
    }

    utilityDialogTarget?.let { (prodId, varId) ->
        UtilityOverheadDialog(
            productId = prodId,
            variantId = varId,
            onDismiss = { utilityDialogTarget = null },
            onSave = { scopeVariantId, utilityName, costPerUnit ->
                viewModel.addOrUpdateUtilityCost(
                    productId = prodId,
                    variantId = scopeVariantId,
                    utilityName = utilityName,
                    costPerUnit = costPerUnit,
                    toastText = strings.production.savedToast,
                )
                utilityDialogTarget = null
            },
        )
    }

    pendingDeleteLabel?.let { (itemName, onConfirm) ->
        val isId = strings.language == AppLanguage.ID
        val destructiveInk = memphisDestructiveInk()
        AlertDialog(
            onDismissRequest = { pendingDeleteLabel = null },
            title = { Text(if (isId) "Konfirmasi Hapus" else "Confirm Delete") },
            text = {
                Text(
                    if (isId) {
                        "Apakah Anda yakin ingin membuang \"$itemName\" ini?"
                    } else {
                        "Are you sure you want to remove \"$itemName\"?"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm()
                        pendingDeleteLabel = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = destructiveInk),
                ) {
                    Text(strings.actionDelete, color = destructiveInk, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteLabel = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
                ) {
                    Text(strings.actionCancel, color = colors.ink)
                }
            },
        )
    }

    restockMaterial?.let { mat ->
        RestockDialog(
            material = mat,
            wallets = uiState.businessWallets,
            onDismiss = { restockMaterial = null },
            onSave = { walletId, qty, totalPrice ->
                viewModel.recordRestock(
                    material = mat,
                    walletId = walletId,
                    qty = qty,
                    totalPrice = totalPrice,
                    toastText = strings.production.savedToast,
                )
                restockMaterial = null
            },
        )
    }

    opnameStock?.let { targetStock ->
        StockOpnameDialog(
            stock = targetStock,
            onDismiss = { opnameStock = null },
            onSave = { newAdj ->
                viewModel.applyStockOpname(
                    stock = targetStock,
                    newAdjustment = newAdj,
                    toastText = strings.production.savedToast,
                )
                opnameStock = null
            },
        )
    }
}

@Composable
private fun StockGridCard(
    stock: MaterialStockStatus,
    onClick: () -> Unit,
    onRestock: () -> Unit,
    onOpname: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID
    val isPhysical = stock.material.kind == MaterialKind.INGREDIENT || stock.material.kind == MaterialKind.PACKAGING
    val (statusText, statusColor) = when {
        isPhysical && stock.remainingQty <= 0.0 -> (if (isId) "HABIS" else "OUT") to colors.coral
        stock.isLowStock -> strings.production.stockLowBadge to colors.yellow
        else -> strings.production.stockOkBadge to colors.teal
    }
    val maxPrice = stock.priceInfo?.highestUnitPrice ?: stock.material.manualHighestUnitPrice
    val maxPriceText = if (maxPrice != null && maxPrice > 0.0) {
        "${strings.production.highestPriceShortPrefix} ${Rupiah.format(maxPrice.roundToLong())}/${stock.material.baseUnit}"
    } else {
        "${strings.production.highestPriceShortPrefix} -"
    }
    MemphisSwipeActionRow(
        onDelete = onDelete,
        deleteLabel = strings.settings.swipeDeleteLabel,
        modifier = modifier,
    ) {
        MemphisCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = colors.surface,
            contentPadding = PaddingValues(12.dp),
            cornerRadius = 16.dp,
            shadowOffset = 2.dp,
            onClick = onClick,
        ) {
            Text(
                text = stock.material.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            MemphisBadge(
                text = statusText,
                containerColor = statusColor,
                contentColor = colors.onMemphisAccent,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${strings.production.remainingPrefix} ${formatQtyWithUnit(stock.remainingQty, stock.material.baseUnit)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            val stockDetailLine = if (stock.adjustmentQty != 0.0) {
                val adjPrefix = if (isId) "Koreksi" else "Adj"
                "${strings.production.purchasedPrefix} ${formatQtyWithUnit(stock.purchasedQty, stock.material.baseUnit)} · ${strings.production.usedPrefix} ${formatQtyWithUnit(stock.consumedQty, stock.material.baseUnit)} · $adjPrefix ${formatSignedQtyWithUnit(stock.adjustmentQty, stock.material.baseUnit)}"
            } else {
                "${strings.production.purchasedPrefix} ${formatQtyWithUnit(stock.purchasedQty, stock.material.baseUnit)} · ${strings.production.usedPrefix} ${formatQtyWithUnit(stock.consumedQty, stock.material.baseUnit)}"
            }
            Text(
                text = stockDetailLine,
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedInk,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = maxPriceText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MemphisChip(
                    selected = true,
                    onClick = onRestock,
                    label = strings.production.restockCta,
                    selectedColor = colors.yellow,
                    modifier = Modifier.weight(1f),
                )
                MemphisChip(
                    selected = true,
                    onClick = onOpname,
                    label = "Opname",
                    selectedColor = colors.periwinkle,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MemphisBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    val border = MemphisTheme.colors.border
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .background(containerColor, RoundedCornerShape(8.dp))
            .border(1.5.dp, border, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyCard(title: String, subtitle: String) {
    val colors = MemphisTheme.colors
    MemphisCard(containerColor = colors.surface, contentPadding = PaddingValues(18.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
    }
}

@Composable
private fun MetricMiniBox(
    label: String,
    value: String,
    bg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    MemphisCard(
        containerColor = bg,
        contentColor = colors.onMemphisAccent,
        cornerRadius = 12.dp,
        shadowOffset = 2.dp,
        contentPadding = PaddingValues(8.dp),
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.onMemphisAccent,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.onMemphisAccent,
            maxLines = 1,
        )
    }
}

@Composable
private fun memphisChipStockFilters(
    stockKindFilter: MaterialKind?,
    onSelect: (MaterialKind?) -> Unit,
    hasOtherKind: Boolean,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID
    MemphisChip(
        selected = stockKindFilter == null,
        onClick = { onSelect(null) },
        label = if (isId) "Semua" else "All",
        selectedColor = colors.periwinkle,
    )
    MemphisChip(
        selected = stockKindFilter == MaterialKind.INGREDIENT,
        onClick = { onSelect(MaterialKind.INGREDIENT) },
        label = strings.production.kindIngredient,
        selectedColor = colors.yellow,
    )
    MemphisChip(
        selected = stockKindFilter == MaterialKind.PACKAGING,
        onClick = { onSelect(MaterialKind.PACKAGING) },
        label = strings.production.kindPackaging,
        selectedColor = colors.teal,
    )
    if (hasOtherKind || stockKindFilter == MaterialKind.OTHER) {
        MemphisChip(
            selected = stockKindFilter == MaterialKind.OTHER,
            onClick = { onSelect(MaterialKind.OTHER) },
            label = strings.production.kindOther,
            selectedColor = colors.periwinkle,
        )
    }
}

private fun formatUnitRupiah(unitPrice: Double): String {
    if (unitPrice <= 0.0) return "Rp 0"
    return if (unitPrice < 100.0 && kotlin.math.abs(unitPrice - unitPrice.roundToLong()) >= 0.01) {
        "Rp " + String.format(Locale("id", "ID"), "%.2f", unitPrice)
    } else {
        Rupiah.format(unitPrice.roundToLong())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialEditorDialog(
    editing: Material?,
    editingStock: MaterialStockStatus?,
    onDismiss: () -> Unit,
    onSave: (String, MaterialKind, String, Double, Double?, Double?, String) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val isId = strings.language == AppLanguage.ID
    val textFieldColors = memphisTextFieldColors()

    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var kind by remember { mutableStateOf(editing?.kind ?: MaterialKind.INGREDIENT) }
    var unit by remember { mutableStateOf(editing?.baseUnit ?: "gram") }
    var highestPriceText by remember {
        mutableStateOf(
            editing?.manualHighestUnitPrice?.takeIf { it > 0.0 }?.let { formatQty(it) }.orEmpty(),
        )
    }
    val baseTheoreticalRemaining = editingStock?.let { it.purchasedQty - it.consumedQty }
    var actualRemainingText by remember {
        mutableStateOf(
            editingStock?.let { formatQty(it.remainingQty) }.orEmpty(),
        )
    }
    var thresholdText by remember { mutableStateOf(editing?.lowStockThreshold?.takeIf { it > 0 }?.toString().orEmpty()) }
    var aliases by remember { mutableStateOf(editing?.aliases?.joinToString(", ").orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (editing != null) {
                    if (isId) "Edit Bahan & Stok" else "Edit Material & Stock"
                } else {
                    strings.production.addMaterialCta
                },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.production.materialNameLabel) },
                    singleLine = true,
                    colors = textFieldColors,
                )
                Text(strings.production.materialKindLabel, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        MaterialKind.INGREDIENT to strings.production.kindIngredient,
                        MaterialKind.PACKAGING to strings.production.kindPackaging,
                        MaterialKind.UTILITY to strings.production.kindUtility,
                        MaterialKind.OTHER to strings.production.kindOther,
                    ).forEach { (k, lbl) ->
                        MemphisChip(selected = kind == k, onClick = { kind = k }, label = lbl, selectedColor = colors.yellow)
                    }
                }
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text(strings.production.materialUnitLabel) },
                    singleLine = true,
                    colors = textFieldColors,
                )
                OutlinedTextField(
                    value = highestPriceText,
                    onValueChange = { highestPriceText = it },
                    label = { Text(strings.production.materialHighestPriceLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = textFieldColors,
                )
                if (editing != null && baseTheoreticalRemaining != null && (kind == MaterialKind.INGREDIENT || kind == MaterialKind.PACKAGING)) {
                    OutlinedTextField(
                        value = actualRemainingText,
                        onValueChange = { actualRemainingText = it },
                        label = {
                            Text(
                                if (isId) {
                                    "Sisa Stok Aktual / Opname ($unit)"
                                } else {
                                    "Actual Remaining Stock ($unit)"
                                },
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = textFieldColors,
                    )
                }
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = { Text(strings.production.materialThresholdLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = textFieldColors,
                )
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text(strings.production.materialAliasesLabel) },
                    singleLine = true,
                    colors = textFieldColors,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val threshold = thresholdText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val highestPrice = highestPriceText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                    val computedAdj = if (editing != null && baseTheoreticalRemaining != null) {
                        val desiredRem = actualRemainingText.replace(',', '.').toDoubleOrNull()
                        if (desiredRem != null) {
                            ((desiredRem - baseTheoreticalRemaining) * 1000.0).roundToLong() / 1000.0
                        } else {
                            editing.stockAdjustment
                        }
                    } else {
                        null
                    }
                    if (name.isNotBlank()) onSave(name, kind, unit, threshold, highestPrice, computedAdj, aliases)
                },
            ) {
                Text(strings.actionSave)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.actionCancel) }
        },
    )
}

@Composable
private fun HppLineRow(
    line: HppLineBreakdown,
    deleteLabel: String,
    onDelete: () -> Unit,
) {
    val colors = MemphisTheme.colors
    MemphisSwipeActionRow(
        onDelete = onDelete,
        deleteLabel = deleteLabel,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = line.materialName,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
                Text(
                    text = formatQtyWithUnit(line.effectiveQty, line.unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedInk,
                )
            }
            Text(
                text = Rupiah.format(line.lineCost),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeItemEditorDialog(
    products: List<Product>,
    variants: List<SaleVariant>,
    materials: List<Material>,
    initialProductId: String?,
    onDismiss: () -> Unit,
    onSave: (
        productId: String,
        variantId: String?,
        existingMaterialId: String?,
        newMaterialName: String,
        newMaterialKind: MaterialKind,
        newMaterialUnitPrice: Double?,
        qty: Double,
        unit: String,
    ) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val isId = strings.language == AppLanguage.ID
    val textFieldColors = memphisTextFieldColors()

    var selectedProductId by remember(initialProductId) {
        mutableStateOf(initialProductId ?: products.firstOrNull()?.id.orEmpty())
    }
    var selectedVariantId by remember { mutableStateOf<String?>(null) }
    var createNewMode by remember { mutableStateOf(materials.isEmpty()) }
    var selectedMaterialId by remember { mutableStateOf(materials.firstOrNull()?.id.orEmpty()) }
    var materialSearch by remember { mutableStateOf("") }
    var newMatName by remember { mutableStateOf("") }
    var newMatKind by remember { mutableStateOf(MaterialKind.INGREDIENT) }
    var newMatUnit by remember { mutableStateOf("gr") }
    var newMatUnitPriceText by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("") }
    val selectedMaterial = materials.firstOrNull { it.id == selectedMaterialId }
    val productVariants = variants.filter { it.productId == selectedProductId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.production.addRecipeItemCta) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(strings.production.recipeProductLabel, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    products.forEach { prod ->
                        MemphisChip(
                            selected = selectedProductId == prod.id,
                            onClick = {
                                selectedProductId = prod.id
                                selectedVariantId = null
                            },
                            label = prod.name,
                            selectedColor = colors.yellow,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MemphisChip(
                        selected = selectedVariantId == null,
                        onClick = { selectedVariantId = null },
                        label = strings.production.recipeScopeAllVariants,
                        selectedColor = colors.periwinkle,
                    )
                    productVariants.forEach { v ->
                        MemphisChip(
                            selected = selectedVariantId == v.id,
                            onClick = { selectedVariantId = v.id },
                            label = v.name,
                            selectedColor = colors.periwinkle,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MemphisChip(
                        selected = !createNewMode,
                        onClick = { createNewMode = false },
                        label = if (isId) "Pilih Ada" else "Existing",
                        selectedColor = colors.teal,
                    )
                    MemphisChip(
                        selected = createNewMode,
                        onClick = { createNewMode = true },
                        label = if (isId) "+ Buat Bahan/Biaya Baru" else "+ New Item/Cost",
                        selectedColor = colors.yellow,
                    )
                }
                if (!createNewMode) {
                    Text(strings.production.recipeMaterialLabel, style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(
                        value = materialSearch,
                        onValueChange = { materialSearch = it },
                        label = { Text(if (isId) "Cari bahan yang sudah ada..." else "Search existing material...") },
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val filteredMaterials = remember(materials, materialSearch) {
                        val q = materialSearch.trim().lowercase()
                        if (q.isEmpty()) materials else materials.filter {
                            it.name.lowercase().contains(q) || it.aliases.any { a -> a.lowercase().contains(q) }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        filteredMaterials.forEach { mat ->
                            MemphisChip(
                                selected = selectedMaterialId == mat.id,
                                onClick = { selectedMaterialId = mat.id },
                                label = "${mat.name} (${mat.baseUnit})",
                                selectedColor = colors.teal,
                            )
                        }
                    }
                    if (filteredMaterials.isEmpty()) {
                        Text(
                            text = if (isId) "Tidak ditemukan — ketuk '+ Buat Bahan/Biaya Baru'." else "No match — tap '+ New Item/Cost'.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedInk,
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = newMatName,
                        onValueChange = { newMatName = it },
                        label = { Text(if (isId) "Nama Bahan / Bumbu / Alat" else "Material / Spice / Tool Name") },
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            MaterialKind.INGREDIENT to strings.production.kindIngredient,
                            MaterialKind.PACKAGING to strings.production.kindPackaging,
                            MaterialKind.UTILITY to strings.production.kindUtility,
                            MaterialKind.OTHER to strings.production.kindOther,
                        ).forEach { (k, lbl) ->
                            MemphisChip(selected = newMatKind == k, onClick = { newMatKind = k }, label = lbl, selectedColor = colors.yellow)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newMatUnit,
                            onValueChange = { newMatUnit = it },
                            label = { Text(strings.production.materialUnitLabel) },
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = newMatUnitPriceText,
                            onValueChange = { newMatUnitPriceText = it },
                            label = { Text(if (isId) "Harga/Satuan" else "Unit Price") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text(strings.production.recipeQtyLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    if (selectedProductId.isBlank() || qty <= 0.0) return@TextButton
                    if (!createNewMode) {
                        if (selectedMaterialId.isNotBlank()) {
                            onSave(
                                selectedProductId,
                                selectedVariantId,
                                selectedMaterialId,
                                "",
                                selectedMaterial?.kind ?: MaterialKind.INGREDIENT,
                                null,
                                qty,
                                selectedMaterial?.baseUnit ?: "gram",
                            )
                        }
                    } else if (newMatName.isNotBlank()) {
                        val unitPrice = newMatUnitPriceText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                        onSave(
                            selectedProductId,
                            selectedVariantId,
                            null,
                            newMatName,
                            newMatKind,
                            unitPrice,
                            qty,
                            newMatUnit.ifBlank { "gram" },
                        )
                    }
                },
            ) {
                Text(strings.actionSave)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.actionCancel) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UtilityOverheadDialog(
    productId: String,
    variantId: String?,
    onDismiss: () -> Unit,
    onSave: (scopeVariantId: String?, utilityName: String, costPerUnit: Long) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val isId = strings.language == AppLanguage.ID
    val textFieldColors = memphisTextFieldColors()

    var utilityName by remember { mutableStateOf("Listrik & Air") }
    var costDigits by remember { mutableStateOf("") }
    var applyToAllVariants by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isId) "Tambahan Lain (Listrik, Air, Alat)" else "Overhead (Electricity, Water, Tools)",
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("Listrik & Air", "Gas", "Minyak / Peralatan").forEach { preset ->
                        MemphisChip(
                            selected = utilityName.equals(preset, ignoreCase = true),
                            onClick = { utilityName = preset },
                            label = preset,
                            selectedColor = colors.yellow,
                        )
                    }
                }
                OutlinedTextField(
                    value = utilityName,
                    onValueChange = { utilityName = it },
                    label = { Text(if (isId) "Nama Biaya" else "Cost Name") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = costDigits,
                    onValueChange = { costDigits = it.filter(Char::isDigit) },
                    label = { Text(if (isId) "Nominal per Porsi (Rp)" else "Cost per Unit (Rp)") },
                    visualTransformation = RupiahThousandVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MemphisChip(
                        selected = applyToAllVariants,
                        onClick = { applyToAllVariants = true },
                        label = if (isId) "Semua Varian Produk Ini" else "All Variants",
                        selectedColor = colors.teal,
                    )
                    MemphisChip(
                        selected = !applyToAllVariants,
                        onClick = { applyToAllVariants = false },
                        label = if (isId) "Hanya Varian Ini" else "This Variant Only",
                        selectedColor = colors.periwinkle,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cost = costDigits.toLongOrNull() ?: 0L
                    if (productId.isNotBlank() && utilityName.isNotBlank() && cost > 0L) {
                        onSave(if (applyToAllVariants) null else variantId, utilityName.trim(), cost)
                    }
                },
            ) {
                Text(strings.actionSave)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.actionCancel) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateProductRecipeDialog(
    existingMaterials: List<Material>,
    priceByMaterial: Map<String, id.kasaku.app.domain.production.MaterialPriceInfo>,
    onDismiss: () -> Unit,
    onSave: (
        productName: String,
        variantName: String,
        sellingPrice: Long,
        portionFactor: Double,
        items: List<NewRecipeIngredientDraft>,
    ) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val isId = strings.language == AppLanguage.ID
    val textFieldColors = memphisTextFieldColors()

    var productName by remember { mutableStateOf("") }
    var variantName by remember { mutableStateOf("") }
    var sellingPriceDigits by remember { mutableStateOf("") }
    var portionText by remember { mutableStateOf("1") }

    var draftItems by remember { mutableStateOf<List<NewRecipeIngredientDraft>>(emptyList()) }
    var selectedExistingMaterialId by remember { mutableStateOf<String?>(null) }
    var materialSearch by remember { mutableStateOf("") }
    var itemName by remember { mutableStateOf("") }
    var itemKind by remember { mutableStateOf(MaterialKind.INGREDIENT) }
    var itemQtyText by remember { mutableStateOf("") }
    var itemUnit by remember { mutableStateOf("gr") }
    var itemPriceText by remember { mutableStateOf("") }

    val sellingPrice = sellingPriceDigits.toLongOrNull() ?: 0L
    val estimatedHpp = draftItems.sumOf { d ->
        ((d.unitPrice ?: 0.0) * d.qty).roundToLong()
    }
    val estimatedMargin = sellingPrice - estimatedHpp

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isId) "Buat Resep & Produk Baru" else "New Product & Recipe",
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = productName,
                    onValueChange = { productName = it },
                    label = { Text(if (isId) "Nama Produk (cth: Ayam Goreng)" else "Product Name (e.g. Fried Chicken)") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = variantName,
                    onValueChange = { variantName = it },
                    label = { Text(if (isId) "Nama Varian (cth: 1 Porsi / Dada)" else "Variant Name (e.g. 1 Portion)") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sellingPriceDigits,
                        onValueChange = { sellingPriceDigits = it.filter(Char::isDigit) },
                        label = { Text(if (isId) "Harga Jual (Rp)" else "Sell Price (Rp)") },
                        visualTransformation = RupiahThousandVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = portionText,
                        onValueChange = { portionText = it },
                        label = { Text(if (isId) "Porsi" else "Portion") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.weight(0.8f),
                    )
                }

                // Live HPP & Margin Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricMiniBox(
                        label = if (isId) "Est. HPP" else "Est. COGS",
                        value = Rupiah.format(estimatedHpp),
                        bg = colors.yellow,
                        modifier = Modifier.weight(1f),
                    )
                    MetricMiniBox(
                        label = if (isId) "Est. Margin" else "Est. Margin",
                        value = Rupiah.format(estimatedMargin),
                        bg = if (estimatedMargin >= 0L) colors.teal else colors.coral,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (draftItems.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        draftItems.forEachIndexed { idx, d ->
                            val lineEst = ((d.unitPrice ?: 0.0) * d.qty).roundToLong()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = d.name,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = "${formatQty(d.qty)} ${d.unit} • ${Rupiah.format(lineEst)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.mutedInk,
                                    )
                                }
                                TextButton(
                                    onClick = { draftItems = draftItems.filterIndexed { i, _ -> i != idx } },
                                ) {
                                    Text("×", color = colors.ink, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }

                // Inline item adder
                Text(
                    text = if (isId) "Tambah Bumbu / Bahan / Alat / Listrik" else "Add Ingredient / Spice / Utility",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        MaterialKind.INGREDIENT to strings.production.kindIngredient,
                        MaterialKind.PACKAGING to strings.production.kindPackaging,
                        MaterialKind.UTILITY to strings.production.kindUtility,
                        MaterialKind.OTHER to strings.production.kindOther,
                    ).forEach { (k, lbl) ->
                        MemphisChip(
                            selected = itemKind == k,
                            onClick = {
                                itemKind = k
                                if (k == MaterialKind.UTILITY && itemName.isBlank()) {
                                    itemName = "Listrik & Air"
                                    itemUnit = "porsi"
                                    itemQtyText = "1"
                                }
                            },
                            label = lbl,
                            selectedColor = colors.periwinkle,
                        )
                    }
                }
                if (existingMaterials.isNotEmpty()) {
                    OutlinedTextField(
                        value = materialSearch,
                        onValueChange = { materialSearch = it },
                        label = { Text(if (isId) "Cari bahan / kemasan yang sudah ada" else "Search existing materials") },
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val filteredExisting = remember(existingMaterials, materialSearch) {
                        val q = materialSearch.trim().lowercase()
                        if (q.isEmpty()) existingMaterials else existingMaterials.filter {
                            it.name.lowercase().contains(q) || it.aliases.any { a -> a.lowercase().contains(q) }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        filteredExisting.forEach { mat ->
                            val isSelected = selectedExistingMaterialId == mat.id
                            MemphisChip(
                                selected = isSelected,
                                onClick = {
                                    selectedExistingMaterialId = mat.id
                                    itemName = mat.name
                                    itemKind = mat.kind
                                    itemUnit = mat.baseUnit
                                    if (itemQtyText.isBlank()) itemQtyText = "1"
                                    val resolvedPrice = priceByMaterial[mat.id]?.effectiveUnitPrice
                                        ?: mat.manualHighestUnitPrice
                                    resolvedPrice?.takeIf { it > 0.0 }?.let {
                                        itemPriceText = formatQty(it)
                                    }
                                },
                                label = "${mat.name} (${mat.baseUnit})",
                                selectedColor = colors.teal,
                                unselectedColor = colors.surfaceElevated,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = itemName,
                    onValueChange = {
                        itemName = it
                        val matchedId = selectedExistingMaterialId
                        if (matchedId != null) {
                            val mat = existingMaterials.firstOrNull { m -> m.id == matchedId }
                            if (mat == null || !mat.name.equals(it.trim(), ignoreCase = true)) {
                                selectedExistingMaterialId = null
                            }
                        }
                    },
                    label = { Text(if (isId) "Nama Item (cth: Garam / Listrik & Air)" else "Item Name") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = itemQtyText,
                        onValueChange = { itemQtyText = it },
                        label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.weight(0.8f),
                    )
                    OutlinedTextField(
                        value = itemUnit,
                        onValueChange = { itemUnit = it },
                        label = { Text(if (isId) "Satuan" else "Unit") },
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.weight(0.8f),
                    )
                    OutlinedTextField(
                        value = itemPriceText,
                        onValueChange = { itemPriceText = it },
                        label = { Text(if (isId) "Rp/sat" else "Rp/unit") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.weight(1.1f),
                    )
                }
                MemphisButton(
                    onClick = {
                        val qty = itemQtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val unitPrice = itemPriceText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                        if (itemName.isNotBlank() && qty > 0.0) {
                            draftItems = draftItems + NewRecipeIngredientDraft(
                                name = itemName.trim(),
                                kind = itemKind,
                                qty = qty,
                                unit = itemUnit.trim().ifEmpty { "gr" },
                                unitPrice = unitPrice,
                                existingMaterialId = selectedExistingMaterialId,
                            )
                            selectedExistingMaterialId = null
                            materialSearch = ""
                            itemName = ""
                            itemQtyText = ""
                            itemPriceText = ""
                        }
                    },
                    containerColor = colors.teal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isId) "+ Tambahkan ke Daftar Resep" else "+ Add to Recipe List")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanProd = productName.trim()
                    if (cleanProd.isNotBlank()) {
                        val factor = portionText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
                        onSave(
                            cleanProd,
                            variantName.trim().ifEmpty { cleanProd },
                            sellingPrice,
                            factor,
                            draftItems,
                        )
                    }
                },
            ) {
                Text(strings.actionSave)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.actionCancel) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestockDialog(
    material: Material,
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onSave: (String, Double, Long) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val textFieldColors = memphisTextFieldColors()

    var qtyText by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var walletId by remember { mutableStateOf(wallets.firstOrNull()?.id.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.production.restockCta}: ${material.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("${strings.production.restockQtyLabel} (${material.baseUnit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = textFieldColors,
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter(Char::isDigit) },
                    label = { Text(strings.production.restockTotalPriceLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = textFieldColors,
                )
                Text(strings.production.restockWalletLabel, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    wallets.forEach { w ->
                        MemphisChip(
                            selected = walletId == w.id,
                            onClick = { walletId = w.id },
                            label = w.name,
                            selectedColor = colors.teal,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val price = priceText.toLongOrNull() ?: 0L
                    if (walletId.isNotBlank() && qty > 0.0 && price > 0L) {
                        onSave(walletId, qty, price)
                    }
                },
            ) {
                Text(strings.actionSave)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.actionCancel) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockOpnameDialog(
    stock: MaterialStockStatus,
    onDismiss: () -> Unit,
    onSave: (newAdjustment: Double) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val isId = strings.language == AppLanguage.ID
    val textFieldColors = memphisTextFieldColors()
    val supportsKg = isGramUnit(stock.material.baseUnit)
    val baseRemaining = stock.purchasedQty - stock.consumedQty

    var inputInKg by remember(stock.material.id) {
        mutableStateOf(supportsKg && kotlin.math.abs(stock.remainingQty) >= 1000.0)
    }
    var actualInput by remember(stock.material.id) {
        mutableStateOf(
            if (supportsKg && kotlin.math.abs(stock.remainingQty) >= 1000.0) {
                formatQty(stock.remainingQty / 1000.0)
            } else {
                formatQty(stock.remainingQty)
            },
        )
    }

    val parsedInput = actualInput.replace(',', '.').toDoubleOrNull()
    val desiredBaseQty = parsedInput?.let { if (inputInKg) it * 1000.0 else it }
    val previewAdj = desiredBaseQty?.let { ((it - baseRemaining) * 1000.0).roundToLong() / 1000.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isId) "Koreksi Opname: ${stock.material.name}" else "Stock Opname: ${stock.material.name}")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isId) {
                        "Dibeli ${formatQtyWithUnit(stock.purchasedQty, stock.material.baseUnit)}  •  Terpakai ${formatQtyWithUnit(stock.consumedQty, stock.material.baseUnit)}\n" +
                            "Sisa sistem (tanpa koreksi): ${formatQtyWithUnit(baseRemaining, stock.material.baseUnit)}\n" +
                            "Koreksi saat ini: ${formatSignedQtyWithUnit(stock.adjustmentQty, stock.material.baseUnit)}"
                    } else {
                        "Purchased ${formatQtyWithUnit(stock.purchasedQty, stock.material.baseUnit)}  •  Used ${formatQtyWithUnit(stock.consumedQty, stock.material.baseUnit)}\n" +
                            "System remaining (no adj): ${formatQtyWithUnit(baseRemaining, stock.material.baseUnit)}\n" +
                            "Current adjustment: ${formatSignedQtyWithUnit(stock.adjustmentQty, stock.material.baseUnit)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedInk,
                )
                if (supportsKg) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MemphisChip(
                            selected = !inputInKg,
                            onClick = {
                                if (inputInKg) {
                                    parsedInput?.let { actualInput = formatQty(it * 1000.0) }
                                    inputInKg = false
                                }
                            },
                            label = "gr",
                            selectedColor = colors.yellow,
                        )
                        MemphisChip(
                            selected = inputInKg,
                            onClick = {
                                if (!inputInKg) {
                                    parsedInput?.let { actualInput = formatQty(it / 1000.0) }
                                    inputInKg = true
                                }
                            },
                            label = "kg",
                            selectedColor = colors.teal,
                        )
                    }
                }
                val activeUnitLabel = if (inputInKg) "kg" else stock.material.baseUnit
                OutlinedTextField(
                    value = actualInput,
                    onValueChange = { actualInput = it },
                    label = {
                        Text(
                            if (isId) "Stok Fisik Aktual ($activeUnitLabel)" else "Actual Physical Stock ($activeUnitLabel)",
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (previewAdj != null) {
                    MemphisCard(
                        containerColor = if (previewAdj < -0.0001) colors.coral else if (previewAdj > 0.0001) colors.teal else colors.surfaceElevated,
                        contentColor = if (kotlin.math.abs(previewAdj) > 0.0001) colors.onMemphisAccent else colors.ink,
                        cornerRadius = 10.dp,
                        shadowOffset = 1.dp,
                        contentPadding = PaddingValues(10.dp),
                    ) {
                        Text(
                            text = if (isId) {
                                "Selisih / Koreksi baru: ${formatSignedQtyWithUnit(previewAdj, stock.material.baseUnit)}"
                            } else {
                                "New adjustment diff: ${formatSignedQtyWithUnit(previewAdj, stock.material.baseUnit)}"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (kotlin.math.abs(previewAdj) > 0.0001) colors.onMemphisAccent else colors.ink,
                        )
                    }
                }
                if (kotlin.math.abs(stock.adjustmentQty) > 0.0001) {
                    TextButton(onClick = { onSave(0.0) }) {
                        Text(
                            text = if (isId) "Reset Koreksi ke 0" else "Reset Adjustment to 0",
                            color = colors.ink,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (previewAdj != null) onSave(previewAdj)
                },
                enabled = previewAdj != null,
            ) {
                Text(strings.actionSave)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.actionCancel) }
        },
    )
}
