package id.kasaku.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ui.components.CategoryGlyph
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.RupiahThousandVisualTransformation
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.theme.MemphisTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun BookEditDialog(
    editing: Book?,
    onDismiss: () -> Unit,
    onSave: (name: String, kind: BookKind) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var kind by remember(editing) { mutableStateOf(editing?.kind ?: BookKind.PERSONAL) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing != null) strings.settings.dialogEditBook else strings.settings.dialogAddBook) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(strings.settings.dialogBookName) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = memphisTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemphisChip(
                        selected = kind == BookKind.PERSONAL,
                        onClick = { kind = BookKind.PERSONAL },
                        label = strings.bookPersonal,
                        selectedColor = colors.yellow,
                    )
                    MemphisChip(
                        selected = kind == BookKind.BUSINESS,
                        onClick = { kind = BookKind.BUSINESS },
                        label = strings.bookBusiness,
                        selectedColor = colors.teal,
                    )
                }
                if (error != null) {
                    Text(error!!, color = memphisDestructiveInk(), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.trim().isEmpty()) {
                        error = strings.settings.dialogBookNameRequired
                    } else {
                        onSave(name.trim(), kind)
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionSave, color = colors.ink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionCancel, color = colors.ink)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun WalletEditDialog(
    editing: Wallet?,
    books: List<Book>,
    onDismiss: () -> Unit,
    onSave: (
        bookId: String,
        name: String,
        bankLabel: String,
        openingBalance: Long,
        openingDate: LocalDate,
        isArchived: Boolean,
    ) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    var bookId by remember(editing, books) {
        mutableStateOf(editing?.bookId ?: books.firstOrNull()?.id.orEmpty())
    }
    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var bankLabel by remember(editing) { mutableStateOf(editing?.bankLabel.orEmpty()) }
    var balanceInput by remember(editing) {
        mutableStateOf(editing?.openingBalance?.toString() ?: "0")
    }
    var openingDate by remember(editing) {
        mutableStateOf(editing?.openingDate ?: LocalDate.now(DefaultLedgerCalculator.JAKARTA_ZONE))
    }
    var isArchived by remember(editing) { mutableStateOf(editing?.isArchived ?: false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing != null) strings.settings.dialogEditWallet else strings.settings.dialogAddWallet) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    books.forEach { book ->
                        MemphisChip(
                            selected = book.id == bookId,
                            onClick = { bookId = book.id },
                            label = book.name,
                            selectedColor = if (book.kind == BookKind.BUSINESS) colors.teal else colors.yellow,
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(strings.settings.dialogWalletName) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = memphisTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = bankLabel,
                    onValueChange = { bankLabel = it },
                    label = { Text(strings.settings.dialogBankLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = memphisTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = balanceInput,
                    onValueChange = { raw ->
                        val cleaned = buildString {
                            raw.forEachIndexed { idx, ch ->
                                if (ch.isDigit() || (ch == '-' && idx == 0)) append(ch)
                            }
                        }
                        balanceInput = cleaned
                        error = null
                    },
                    label = { Text(strings.settings.dialogOpeningBalance) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = memphisTextFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = RupiahThousandVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                MemphisChip(
                    selected = false,
                    onClick = { showDatePicker = true },
                    label = strings.settingsOpeningDateChip(
                        IndonesianFormatters.formatDate(openingDate, strings.language),
                    ),
                    unselectedColor = colors.surfaceElevated,
                )
                if (editing != null) {
                    MemphisChip(
                        selected = isArchived,
                        onClick = { isArchived = !isArchived },
                        label = if (isArchived) strings.settings.statusArchived else strings.settings.statusActive,
                        selectedColor = colors.coral,
                    )
                }
                if (error != null) {
                    Text(error!!, color = memphisDestructiveInk(), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsedBalance = Rupiah.parse(balanceInput)
                    when {
                        bookId.isBlank() -> error = strings.settings.dialogSelectBookFirst
                        name.trim().isEmpty() -> error = strings.settings.dialogWalletNameRequired
                        parsedBalance == null -> error = strings.settings.dialogOpeningBalanceInvalid
                        else -> onSave(
                            bookId,
                            name.trim(),
                            bankLabel.trim(),
                            parsedBalance,
                            openingDate,
                            isArchived,
                        )
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionSave, color = colors.ink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionCancel, color = colors.ink)
            }
        },
    )

    if (showDatePicker) {
        val initialUtcMillis = remember(openingDate) {
            openingDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            openingDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
                ) {
                    Text(strings.actionPick, color = colors.ink, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
                ) {
                    Text(strings.actionCancel, color = colors.ink)
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
internal fun PartnersManagerDialog(
    existingPartners: List<Partner>,
    newIdGenerator: () -> String,
    onDismiss: () -> Unit,
    onSave: (List<PartnerDraft>) -> String?,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val drafts = remember(existingPartners) {
        mutableStateListOf<PartnerDraft>().apply {
            existingPartners.forEach { p ->
                add(
                    PartnerDraft(
                        id = p.id,
                        name = p.name,
                        sharePercentText = (p.shareBps / 100).toString(),
                        isSelf = p.isSelf,
                        openingCapital = p.openingCapital,
                        createdAt = p.createdAt,
                    ),
                )
            }
        }
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val activeDrafts = drafts.filter { !it.isDeleted }
    val totalPercent = activeDrafts.sumOf { it.sharePercentText.trim().toIntOrNull() ?: 0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.settings.dialogPartnersTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = strings.settingsPartnerTotalHint(totalPercent),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (activeDrafts.isEmpty() || totalPercent == 100) colors.ink else memphisDestructiveInk(),
                )

                drafts.forEachIndexed { index, draft ->
                    if (!draft.isDeleted) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = draft.name,
                                    onValueChange = {
                                        drafts[index] = draft.copy(name = it)
                                        validationError = null
                                    },
                                    label = { Text(strings.settings.dialogPartnerName) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = memphisTextFieldColors(),
                                    modifier = Modifier.weight(1.4f),
                                )
                                OutlinedTextField(
                                    value = draft.sharePercentText,
                                    onValueChange = {
                                        drafts[index] = draft.copy(sharePercentText = it.filter { ch -> ch.isDigit() })
                                        validationError = null
                                    },
                                    label = { Text("%") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = memphisTextFieldColors(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(0.8f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MemphisChip(
                                    selected = draft.isSelf,
                                    onClick = {
                                        drafts.forEachIndexed { i, item ->
                                            drafts[i] = item.copy(isSelf = i == index)
                                        }
                                    },
                                    label = if (draft.isSelf) {
                                        strings.settings.dialogPartnerSelf
                                    } else {
                                        strings.settings.dialogPartnerMarkSelf
                                    },
                                    selectedColor = colors.teal,
                                )
                                TextButton(
                                    onClick = {
                                        drafts[index] = draft.copy(isDeleted = true)
                                        validationError = null
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = memphisDestructiveInk()),
                                ) {
                                    Text(strings.actionDelete, color = memphisDestructiveInk())
                                }
                            }
                        }
                    }
                }

                MemphisChip(
                    selected = true,
                    onClick = {
                        val defaultPct = if (activeDrafts.isEmpty()) "100" else "0"
                        drafts.add(
                            PartnerDraft(
                                id = newIdGenerator(),
                                name = "",
                                sharePercentText = defaultPct,
                                isSelf = activeDrafts.isEmpty(),
                                openingCapital = 0L,
                                createdAt = 0L,
                            ),
                        )
                        validationError = null
                    },
                    label = strings.settings.dialogAddPartner,
                    selectedColor = colors.yellow,
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = memphisDestructiveInk(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = onSave(drafts.toList())
                    if (err != null) validationError = err
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.settings.dialogSavePartners, color = colors.ink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionCancel, color = colors.ink)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryEditDialog(
    editing: Category?,
    onDismiss: () -> Unit,
    onSave: (
        bookKind: BookKind,
        name: String,
        iconKey: String,
        colorKey: String,
        isArchived: Boolean,
    ) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    var bookKind by remember(editing) { mutableStateOf(editing?.bookKind ?: BookKind.PERSONAL) }
    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var iconKey by remember(editing) { mutableStateOf(editing?.iconKey ?: "tag") }
    var colorKey by remember(editing) { mutableStateOf(editing?.colorKey ?: "yellow") }
    var isArchived by remember(editing) { mutableStateOf(editing?.isArchived ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    val iconOptions = listOf("utensils", "route", "bag", "bolt", "heart", "basket", "box", "tool", "coin", "tag")
    val colorOptions = listOf("yellow", "teal", "coral", "periwinkle")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing != null) strings.settings.dialogEditCategory else strings.settings.dialogAddCategory) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemphisChip(
                        selected = bookKind == BookKind.PERSONAL,
                        onClick = { bookKind = BookKind.PERSONAL },
                        label = strings.bookPersonal,
                        selectedColor = colors.yellow,
                    )
                    MemphisChip(
                        selected = bookKind == BookKind.BUSINESS,
                        onClick = { bookKind = BookKind.BUSINESS },
                        label = strings.bookBusiness,
                        selectedColor = colors.teal,
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(strings.settings.dialogCategoryName) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = memphisTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(strings.settings.dialogColorLabel, style = MaterialTheme.typography.labelMedium, color = colors.mutedInk)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    colorOptions.forEach { ck ->
                        MemphisChip(
                            selected = colorKey == ck,
                            onClick = { colorKey = ck },
                            label = ck.replaceFirstChar { it.uppercase() },
                            selectedColor = colors.resolveAccent(ck),
                        )
                    }
                }
                Text(strings.settings.dialogIconLabel, style = MaterialTheme.typography.labelMedium, color = colors.mutedInk)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    iconOptions.forEach { ik ->
                        MemphisChip(
                            selected = iconKey == ik,
                            onClick = { iconKey = ik },
                            label = ik,
                            selectedColor = colors.resolveAccent(colorKey),
                            leadingIcon = {
                                CategoryGlyph(iconKey = ik, colorKey = colorKey, size = 22.dp)
                            },
                        )
                    }
                }
                if (editing != null) {
                    MemphisChip(
                        selected = isArchived,
                        onClick = { isArchived = !isArchived },
                        label = if (isArchived) strings.settings.statusArchived else strings.settings.statusActive,
                        selectedColor = colors.coral,
                    )
                }
                if (error != null) {
                    Text(error!!, color = memphisDestructiveInk(), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.trim().isEmpty()) {
                        error = strings.settings.dialogCategoryNameRequired
                    } else {
                        onSave(bookKind, name.trim(), iconKey, colorKey, isArchived)
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionSave, color = colors.ink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionCancel, color = colors.ink)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SaleVariantEditDialog(
    editing: SaleVariant?,
    products: List<Product>,
    onDismiss: () -> Unit,
    onSave: (
        productName: String,
        variantName: String,
        price: Long,
        portionFactor: Double,
    ) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val initialProductName = editing?.let { v ->
        products.firstOrNull { it.id == v.productId }?.name
    }.orEmpty()
    var productName by remember(editing) { mutableStateOf(initialProductName) }
    var addingNewProduct by remember(editing) { mutableStateOf(products.isEmpty()) }
    var variantName by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var priceInput by remember(editing) { mutableStateOf(editing?.price?.toString().orEmpty()) }
    val presetPortions = remember {
        listOf(1.0 to "1x Utuh", 0.5 to "1/2", 0.25 to "1/4", 0.0 to "Tester")
    }
    var portionInput by remember(editing) {
        mutableStateOf(editing?.portionFactor?.toString() ?: "1.0")
    }
    var customPortionSelected by remember(editing) {
        val f = editing?.portionFactor ?: 1.0
        mutableStateOf(presetPortions.none { kotlin.math.abs(it.first - f) < 0.001 })
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing != null) strings.settings.dialogEditVariant else strings.settings.dialogAddVariant) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    products.forEach { prod ->
                        MemphisChip(
                            selected = !addingNewProduct && productName.equals(prod.name, ignoreCase = true),
                            onClick = {
                                productName = prod.name
                                addingNewProduct = false
                                error = null
                            },
                            label = prod.name,
                            selectedColor = colors.yellow,
                        )
                    }
                    MemphisChip(
                        selected = addingNewProduct,
                        onClick = {
                            productName = ""
                            addingNewProduct = true
                            error = null
                        },
                        label = strings.actionAdd,
                        selectedColor = colors.teal,
                    )
                }
                if (addingNewProduct || productName.isBlank() || products.none { it.name.equals(productName, ignoreCase = true) }) {
                    OutlinedTextField(
                        value = productName,
                        onValueChange = {
                            productName = it
                            error = null
                        },
                        label = { Text(strings.settings.dialogProductName) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = variantName,
                    onValueChange = {
                        variantName = it
                        error = null
                    },
                    label = { Text(strings.settings.dialogVariantName) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = memphisTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { raw ->
                        priceInput = raw.filter { it.isDigit() }
                        error = null
                    },
                    label = { Text(strings.settings.dialogSellingPrice) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = memphisTextFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = RupiahThousandVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = strings.settings.dialogPortionFactor,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.mutedInk,
                )
                val currentFactor = portionInput.replace(',', '.').toDoubleOrNull()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presetPortions.forEach { (value, label) ->
                        val isMatch = !customPortionSelected && currentFactor != null &&
                            kotlin.math.abs(currentFactor - value) < 0.001
                        val displayLabel = if (strings.language == id.kasaku.app.data.preferences.AppLanguage.EN && value == 1.0) {
                            "1x Full"
                        } else {
                            label
                        }
                        MemphisChip(
                            selected = isMatch,
                            onClick = {
                                customPortionSelected = false
                                portionInput = value.toString()
                            },
                            label = displayLabel,
                            selectedColor = colors.periwinkle,
                        )
                    }
                    MemphisChip(
                        selected = customPortionSelected,
                        onClick = { customPortionSelected = true },
                        label = "Custom",
                        selectedColor = colors.coral,
                    )
                }
                if (customPortionSelected) {
                    OutlinedTextField(
                        value = portionInput,
                        onValueChange = { portionInput = it },
                        label = { Text(strings.settings.dialogPortionFactor) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = memphisTextFieldColors(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (error != null) {
                    Text(error!!, color = memphisDestructiveInk(), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val price = Rupiah.parse(priceInput) ?: 0L
                    val factor = portionInput.replace(',', '.').toDoubleOrNull() ?: 1.0
                    when {
                        productName.trim().isEmpty() -> error = strings.settings.dialogProductNameRequired
                        variantName.trim().isEmpty() -> error = strings.settings.dialogVariantNameRequired
                        price <= 0L -> error = strings.settings.dialogVariantPriceInvalid
                        else -> onSave(productName.trim(), variantName.trim(), price, factor)
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionSave, color = colors.ink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
            ) {
                Text(strings.actionCancel, color = colors.ink)
            }
        },
    )
}
