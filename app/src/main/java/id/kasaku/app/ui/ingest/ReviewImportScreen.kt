package id.kasaku.app.ui.ingest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.ingest.ai.ExtractionProvider
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.theme.MemphisTheme

@Composable
fun ReviewImportScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReviewImportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    text = strings.capture.reviewTitle,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
            }

            val isAi = uiState.provider == ExtractionProvider.GEMINI_AI
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isAi) colors.teal else colors.yellow)
                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (isAi) strings.capture.reviewProviderAi else strings.capture.reviewProviderOcr,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.onMemphisAccent,
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.provider == ExtractionProvider.ON_DEVICE_OCR) {
                item(key = "ocr_notice") {
                    MemphisCard(
                        containerColor = colors.periwinkle,
                        contentColor = colors.onMemphisAccent,
                        cornerRadius = 14.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        val noticeText = if (!uiState.fallbackDetail.isNullOrBlank()) {
                            "${strings.capture.reviewFallbackNotice}\n(${uiState.fallbackError?.name ?: "ERR"}: ${uiState.fallbackDetail})"
                        } else {
                            strings.capture.reviewFallbackNotice
                        }
                        Text(
                            text = noticeText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onMemphisAccent,
                        )
                    }
                }
            }

            if (uiState.errorOccurred) {
                item(key = "review_error") {
                    MemphisCard(
                        containerColor = colors.coral,
                        contentColor = colors.onMemphisAccent,
                        cornerRadius = 14.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Text(
                            text = strings.capture.reviewSavedError,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onMemphisAccent,
                        )
                    }
                }
            }

            if (uiState.rows.isEmpty()) {
                item(key = "review_empty") {
                    MemphisCard(
                        containerColor = colors.surface,
                        contentColor = colors.ink,
                        cornerRadius = 18.dp,
                    ) {
                        Text(
                            text = strings.capture.reviewEmptyTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.capture.reviewEmptySubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedInk,
                        )
                    }
                }
            } else {
                items(
                    items = uiState.rows,
                    key = { it.localId },
                ) { row ->
                    Box(modifier = Modifier.animateItem()) {
                        ReviewCandidateCard(
                            row = row,
                            uiState = uiState,
                            onToggleSelect = { viewModel.toggleSelected(row.localId) },
                            onTypeChange = { viewModel.updateRowType(row.localId, it) },
                            onAmountChange = { viewModel.updateRowAmount(row.localId, it) },
                            onMerchantChange = { viewModel.updateRowMerchant(row.localId, it) },
                            onWalletChange = { viewModel.updateRowWallet(row.localId, it) },
                            onBookChange = { viewModel.updateRowBook(row.localId, it) },
                            onCategoryChange = { viewModel.updateRowCategory(row.localId, it) },
                            onSplitRow = { viewModel.splitRowIntoBusinessAndPersonal(row.localId) },
                        )
                    }
                }
            }
        }

        if (uiState.rows.isNotEmpty()) {
            val selectedCount = uiState.rows.count { it.isSelected }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .border(2.dp, colors.border)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MemphisButton(
                    onClick = { viewModel.saveSelected(asDraft = true, onSaved = onSaved) },
                    enabled = selectedCount > 0 && !uiState.isSaving,
                    containerColor = colors.yellow,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = strings.capture.reviewSaveDrafts,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    )
                }
                MemphisButton(
                    onClick = { viewModel.saveSelected(asDraft = false, onSaved = onSaved) },
                    enabled = selectedCount > 0 && !uiState.isSaving,
                    containerColor = colors.teal,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "${strings.capture.reviewConfirmSelected} ($selectedCount)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewCandidateCard(
    row: ReviewCandidateRow,
    uiState: ReviewImportUiState,
    onToggleSelect: () -> Unit,
    onTypeChange: (TxType) -> Unit,
    onAmountChange: (String) -> Unit,
    onMerchantChange: (String) -> Unit,
    onWalletChange: (String) -> Unit,
    onBookChange: (String) -> Unit,
    onCategoryChange: (String?) -> Unit,
    onSplitRow: () -> Unit = {},
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val textFieldColors = memphisTextFieldColors()
    val targetBook = uiState.books.firstOrNull { it.id == row.bookId }
    val matchingCategories = uiState.categories.filter { cat ->
        targetBook == null || cat.bookKind == targetBook.kind
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = if (row.type == TxType.INCOME) colors.teal else colors.coral,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(onClick = onToggleSelect),
                contentAlignment = Alignment.Center,
            ) {
                Checkbox(
                    checked = row.isSelected,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.teal,
                        checkmarkColor = colors.onMemphisAccent,
                        uncheckedColor = colors.border,
                    ),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = IndonesianFormatters.formatShortDate(row.occurredAtMillis, strings.language),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mutedInk,
                )
                if (row.isPossibleDuplicate) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.coral)
                            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = strings.capture.reviewDuplicateBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.onMemphisAccent,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MemphisChip(
                    selected = row.type == TxType.EXPENSE,
                    onClick = { onTypeChange(TxType.EXPENSE) },
                    label = strings.txExpense,
                    selectedColor = colors.coral,
                )
                MemphisChip(
                    selected = row.type == TxType.INCOME,
                    onClick = { onTypeChange(TxType.INCOME) },
                    label = strings.txIncome,
                    selectedColor = colors.teal,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = row.merchant,
                onValueChange = onMerchantChange,
                label = { Text(strings.capture.reviewMerchantLabel) },
                singleLine = true,
                colors = textFieldColors,
                modifier = Modifier.weight(1.2f),
            )
            OutlinedTextField(
                value = row.amountInput,
                onValueChange = onAmountChange,
                label = { Text(strings.capture.reviewAmountLabel) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = textFieldColors,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = strings.capture.reviewBookLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            uiState.books.forEach { book ->
                MemphisChip(
                    selected = row.bookId == book.id,
                    onClick = { onBookChange(book.id) },
                    label = book.name,
                    selectedColor = if (book.kind == BookKind.BUSINESS) colors.teal else colors.yellow,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.capture.reviewWalletLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            uiState.wallets.forEach { wallet ->
                MemphisChip(
                    selected = row.walletId == wallet.id,
                    onClick = { onWalletChange(wallet.id) },
                    label = wallet.name,
                    selectedColor = colors.periwinkle,
                )
            }
        }

        val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
        val personalBook = uiState.books.firstOrNull { it.kind == BookKind.PERSONAL }
        val businessBook = uiState.books.firstOrNull { it.kind == BookKind.BUSINESS }
        val matchedNames = row.items.mapNotNull { it.matchedMaterialName }.distinct()
        val unmatchedNames = row.items.filter { it.matchedMaterialId == null }.map { it.nameRaw.trim() }.filter { it.isNotBlank() }.distinct()

        if (row.items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                row.items.forEach { item ->
                    val pricePart = if (item.price > 0L) " • ${id.kasaku.app.core.money.Rupiah.format(item.price)}" else ""
                    val label = item.matchedNote?.let {
                        if (isId) "Cocok: $it$pricePart" else "Matched: $it$pricePart"
                    } ?: if (isId) {
                        "Item baru: ${item.nameRaw}$pricePart"
                    } else {
                        "New item: ${item.nameRaw}$pricePart"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (item.matchedMaterialId != null) colors.teal else colors.coral,
                    )
                }
            }
        }

        val isMixedReceipt = matchedNames.isNotEmpty() && unmatchedNames.isNotEmpty() &&
            businessBook != null && personalBook != null
        val bizSum = row.items.filter { it.matchedMaterialId != null }.sumOf { it.price }
        val persSum = row.items.filter { it.matchedMaterialId == null }.sumOf { it.price }

        if (isMixedReceipt && row.type == TxType.EXPENSE) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.yellow)
                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isId) {
                        "Struk campur! Usaha: ${id.kasaku.app.core.money.Rupiah.format(bizSum)} (${row.items.count { it.matchedMaterialId != null }} item) • Pribadi: ${id.kasaku.app.core.money.Rupiah.format(persSum)} (${row.items.count { it.matchedMaterialId == null }} item)."
                    } else {
                        "Mixed receipt! Business: ${id.kasaku.app.core.money.Rupiah.format(bizSum)} (${row.items.count { it.matchedMaterialId != null }}) • Personal: ${id.kasaku.app.core.money.Rupiah.format(persSum)} (${row.items.count { it.matchedMaterialId == null }})."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MemphisChip(
                        selected = true,
                        onClick = onSplitRow,
                        label = if (isId) "PISAH JADI 2 TX" else "SPLIT (2 TX)",
                        selectedColor = colors.teal,
                    )
                    MemphisChip(
                        selected = false,
                        onClick = { onBookChange(businessBook!!.id) },
                        label = if (isId) "SEMUA USAHA" else "ALL BUSINESS",
                        unselectedColor = colors.surface,
                    )
                    MemphisChip(
                        selected = false,
                        onClick = { onBookChange(personalBook!!.id) },
                        label = if (isId) "SEMUA PRIBADI" else "ALL PERSONAL",
                        unselectedColor = colors.surface,
                    )
                }
            }
        } else if (targetBook?.kind == BookKind.PERSONAL && matchedNames.isNotEmpty() && businessBook != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.yellow)
                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (isId) {
                        "Ada bahan Usaha (${matchedNames.take(2).joinToString(", ")}). Pindah ke Usaha?"
                    } else {
                        "Business items found (${matchedNames.take(2).joinToString(", ")}). Switch to Business?"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                )
                MemphisChip(
                    selected = true,
                    onClick = { onBookChange(businessBook.id) },
                    label = if (isId) "USAHA" else "BUSINESS",
                    selectedColor = colors.teal,
                )
            }
        } else if (targetBook?.kind == BookKind.BUSINESS && unmatchedNames.isNotEmpty() && personalBook != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.periwinkle)
                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (isId) {
                        "Item baru (${unmatchedNames.take(2).joinToString(", ")}). Tetap di Usaha atau pindah ke Pribadi?"
                    } else {
                        "New items (${unmatchedNames.take(2).joinToString(", ")}). Keep in Business or move to Personal?"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                )
                MemphisChip(
                    selected = true,
                    onClick = { onBookChange(personalBook.id) },
                    label = if (isId) "PRIBADI" else "PERSONAL",
                    selectedColor = colors.yellow,
                )
            }
        }

        if (matchingCategories.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.capture.reviewCategoryLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.mutedInk,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                matchingCategories.forEach { cat ->
                    MemphisChip(
                        selected = row.categoryId == cat.id,
                        onClick = { onCategoryChange(cat.id) },
                        label = cat.name,
                        selectedColor = colors.yellow,
                    )
                }
            }
        }
    }
}
