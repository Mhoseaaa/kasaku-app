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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisMotionSpecs
import id.kasaku.app.ui.components.MemphisSquiggle
import id.kasaku.app.ui.components.MemphisSwipeActionRow
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme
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
    var restockMaterial by remember { mutableStateOf<Material?>(null) }
    var stockKindFilter by remember { mutableStateOf<MaterialKind?>(null) }
    var expandedVariantIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var localVariantHpps by remember(uiState.variantHpps) { mutableStateOf(uiState.variantHpps) }
    var draggingVariantId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestVariantHpps by rememberUpdatedState(localVariantHpps)
    val listState = rememberLazyListState()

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
                            label = strings.production.tabHpp,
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
                            label = "${strings.production.tabPriceHikes} (${uiState.priceHikes.size})",
                            selectedColor = colors.coral,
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
                                MemphisButton(
                                    onClick = { showRecipeDialog = true },
                                    enabled = uiState.products.isNotEmpty() && uiState.materials.isNotEmpty(),
                                    containerColor = colors.teal,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    MemphisVectorIcon(
                                        icon = MemphisIcon.Add,
                                        tint = colors.onMemphisAccent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.production.addRecipeItemCta)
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
                                val isExpanded = res.variantId in expandedVariantIds
                                val isDragging = draggingVariantId == res.variantId
                                val summaryText = if (strings.language == id.kasaku.app.data.preferences.AppLanguage.ID) {
                                    "HPP ${Rupiah.format(res.totalHpp)}  |  Jual ${Rupiah.format(res.sellingPrice)}  |  Margin ${String.format(Locale.US, "%.0f%%", res.marginPercent)}"
                                } else {
                                    "COGS ${Rupiah.format(res.totalHpp)}  |  Sell ${Rupiah.format(res.sellingPrice)}  |  Margin ${String.format(Locale.US, "%.0f%%", res.marginPercent)}"
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .graphicsLayer {
                                            translationY = if (isDragging) dragOffsetY else 0f
                                            scaleX = if (isDragging) 1.02f else 1f
                                            scaleY = if (isDragging) 1.02f else 1f
                                            shadowElevation = if (isDragging) 12f else 0f
                                        }
                                        .pointerInput(res.variantId) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggingVariantId = res.variantId
                                                    dragOffsetY = 0f
                                                },
                                                onDragEnd = {
                                                    draggingVariantId = null
                                                    dragOffsetY = 0f
                                                    viewModel.updateVariantOrder(latestVariantHpps.map { it.variantId })
                                                },
                                                onDragCancel = {
                                                    draggingVariantId = null
                                                    dragOffsetY = 0f
                                                    viewModel.updateVariantOrder(latestVariantHpps.map { it.variantId })
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount.y
                                                    val visibleHppItems = listState.layoutInfo.visibleItemsInfo
                                                        .filter { (it.key as? String)?.startsWith("hpp_") == true && it.key != "hpp_empty" && it.key != "hpp_reorder_hint" }
                                                    val draggedInfo = visibleHppItems.firstOrNull { it.key == "hpp_${res.variantId}" }
                                                        ?: return@detectDragGesturesAfterLongPress
                                                    val draggedCenter = draggedInfo.offset + draggedInfo.size / 2f + dragOffsetY
                                                    val targetInfo = visibleHppItems.firstOrNull { info ->
                                                        info.key != draggedInfo.key &&
                                                            draggedCenter >= info.offset &&
                                                            draggedCenter <= info.offset + info.size
                                                    } ?: return@detectDragGesturesAfterLongPress
                                                    val currentList = latestVariantHpps
                                                    val fromIdx = currentList.indexOfFirst { "hpp_${it.variantId}" == draggedInfo.key }
                                                    val toIdx = currentList.indexOfFirst { "hpp_${it.variantId}" == targetInfo.key }
                                                    if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                                        val updated = currentList.toMutableList()
                                                        val moved = updated.removeAt(fromIdx)
                                                        updated.add(toIdx, moved)
                                                        localVariantHpps = updated
                                                        dragOffsetY += (draggedInfo.offset - targetInfo.offset)
                                                    }
                                                },
                                            )
                                        },
                                ) {
                                    MemphisCard(
                                        containerColor = colors.surface,
                                        contentPadding = PaddingValues(14.dp),
                                        accentStripeColor = if (isDragging) colors.yellow else null,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    expandedVariantIds = if (isExpanded) {
                                                        expandedVariantIds - res.variantId
                                                    } else {
                                                        expandedVariantIds + res.variantId
                                                    }
                                                },
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            // Subtle 3-bar drag grip indicator
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(vertical = 4.dp),
                                            ) {
                                                repeat(3) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(12.dp)
                                                            .height(2.dp)
                                                            .clip(RoundedCornerShape(50))
                                                            .background(colors.mutedInk.copy(alpha = 0.6f)),
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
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
                                            }
                                            MemphisVectorIcon(
                                                icon = MemphisIcon.ArrowRight,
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
                                                if (res.lines.isNotEmpty()) {
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    res.lines.forEach { line ->
                                                        MemphisSwipeActionRow(
                                                            onDelete = {
                                                                viewModel.deleteRecipeItem(line.recipeItemId, strings.production.deletedToast)
                                                            },
                                                            deleteLabel = strings.settings.swipeDeleteLabel,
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
                                                                        text = "${formatQty(line.effectiveQty)} ${line.unit}",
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
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ProductionTab.STOCK -> {
                        if (uiState.capacityItems.isNotEmpty()) {
                            item(key = "stock_capacity_card") {
                                MemphisCard(
                                    containerColor = colors.surface,
                                    accentStripeColor = colors.teal,
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Text(
                                        text = "Estimasi Kapasitas Produksi",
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
                                            Box(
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
                                MemphisChip(
                                    selected = stockKindFilter == null,
                                    onClick = { stockKindFilter = null },
                                    label = if (strings.language == id.kasaku.app.data.preferences.AppLanguage.ID) "Semua" else "All",
                                    selectedColor = colors.periwinkle,
                                )
                                MemphisChip(
                                    selected = stockKindFilter == MaterialKind.INGREDIENT,
                                    onClick = { stockKindFilter = MaterialKind.INGREDIENT },
                                    label = strings.production.kindIngredient,
                                    selectedColor = colors.yellow,
                                )
                                MemphisChip(
                                    selected = stockKindFilter == MaterialKind.PACKAGING,
                                    onClick = { stockKindFilter = MaterialKind.PACKAGING },
                                    label = strings.production.kindPackaging,
                                    selectedColor = colors.teal,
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
                            items(filteredStocks, key = { "stock_${it.material.id}" }) { stock ->
                                MemphisSwipeActionRow(
                                    onDelete = {
                                        viewModel.deleteMaterial(stock.material.id, strings.production.deletedToast)
                                    },
                                    deleteLabel = strings.settings.swipeDeleteLabel,
                                ) {
                                    MemphisCard(
                                        containerColor = colors.surface,
                                        contentPadding = PaddingValues(14.dp),
                                        onClick = {
                                            editingMaterial = stock.material
                                            showMaterialDialog = true
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stock.material.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = colors.ink,
                                                )
                                                Text(
                                                    text = "${strings.production.purchasedPrefix} ${formatQty(stock.purchasedQty)} · ${strings.production.usedPrefix} ${formatQty(stock.consumedQty)} ${stock.material.baseUnit}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.mutedInk,
                                                )
                                            }
                                            MemphisBadge(
                                                text = if (stock.isLowStock) strings.production.stockLowBadge else strings.production.stockOkBadge,
                                                containerColor = if (stock.isLowStock) colors.coral else colors.teal,
                                                contentColor = colors.onMemphisAccent,
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${strings.production.remainingPrefix} ${formatQty(stock.remainingQty)} ${stock.material.baseUnit}",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                                                color = colors.ink,
                                            )
                                            MemphisChip(
                                                selected = true,
                                                onClick = { restockMaterial = stock.material },
                                                label = strings.production.restockCta,
                                                selectedColor = colors.yellow,
                                            )
                                        }
                                        val maxPrice = stock.priceInfo?.highestUnitPrice ?: stock.material.manualHighestUnitPrice
                                        if (maxPrice != null && maxPrice > 0.0) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "${strings.production.highestPriceShortPrefix} ${Rupiah.format(maxPrice.roundToLong())}/${stock.material.baseUnit}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = colors.mutedInk,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ProductionTab.PRICE_HIKES -> {
                        if (uiState.priceHikes.isEmpty()) {
                            item(key = "hikes_empty") {
                                EmptyCard(
                                    title = strings.production.priceHikesEmptyTitle,
                                    subtitle = strings.production.priceHikesEmptySubtitle,
                                )
                            }
                        } else {
                            items(uiState.priceHikes, key = { "hike_${it.material.id}" }) { hike ->
                                MemphisCard(
                                    containerColor = colors.surface,
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = hike.material.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = colors.ink,
                                            modifier = Modifier.weight(1f),
                                        )
                                        MemphisBadge(
                                            text = "+${String.format(Locale.US, "%.1f%%", hike.changePercent)}",
                                            containerColor = colors.coral,
                                            contentColor = colors.onMemphisAccent,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${strings.production.priceFromPrefix}: ${Rupiah.format(hike.previousUnitPrice.roundToLong())}/${hike.material.baseUnit} -> ${strings.production.priceToPrefix}: ${Rupiah.format(hike.latestUnitPrice.roundToLong())}/${hike.material.baseUnit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedInk,
                                    )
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

    if (showMaterialDialog) {
        MaterialEditorDialog(
            editing = editingMaterial,
            onDismiss = { showMaterialDialog = false },
            onSave = { name, kind, unit, threshold, highestPrice, aliases ->
                viewModel.saveMaterial(
                    editingId = editingMaterial?.id,
                    name = name,
                    kind = kind,
                    baseUnit = unit,
                    lowStockThreshold = threshold,
                    manualHighestUnitPrice = highestPrice,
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
            onDismiss = { showRecipeDialog = false },
            onSave = { productId, variantId, materialId, qty, unit ->
                viewModel.saveRecipeItem(
                    editingId = null,
                    productId = productId,
                    variantId = variantId,
                    materialId = materialId,
                    qtyPerBasePortion = qty,
                    unit = unit,
                    toastText = strings.production.savedToast,
                )
                showRecipeDialog = false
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialEditorDialog(
    editing: Material?,
    onDismiss: () -> Unit,
    onSave: (String, MaterialKind, String, Double, Double?, String) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val textFieldColors = memphisTextFieldColors()

    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var kind by remember { mutableStateOf(editing?.kind ?: MaterialKind.INGREDIENT) }
    var unit by remember { mutableStateOf(editing?.baseUnit ?: "gram") }
    var highestPriceText by remember {
        mutableStateOf(
            editing?.manualHighestUnitPrice?.takeIf { it > 0.0 }?.let { formatQty(it) }.orEmpty(),
        )
    }
    var thresholdText by remember { mutableStateOf(editing?.lowStockThreshold?.takeIf { it > 0 }?.toString().orEmpty()) }
    var aliases by remember { mutableStateOf(editing?.aliases?.joinToString(", ").orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.production.addMaterialCta) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    if (name.isNotBlank()) onSave(name, kind, unit, threshold, highestPrice, aliases)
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
private fun RecipeItemEditorDialog(
    products: List<Product>,
    variants: List<SaleVariant>,
    materials: List<Material>,
    onDismiss: () -> Unit,
    onSave: (String, String?, String, Double, String) -> Unit,
) {
    val strings = MemphisTheme.strings
    val colors = MemphisTheme.colors
    val textFieldColors = memphisTextFieldColors()

    var selectedProductId by remember { mutableStateOf(products.firstOrNull()?.id.orEmpty()) }
    var selectedVariantId by remember { mutableStateOf<String?>(null) }
    var selectedMaterialId by remember { mutableStateOf(materials.firstOrNull()?.id.orEmpty()) }
    var qtyText by remember { mutableStateOf("") }
    val selectedMaterial = materials.firstOrNull { it.id == selectedMaterialId }
    val productVariants = variants.filter { it.productId == selectedProductId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.production.addRecipeItemCta) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Text(strings.production.recipeMaterialLabel, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    materials.forEach { mat ->
                        MemphisChip(
                            selected = selectedMaterialId == mat.id,
                            onClick = { selectedMaterialId = mat.id },
                            label = "${mat.name} (${mat.baseUnit})",
                            selectedColor = colors.teal,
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
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    if (selectedProductId.isNotBlank() && selectedMaterialId.isNotBlank() && qty > 0.0) {
                        onSave(selectedProductId, selectedVariantId, selectedMaterialId, qty, selectedMaterial?.baseUnit ?: "gram")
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

private fun formatQty(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
