package id.kasaku.app.ui.sales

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.RupiahThousandVisualTransformation
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.theme.MemphisTheme

private class BulkDraftRowState(
    val key: Int,
    initialBuyer: String,
    initialVariantId: String,
    initialPriceInput: String,
) {
    var buyer by mutableStateOf(initialBuyer)
    var variantId by mutableStateOf(initialVariantId)
    var qty by mutableIntStateOf(1)
    var priceInput by mutableStateOf(initialPriceInput)
    var isPaid by mutableStateOf(false)
    var note by mutableStateOf("")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BulkSalesOrderBottomSheet(
    variants: List<SaleVariantOption>,
    wallets: List<Wallet>,
    defaultWalletId: String,
    onDismiss: () -> Unit,
    onSaveAll: (drafts: List<BulkOrderDraft>, walletId: String?) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val firstVariant = variants.firstOrNull()

    var nextKey by remember { mutableIntStateOf(2) }
    val rows = remember {
        mutableStateListOf(
            BulkDraftRowState(
                key = 1,
                initialBuyer = "",
                initialVariantId = firstVariant?.id.orEmpty(),
                initialPriceInput = firstVariant?.price?.takeIf { it > 0L }?.toString().orEmpty(),
            ),
        )
    }
    var selectedWalletId by remember(defaultWalletId) { mutableStateOf(defaultWalletId) }
    var formError by remember { mutableStateOf<String?>(null) }

    val anyPaid = rows.any { it.isPaid }
    val totalPreview = rows.sumOf { row ->
        val p = Rupiah.parse(row.priceInput) ?: 0L
        row.qty.toLong() * p
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isId) "Input Pesanan Massal" else "Bulk Orders",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
                Text(
                    text = if (isId) {
                        "Tambah banyak pembeli atau varian sekaligus. Pembeli otomatis mengikuti baris sebelumnya."
                    } else {
                        "Add multiple buyers or variants at once. New rows copy the previous buyer by default."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedInk,
                )
            }

            if (formError != null) {
                MemphisCard(
                    containerColor = colors.coral,
                    contentColor = colors.onMemphisAccent,
                    cornerRadius = 12.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(10.dp),
                ) {
                    Text(
                        text = formError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onMemphisAccent,
                    )
                }
            }

            rows.forEachIndexed { index, row ->
                MemphisCard(
                    containerColor = colors.background,
                    contentColor = colors.ink,
                    accentStripeColor = if (row.isPaid) colors.teal else colors.yellow,
                    cornerRadius = 16.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isId) "Pesanan #${index + 1}" else "Order #${index + 1}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                        if (rows.size > 1) {
                            Text(
                                text = if (isId) "Hapus" else "Remove",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = memphisDestructiveInk(),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { rows.removeAt(index) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = row.buyer,
                        onValueChange = { row.buyer = it; formError = null },
                        label = { Text(strings.sales.buyerNameLabel) },
                        singleLine = true,
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        variants.forEach { variant ->
                            MemphisChip(
                                selected = row.variantId == variant.id,
                                onClick = {
                                    row.variantId = variant.id
                                    if (variant.price > 0L) {
                                        row.priceInput = variant.price.toString()
                                    }
                                    formError = null
                                },
                                label = variant.displayLabel,
                                selectedColor = colors.periwinkle,
                                unselectedColor = colors.surface,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface)
                                    .border(2.dp, colors.border, RoundedCornerShape(10.dp))
                                    .clickable { if (row.qty > 1) row.qty -= 1 },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("-", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink)
                            }
                            Text(
                                text = row.qty.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.ink,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.yellow)
                                    .border(2.dp, colors.border, RoundedCornerShape(10.dp))
                                    .clickable { row.qty += 1 },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("+", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = colors.onMemphisAccent)
                            }
                        }

                        OutlinedTextField(
                            value = row.priceInput,
                            onValueChange = { raw: String ->
                                row.priceInput = raw.filter(Char::isDigit)
                                formError = null
                            },
                            label = { Text(strings.sales.unitPriceLabel) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = RupiahThousandVisualTransformation(),
                            colors = memphisTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MemphisChip(
                            selected = row.isPaid,
                            onClick = { row.isPaid = !row.isPaid },
                            label = if (row.isPaid) strings.sales.badgePaid else strings.sales.filterUnpaid,
                            selectedColor = colors.teal,
                            unselectedColor = colors.surface,
                        )
                        val subtotal = row.qty.toLong() * (Rupiah.parse(row.priceInput) ?: 0L)
                        Text(
                            text = Rupiah.format(subtotal),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                    }
                }
            }

            if (anyPaid && wallets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isId) "Dompet penerima (untuk yang Lunas)" else "Receiving wallet (for Paid rows)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.ink,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        wallets.forEach { w ->
                            MemphisChip(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id },
                                label = w.name,
                                selectedColor = colors.teal,
                                unselectedColor = colors.background,
                            )
                        }
                    }
                }
            }

            MemphisButton(
                onClick = {
                    val prev = rows.lastOrNull()
                    val vId = prev?.variantId?.ifBlank { firstVariant?.id.orEmpty() } ?: firstVariant?.id.orEmpty()
                    val vPrice = variants.firstOrNull { it.id == vId }?.price ?: 0L
                    rows += BulkDraftRowState(
                        key = nextKey++,
                        initialBuyer = prev?.buyer.orEmpty(),
                        initialVariantId = vId,
                        initialPriceInput = if (vPrice > 0L) vPrice.toString() else prev?.priceInput.orEmpty(),
                    )
                },
                containerColor = colors.periwinkle,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MemphisVectorIcon(
                    icon = MemphisIcon.Add,
                    tint = colors.onMemphisAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isId) "TAMBAH BARIS" else "ADD ROW",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isId) "${rows.size} pesanan" else "${rows.size} orders",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.mutedInk,
                )
                Text(
                    text = Rupiah.format(totalPreview),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
            }

            MemphisButton(
                onClick = {
                    val drafts = mutableListOf<BulkOrderDraft>()
                    for ((idx, row) in rows.withIndex()) {
                        val cleanBuyer = row.buyer.trim()
                        val unitPrice = Rupiah.parse(row.priceInput) ?: 0L
                        if (cleanBuyer.isEmpty()) {
                            formError = if (isId) "Baris #${idx + 1}: nama pembeli wajib diisi." else "Row #${idx + 1}: buyer name is required."
                            return@MemphisButton
                        }
                        if (row.variantId.isBlank()) {
                            formError = if (isId) "Baris #${idx + 1}: pilih varian terlebih dahulu." else "Row #${idx + 1}: select a variant."
                            return@MemphisButton
                        }
                        if (row.qty <= 0 || unitPrice <= 0L) {
                            formError = if (isId) "Baris #${idx + 1}: qty & harga harus lebih dari 0." else "Row #${idx + 1}: qty and price must be > 0."
                            return@MemphisButton
                        }
                        drafts += BulkOrderDraft(
                            buyer = cleanBuyer,
                            variantId = row.variantId,
                            qty = row.qty,
                            unitPrice = unitPrice,
                            isPaid = row.isPaid,
                            note = row.note.trim(),
                        )
                    }
                    if (anyPaid && selectedWalletId.isBlank()) {
                        formError = strings.sales.errorMissingWalletOnPaidSave
                        return@MemphisButton
                    }
                    onSaveAll(drafts, selectedWalletId.ifBlank { null })
                },
                containerColor = colors.teal,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
            ) {
                Text(
                    text = if (isId) "SIMPAN SEMUA (${rows.size})" else "SAVE ALL (${rows.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
