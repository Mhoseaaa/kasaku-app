package id.kasaku.app.ui.sales

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.RupiahThousandVisualTransformation
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.theme.MemphisTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SalesOrderBottomSheet(
    editingOrder: SalesOrderItem?,
    variants: List<SaleVariantOption>,
    wallets: List<Wallet>,
    defaultWalletId: String,
    customerSuggestions: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        buyer: String,
        variantId: String,
        qty: Int,
        unitPrice: Long,
        isPaid: Boolean,
        walletId: String?,
        note: String,
        dueAtMillis: Long?,
    ) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialVariant = variants.firstOrNull { it.id == editingOrder?.variantId } ?: variants.firstOrNull()

    var buyer by remember(editingOrder) { mutableStateOf(editingOrder?.buyer.orEmpty()) }
    var selectedVariantId by remember(editingOrder, initialVariant) {
        mutableStateOf(editingOrder?.variantId ?: initialVariant?.id.orEmpty())
    }
    var qty by remember(editingOrder) { mutableIntStateOf(editingOrder?.qty ?: 1) }
    var priceInput by remember(editingOrder, initialVariant) {
        mutableStateOf((editingOrder?.unitPrice ?: initialVariant?.price ?: 0L).takeIf { it > 0L }?.toString().orEmpty())
    }
    var isPaid by remember(editingOrder) { mutableStateOf(editingOrder?.isPaid ?: false) }
    var selectedWalletId by remember(defaultWalletId) { mutableStateOf(defaultWalletId) }
    var note by remember(editingOrder) { mutableStateOf(editingOrder?.note.orEmpty()) }
    var dueAtMillis by remember(editingOrder) { mutableStateOf(editingOrder?.dueAtMillis) }
    var formError by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val parsedPrice = Rupiah.parse(priceInput) ?: 0L
    val totalPreview = qty.toLong() * parsedPrice

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (editingOrder != null) strings.sales.editOrderTitle else strings.sales.addOrderCta,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
                if (editingOrder != null) {
                    val destructiveInk = memphisDestructiveInk()
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showDeleteConfirm = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        MemphisVectorIcon(
                            icon = MemphisIcon.Delete,
                            tint = destructiveInk,
                            modifier = Modifier.size(20.dp),
                            contentDescription = strings.sales.deleteOrderContentDesc,
                        )
                    }
                }
            }

            val fieldColors = memphisTextFieldColors(containerColor = colors.surfaceElevated)
            OutlinedTextField(
                value = buyer,
                onValueChange = {
                    buyer = it
                    formError = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(strings.sales.buyerNameLabel) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            val filteredCustomers = remember(buyer, customerSuggestions) {
                val q = buyer.trim().lowercase()
                customerSuggestions
                    .filter { name -> q.isEmpty() || (name.lowercase().contains(q) && !name.equals(buyer.trim(), ignoreCase = true)) }
                    .take(5)
            }
            if (filteredCustomers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    filteredCustomers.forEach { name ->
                        MemphisChip(
                            selected = false,
                            onClick = { buyer = name; formError = null },
                            label = name,
                            unselectedColor = colors.surfaceElevated,
                        )
                    }
                }
            }

            if (variants.isNotEmpty()) {
                Text(
                    text = strings.sales.pickVariantLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    variants.forEach { variant ->
                        MemphisChip(
                            selected = variant.id == selectedVariantId,
                            onClick = {
                                selectedVariantId = variant.id
                                priceInput = variant.price.toString()
                                formError = null
                            },
                            label = variant.displayLabel,
                            selectedColor = colors.yellow,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.sales.quantityLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedInk,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MemphisChip(
                            selected = false,
                            onClick = { if (qty > 1) qty -= 1 },
                            label = "-",
                            unselectedColor = colors.surfaceElevated,
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                        )
                        Text(
                            text = qty.toString(),
                            style = MemphisTheme.numericTypography.amountCard,
                            color = colors.ink,
                        )
                        MemphisChip(
                            selected = false,
                            onClick = { qty += 1 },
                            label = "+",
                            unselectedColor = colors.surfaceElevated,
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { raw ->
                        priceInput = raw.filter { it.isDigit() }
                        formError = null
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text(strings.sales.unitPriceLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = RupiahThousandVisualTransformation(),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceElevated)
                    .border(1.5.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.sales.orderTotalLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.mutedInk,
                    )
                    Text(
                        text = Rupiah.format(totalPreview),
                        style = MemphisTheme.numericTypography.amountCard,
                        color = colors.ink,
                    )
                }
            }

            if (editingOrder?.isPaid != true) {
                Text(
                    text = strings.sales.paymentStatusLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemphisChip(
                        selected = !isPaid,
                        onClick = { isPaid = false },
                        label = strings.sales.filterUnpaid,
                        selectedColor = colors.coral,
                    )
                    MemphisChip(
                        selected = isPaid,
                        onClick = { isPaid = true },
                        label = strings.sales.filterPaid,
                        selectedColor = colors.teal,
                    )
                }

                if (isPaid && wallets.isNotEmpty()) {
                    Text(
                        text = strings.sales.intoWalletLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedInk,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        wallets.forEach { wallet ->
                            MemphisChip(
                                selected = wallet.id == selectedWalletId,
                                onClick = { selectedWalletId = wallet.id },
                                label = wallet.name,
                                selectedColor = colors.teal,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(strings.sales.noteOptionalLabel) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            // Optional Pre-Order Delivery / Pickup Due Date
            val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
            val zone = id.kasaku.app.domain.ledger.DefaultLedgerCalculator.JAKARTA_ZONE
            val today = java.time.LocalDate.now(zone)
            val dueLabel = dueAtMillis?.let {
                id.kasaku.app.ui.components.IndonesianFormatters.formatShortDate(it, strings.language)
            } ?: if (isId) "Tanpa jadwal kirim" else "No due date"
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isId) "Tanggal Kirim / Ambil (PO): $dueLabel" else "Delivery / Pickup Date: $dueLabel",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.mutedInk,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val quickDays = listOf(
                        (if (isId) "Hari ini" else "Today") to today,
                        (if (isId) "Besok" else "Tomorrow") to today.plusDays(1),
                        "+3H" to today.plusDays(3),
                        "+7H" to today.plusDays(7),
                    )
                    quickDays.forEach { (label, d) ->
                        val millis = d.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                        MemphisChip(
                            selected = dueAtMillis != null && java.time.Instant.ofEpochMilli(dueAtMillis!!).atZone(zone).toLocalDate() == d,
                            onClick = { dueAtMillis = millis },
                            label = label,
                            selectedColor = colors.periwinkle,
                            unselectedColor = colors.surfaceElevated,
                        )
                    }
                    if (dueAtMillis != null) {
                        MemphisChip(
                            selected = false,
                            onClick = { dueAtMillis = null },
                            label = if (isId) "Hapus" else "Clear",
                            unselectedColor = colors.surfaceElevated,
                        )
                    }
                }
            }

            if (formError != null) {
                Text(
                    text = formError!!,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = memphisDestructiveInk(),
                )
            }

            MemphisButton(
                onClick = {
                    val unitPrice = Rupiah.parse(priceInput) ?: 0L
                    when {
                        buyer.trim().isEmpty() -> formError = strings.sales.errorBuyerRequired
                        unitPrice <= 0L -> formError = strings.sales.errorUnitPricePositive
                        else -> onSave(
                            buyer.trim(),
                            selectedVariantId.ifBlank { "custom" },
                            qty,
                            unitPrice,
                            isPaid,
                            selectedWalletId,
                            note.trim(),
                            dueAtMillis,
                        )
                    }
                },
                containerColor = if (isPaid) colors.teal else colors.yellow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MemphisVectorIcon(
                    icon = MemphisIcon.Check,
                    tint = colors.onMemphisAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (editingOrder != null) strings.actionSaveChanges else strings.sales.saveOrderCta,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDeleteConfirm && editingOrder != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.sales.deleteConfirmTitle) },
            text = { Text(strings.salesDeleteConfirmMessage(editingOrder.buyer)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingOrder.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = memphisDestructiveInk()),
                ) {
                    Text(strings.actionDelete, color = memphisDestructiveInk(), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
                ) {
                    Text(strings.actionCancel, color = colors.ink)
                }
            },
        )
    }
}
