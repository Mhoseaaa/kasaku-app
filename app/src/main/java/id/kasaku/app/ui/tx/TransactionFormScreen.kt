package id.kasaku.app.ui.tx

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.ingest.ai.ExtractionProvider
import id.kasaku.app.ingest.ai.ImageHint
import id.kasaku.app.ui.components.AnimatedRupiahText
import id.kasaku.app.ui.components.CategoryGlyph
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisMotionSpecs
import id.kasaku.app.ui.components.MemphisPillSwitch
import id.kasaku.app.ui.components.MemphisSwitchOption
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisClippedSizeTransform
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.memphisFadeThroughEnter
import id.kasaku.app.ui.components.memphisFadeThroughExit
import id.kasaku.app.ui.components.memphisSharedAxisYEnter
import id.kasaku.app.ui.components.memphisSharedAxisYExit
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun TransactionFormScreen(
    txId: String?,
    initialBookKind: BookKind,
    onDone: () -> Unit,
    autoScan: Boolean = false,
    onOpenReviewImport: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: TransactionFormViewModel = hiltViewModel(),
) {
    LaunchedEffect(txId, initialBookKind) {
        viewModel.initialize(txId = txId, initialBookKind = initialBookKind)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.extractFromImage(uri, ImageHint.RECEIPT, onOpenReviewImport)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.extractFromImage(uri, ImageHint.UNKNOWN, onOpenReviewImport)
        }
    }

    var triggeredInitialAutoScan by remember(autoScan) { mutableStateOf(false) }
    LaunchedEffect(autoScan, uiState.isLoading) {
        if (autoScan && !uiState.isLoading && !triggeredInitialAutoScan && txId == null) {
            triggeredInitialAutoScan = true
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(dir, "form_receipt_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) {
            onDone()
        }
    }

    TransactionFormContent(
        uiState = uiState,
        onBack = onDone,
        onScanPhoto = {
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(dir, "form_receipt_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        },
        onScanGallery = {
            galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onDismissScanNotice = viewModel::clearScanNotice,
        onSelectType = viewModel::selectType,
        onAmountChange = viewModel::updateAmountInput,
        onQuickAmount = viewModel::addQuickAmount,
        onSelectWallet = viewModel::selectWallet,
        onSelectToWallet = viewModel::selectToWallet,
        onSelectBook = viewModel::selectBook,
        onSelectTransferSubtype = viewModel::selectTransferSubtype,
        onSelectCategory = viewModel::selectCategory,
        onSelectPartner = viewModel::selectPartner,
        onSelectFundingPocket = viewModel::selectFundingPocket,
        onUpdateDate = viewModel::updateOccurredDate,
        onShiftDay = viewModel::shiftOccurredDay,
        onMerchantChange = viewModel::updateMerchant,
        onNoteChange = viewModel::updateNote,
        onAddPurchaseItem = viewModel::addPurchaseItemRow,
        onUpdatePurchaseItem = viewModel::updatePurchaseItem,
        onSetPurchaseItemBookKind = viewModel::setPurchaseItemBookKind,
        onAddSplitDiffToPersonal = viewModel::addSplitDiffToPersonal,
        onRemovePurchaseItem = viewModel::removePurchaseItem,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionFormContent(
    uiState: TransactionFormUiState,
    onBack: () -> Unit,
    onScanPhoto: () -> Unit = {},
    onScanGallery: () -> Unit = {},
    onDismissScanNotice: () -> Unit = {},
    onSelectType: (TxType) -> Unit,
    onAmountChange: (String) -> Unit,
    onQuickAmount: (Long) -> Unit,
    onSelectWallet: (String) -> Unit,
    onSelectToWallet: (String) -> Unit,
    onSelectBook: (String) -> Unit,
    onSelectTransferSubtype: (TransferSubtype) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectPartner: (String?) -> Unit,
    onSelectFundingPocket: (id.kasaku.app.domain.model.FundingPocket) -> Unit = {},
    onUpdateDate: (LocalDate) -> Unit,
    onShiftDay: (Long) -> Unit,
    onMerchantChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onAddPurchaseItem: () -> Unit,
    onUpdatePurchaseItem: (
        id: String,
        nameRaw: String?,
        qtyLabel: String?,
        contentQtyInput: String?,
        contentUnit: String?,
        priceInput: String?,
        materialId: String?,
        updateMaterialId: Boolean,
    ) -> Unit,
    onSetPurchaseItemBookKind: (String, BookKind) -> Unit = { _, _ -> },
    onAddSplitDiffToPersonal: (String) -> Unit = {},
    onRemovePurchaseItem: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val selectedDate = remember(uiState.occurredAtMillis) {
        Instant.ofEpochMilli(uiState.occurredAtMillis)
            .atZone(DefaultLedgerCalculator.JAKARTA_ZONE)
            .toLocalDate()
    }

    val typeOptions = remember(colors, strings) {
        listOf(
            MemphisSwitchOption(TxType.EXPENSE, strings.txExpense, colors.coral),
            MemphisSwitchOption(TxType.INCOME, strings.txIncome, colors.teal),
            MemphisSwitchOption(TxType.TRANSFER, strings.txTransfer, colors.periwinkle),
        )
    }

    val displayAmountError = when (uiState.amountErrorCode) {
        TxAmountError.INVALID_AMOUNT -> strings.txForm.errorInvalidAmount
        TxAmountError.ZERO_AMOUNT -> strings.txForm.errorZeroAmount
        null -> uiState.amountError
    }
    val displayFormError = when (uiState.formErrorCode) {
        TxFormError.SELECT_WALLET -> strings.txForm.errorSelectWallet
        TxFormError.SELECT_DEST_WALLET -> strings.txForm.errorSelectDestWallet
        TxFormError.SAME_WALLET -> strings.txForm.errorSameWallet
        TxFormError.SAME_BOOK_ONLY -> strings.txForm.errorSameBookOnly
        TxFormError.SAVE_FAILED -> strings.txForm.errorSaveFailed
        TxFormError.DELETE_FAILED -> strings.txForm.errorDeleteFailed
        null -> uiState.formError
    }

    val selectedBookKind = remember(uiState.bookId, uiState.books) {
        uiState.books.firstOrNull { it.id == uiState.bookId }?.kind ?: BookKind.PERSONAL
    }
    val visibleCategories = remember(uiState.categories, selectedBookKind) {
        uiState.categories.filter { it.bookKind == selectedBookKind }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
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

            Text(
                text = if (uiState.isEditMode) strings.txForm.editTitle else strings.txForm.addTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (uiState.isEditMode) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.coral)
                        .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = strings.txForm.deleteContentDesc
                        }
                        .clickable { showDeleteConfirm = true },
                    contentAlignment = Alignment.Center,
                ) {
                    MemphisVectorIcon(
                        icon = MemphisIcon.Delete,
                        tint = colors.onMemphisAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Direct OCR / Gemini Scan Bar (New Transactions)
            if (!uiState.isEditMode) {
                item(key = "tx_scan_bar") {
                MemphisCard(
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    accentStripeColor = colors.periwinkle,
                    cornerRadius = 16.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(
                        text = strings.txForm.scanTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MemphisButton(
                            onClick = onScanPhoto,
                            enabled = !uiState.isExtracting && !uiState.isSaving,
                            containerColor = colors.yellow,
                            modifier = Modifier.weight(1f),
                        ) {
                            MemphisVectorIcon(
                                icon = MemphisIcon.Camera,
                                tint = colors.onMemphisAccent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.txForm.scanPhotoCta,
                                maxLines = 1,
                            )
                        }
                        MemphisButton(
                            onClick = onScanGallery,
                            enabled = !uiState.isExtracting && !uiState.isSaving,
                            containerColor = colors.periwinkle,
                            modifier = Modifier.weight(1f),
                        ) {
                            MemphisVectorIcon(
                                icon = MemphisIcon.Spark,
                                tint = colors.onMemphisAccent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.txForm.scanGalleryCta,
                                maxLines = 1,
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = uiState.isExtracting,
                        enter = if (reducedMotion) fadeIn(tween(90)) else expandVertically(tween(200, easing = MemphisMotionSpecs.EmphasizedDecelerate)) + fadeIn(tween(180)),
                        exit = if (reducedMotion) fadeOut(tween(90)) else shrinkVertically(tween(160, easing = MemphisMotionSpecs.EmphasizedAccelerate)) + fadeOut(tween(140)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = colors.ink,
                                strokeWidth = 2.5.dp,
                            )
                            Text(
                                text = strings.txForm.scanningLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.ink,
                            )
                        }
                    }

                    val hasScanNotice = uiState.scanResultProvider != null || uiState.scanError != null || uiState.scanEmptyError
                    AnimatedVisibility(
                        visible = hasScanNotice && !uiState.isExtracting,
                        enter = if (reducedMotion) fadeIn(tween(90)) else expandVertically(tween(200, easing = MemphisMotionSpecs.EmphasizedDecelerate)) + fadeIn(tween(180)),
                        exit = if (reducedMotion) fadeOut(tween(90)) else shrinkVertically(tween(160, easing = MemphisMotionSpecs.EmphasizedAccelerate)) + fadeOut(tween(140)),
                    ) {
                        val isErr = uiState.scanError != null || uiState.scanEmptyError
                        val bannerColor = when {
                            isErr -> colors.coral
                            uiState.scanResultProvider == ExtractionProvider.GEMINI_AI -> colors.teal
                            else -> colors.yellow
                        }
                        val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
                        val bannerText = when {
                            uiState.scanError != null -> uiState.scanError
                            uiState.scanEmptyError -> strings.txForm.scanEmptyError
                            uiState.scanResultProvider == ExtractionProvider.GEMINI_AI -> {
                                val base = if (isId) {
                                    "AI Gemini • ${uiState.scanItemCount} item. Cek kembali sebelum simpan."
                                } else {
                                    "Gemini AI • ${uiState.scanItemCount} item(s). Review before saving."
                                }
                                if (uiState.scanItemCount == 0 && !uiState.scanRawAiSnippet.isNullOrBlank()) {
                                    "$base\nRaw: ${uiState.scanRawAiSnippet}"
                                } else {
                                    base
                                }
                            }
                            !uiState.scanFallbackDetail.isNullOrBlank() -> {
                                val errTag = uiState.scanFallbackError?.name ?: "ERR"
                                if (isId) {
                                    "OCR lokal (Gemini gagal [$errTag]: ${uiState.scanFallbackDetail}). Cek nominal & item!"
                                } else {
                                    "Local OCR (Gemini failed [$errTag]: ${uiState.scanFallbackDetail}). Check amount & items!"
                                }
                            }
                            else -> strings.txForm.scanAppliedOcr
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bannerColor)
                                .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                                .clickable(onClick = onDismissScanNotice)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onMemphisAccent,
                            )
                        }
                    }
                    val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
                    val personalBook = uiState.books.firstOrNull { it.kind == BookKind.PERSONAL }
                    val businessBook = uiState.books.firstOrNull { it.kind == BookKind.BUSINESS }
                    if (uiState.scanResultProvider != null && selectedBookKind == BookKind.PERSONAL && uiState.scanMatchedMaterials.isNotEmpty() && businessBook != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.yellow)
                                .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isId) {
                                    "Ditemukan bahan Usaha (${uiState.scanMatchedMaterials.take(3).joinToString(", ")}). Pindahkan ke Usaha?"
                                } else {
                                    "Business items detected (${uiState.scanMatchedMaterials.take(3).joinToString(", ")}). Switch to Business?"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onMemphisAccent,
                                modifier = Modifier.weight(1f),
                            )
                            MemphisChip(
                                selected = true,
                                onClick = { onSelectBook(businessBook.id) },
                                label = if (isId) "USAHA" else "BUSINESS",
                                selectedColor = colors.teal,
                            )
                        }
                    } else if (uiState.scanResultProvider != null && selectedBookKind == BookKind.BUSINESS && uiState.scanUnmatchedItems.isNotEmpty() && personalBook != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.periwinkle)
                                .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isId) {
                                    "Item baru (${uiState.scanUnmatchedItems.take(2).joinToString(", ")}). Masukkan ke Usaha atau Pribadi?"
                                } else {
                                    "New item (${uiState.scanUnmatchedItems.take(2).joinToString(", ")}). Business or Personal?"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onMemphisAccent,
                                modifier = Modifier.weight(1f),
                            )
                            MemphisChip(
                                selected = true,
                                onClick = { onSelectBook(personalBook.id) },
                                label = if (isId) "PRIBADI" else "PERSONAL",
                                selectedColor = colors.yellow,
                            )
                        }
                    }
                }
                }
            }

            // Type Switch
            item(key = "tx_type_switch") {
                MemphisPillSwitch(
                    selected = uiState.type,
                    options = typeOptions,
                    onSelect = onSelectType,
                )
            }

            // Big Rupiah Amount Card
            item(key = "tx_amount_card") {
                AmountInputCard(
                    amountInput = uiState.amountInput,
                    amountError = displayAmountError,
                    type = uiState.type,
                    onAmountChange = onAmountChange,
                    onQuickAmount = onQuickAmount,
                )
            }

            // Wallet Picker
            item(key = "tx_wallet_picker") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormSectionLabel(
                        title = if (uiState.type == TxType.TRANSFER) strings.txForm.fromWalletLabel else strings.txForm.walletLabel,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        uiState.wallets.forEach { wallet ->
                            MemphisChip(
                                selected = wallet.id == uiState.walletId,
                                onClick = { onSelectWallet(wallet.id) },
                                label = wallet.name,
                                selectedColor = colors.yellow,
                                leadingIcon = {
                                    MemphisVectorIcon(
                                        icon = MemphisIcon.Wallet,
                                        tint = if (wallet.id == uiState.walletId) colors.onMemphisAccent else colors.ink,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // Transfer Destination + Mode OR Target Book Picker (Sequential Shared Axis Y + clipped SizeTransform)
            item(key = "tx_mode_target") {
                AnimatedContent(
                    targetState = uiState.type == TxType.TRANSFER,
                    transitionSpec = {
                        (memphisSharedAxisYEnter(forward = targetState, reducedMotion = reducedMotion) togetherWith
                            memphisSharedAxisYExit(forward = targetState, reducedMotion = reducedMotion))
                            .using(memphisClippedSizeTransform())
                    },
                    label = "txFormModeSwitch",
                ) { isTransfer ->
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (isTransfer) {
                            FormSectionLabel(title = strings.txForm.toWalletLabel)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                uiState.wallets.forEach { wallet ->
                                    val isSameSource = wallet.id == uiState.walletId
                                    MemphisChip(
                                        selected = wallet.id == uiState.toWalletId,
                                        onClick = { onSelectToWallet(wallet.id) },
                                        label = wallet.name,
                                        selectedColor = colors.teal,
                                        enabled = !isSameSource,
                                    )
                                }
                            }

                            FormSectionLabel(title = strings.txForm.transferSubtypeLabel)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TransferSubtype.entries.forEach { subtype ->
                                    val chipColor = when (subtype) {
                                        TransferSubtype.SETOR_BALIK_MODAL -> colors.yellow
                                        TransferSubtype.AMBIL_MODAL -> colors.periwinkle
                                        TransferSubtype.BAGI_UNTUNG -> colors.teal
                                        TransferSubtype.PINDAH_TABUNGAN -> colors.surfaceElevated
                                    }
                                    val subtypeLabel = when (subtype) {
                                        TransferSubtype.SETOR_BALIK_MODAL -> strings.transferSubtypeCapitalIn
                                        TransferSubtype.AMBIL_MODAL -> strings.transferSubtypeCapitalOut
                                        TransferSubtype.BAGI_UNTUNG -> strings.transferSubtypeProfitShare
                                        TransferSubtype.PINDAH_TABUNGAN -> strings.transferSubtypeSameBook
                                    }
                                    MemphisChip(
                                        selected = uiState.transferSubtype == subtype,
                                        onClick = { onSelectTransferSubtype(subtype) },
                                        label = subtypeLabel,
                                        selectedColor = chipColor,
                                        enabled = subtype != TransferSubtype.PINDAH_TABUNGAN || uiState.canTransferSameBook,
                                    )
                                }
                            }
                        } else {
                            FormSectionLabel(title = strings.txForm.forBookLabel)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                uiState.books.forEach { book ->
                                    MemphisChip(
                                        selected = book.id == uiState.bookId,
                                        onClick = { onSelectBook(book.id) },
                                        label = book.name,
                                        selectedColor = if (book.kind == BookKind.BUSINESS) colors.teal else colors.yellow,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Capital-Effect Preview Card
            item(key = "tx_capital_preview") {
                CapitalEffectPreviewCard(
                    preview = uiState.capitalPreview,
                    txType = uiState.type,
                )
            }

            // Funding Pocket Toggle (Business Expense or Capital-In Transfer)
            val showFundingPocketPicker = (
                (uiState.type == TxType.EXPENSE && selectedBookKind == BookKind.BUSINESS) ||
                    (uiState.type == TxType.TRANSFER && uiState.capitalPreview.effect == CapitalEffect.CAPITAL_IN)
                )
            if (showFundingPocketPicker) {
                item(key = "tx_funding_pocket") {
                    val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FormSectionLabel(
                            title = if (isId) "Sumber / Tujuan Dana" else "Funding Pocket",
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MemphisChip(
                                selected = uiState.fundingPocket == id.kasaku.app.domain.model.FundingPocket.OPERATING,
                                onClick = { onSelectFundingPocket(id.kasaku.app.domain.model.FundingPocket.OPERATING) },
                                label = if (isId) "Dana Bahan Baku" else "Operating Funds",
                                selectedColor = colors.teal,
                            )
                            MemphisChip(
                                selected = uiState.fundingPocket == id.kasaku.app.domain.model.FundingPocket.CAPITAL,
                                onClick = { onSelectFundingPocket(id.kasaku.app.domain.model.FundingPocket.CAPITAL) },
                                label = if (isId) "Capital / Peralatan" else "Equipment Capital",
                                selectedColor = colors.yellow,
                            )
                        }
                    }
                }
            }

            // Partner Picker when capitalEffect != NONE
            if (uiState.showPartnerPicker) {
                item(key = "tx_partner_picker") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FormSectionLabel(title = strings.txForm.partnerLabel)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            uiState.partners.forEach { partner ->
                                MemphisChip(
                                    selected = partner.id == uiState.partnerId,
                                    onClick = { onSelectPartner(partner.id) },
                                    label = partner.name,
                                    selectedColor = colors.yellow,
                                )
                            }
                        }
                    }
                }
            }

            // Category Grid (non-transfer)
            if (uiState.type != TxType.TRANSFER) {
                item(key = "tx_category_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FormSectionLabel(title = strings.txForm.categoryLabel)
                        CategorySelectorGrid(
                            categories = visibleCategories,
                            selectedCategoryId = uiState.categoryId,
                            onSelectCategory = onSelectCategory,
                        )
                    }
                }
            }

            // Date Selector
            item(key = "tx_date_picker") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormSectionLabel(title = strings.txForm.dateLabel)
                    DateSelectorRow(
                        date = selectedDate,
                        onPreviousDay = { onShiftDay(-1L) },
                        onNextDay = { onShiftDay(1L) },
                        onOpenPicker = { showDatePicker = true },
                    )
                }
            }

            // Merchant & Note
            item(key = "tx_merchant_note") {
                val textFieldColors = memphisTextFieldColors()
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormSectionLabel(
                        title = if (uiState.type == TxType.TRANSFER) {
                            strings.txForm.transferDetailsLabel
                        } else {
                            strings.txForm.merchantAndNoteLabel
                        },
                    )
                    if (uiState.type != TxType.TRANSFER) {
                        OutlinedTextField(
                            value = uiState.merchant,
                            onValueChange = onMerchantChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text(
                                    if (uiState.type == TxType.INCOME) {
                                        strings.txForm.sourceBuyerLabel
                                    } else {
                                        strings.txForm.storeMerchantLabel
                                    },
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = textFieldColors,
                        )
                    }

                    OutlinedTextField(
                        value = uiState.note,
                        onValueChange = onNoteChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(strings.txForm.noteOptionalLabel) },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = textFieldColors,
                    )
                }
            }

            // Optional PurchaseItem rows for Business Expense or scanned mixed receipts
            if (uiState.showPurchaseItemsSection) {
                item(key = "tx_purchase_items") {
                    PurchaseItemsEditorSection(
                        items = uiState.purchaseItems,
                        materials = uiState.materials,
                        defaultBookKind = selectedBookKind,
                        showBookSplitToggles = !uiState.isEditMode &&
                            uiState.books.any { it.kind == BookKind.BUSINESS } &&
                            uiState.books.any { it.kind == BookKind.PERSONAL },
                        onAddRow = onAddPurchaseItem,
                        onUpdateRow = onUpdatePurchaseItem,
                        onSetRowBookKind = onSetPurchaseItemBookKind,
                        onRemoveRow = onRemovePurchaseItem,
                    )
                }
            }

            if (uiState.isSplitMode) {
                item(key = "tx_split_summary") {
                    val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
                    val splitSum = uiState.splitBusinessTotal + uiState.splitPersonalTotal
                    val hasDiff = uiState.splitDiffFromReceipt != 0L
                    MemphisCard(
                        containerColor = if (hasDiff) colors.yellow else colors.teal,
                        contentColor = colors.onMemphisAccent,
                        cornerRadius = 16.dp,
                        shadowOffset = 3.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Text(
                            text = if (isId) {
                                "Pisah Otomatis Jadi 2 Transaksi"
                            } else {
                                "Auto-Split into 2 Transactions"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.onMemphisAccent,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isId) {
                                "Usaha (${uiState.splitBusinessCount} item): ${Rupiah.format(uiState.splitBusinessTotal)}\n" +
                                    "Pribadi (${uiState.splitPersonalCount} item): ${Rupiah.format(uiState.splitPersonalTotal)}\n" +
                                    "Total 2 transaksi: ${Rupiah.format(splitSum)}"
                            } else {
                                "Business (${uiState.splitBusinessCount} item): ${Rupiah.format(uiState.splitBusinessTotal)}\n" +
                                    "Personal (${uiState.splitPersonalCount} item): ${Rupiah.format(uiState.splitPersonalTotal)}\n" +
                                    "Combined total: ${Rupiah.format(splitSum)}"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.onMemphisAccent,
                        )
                        if (hasDiff) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isId) {
                                    "Selisih vs total struk: ${Rupiah.format(uiState.splitDiffFromReceipt)} (diskon/pajak/pembulatan)."
                                } else {
                                    "Diff vs receipt total: ${Rupiah.format(uiState.splitDiffFromReceipt)} (discount/tax/rounding)."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.onMemphisAccent,
                            )
                            if (uiState.splitDiffFromReceipt > 0L) {
                                Spacer(modifier = Modifier.height(6.dp))
                                MemphisChip(
                                    selected = true,
                                    onClick = {
                                        onAddSplitDiffToPersonal(
                                            if (isId) "Selisih / pembulatan struk" else "Receipt diff / rounding",
                                        )
                                    },
                                    label = if (isId) {
                                        "+ Masukkan Selisih ke Pribadi"
                                    } else {
                                        "+ Add Diff to Personal"
                                    },
                                    selectedColor = colors.periwinkle,
                                )
                            }
                        }
                    }
                }
            }

            if (displayFormError != null) {
                item(key = "tx_form_error") {
                    MemphisCard(
                        containerColor = colors.coral,
                        contentColor = colors.onMemphisAccent,
                        cornerRadius = 14.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Text(
                            text = displayFormError,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onMemphisAccent,
                        )
                    }
                }
            }

            item(key = "tx_bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Sticky Bottom Save Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            MemphisButton(
                onClick = onSave,
                enabled = !uiState.isSaving,
                containerColor = when (uiState.type) {
                    TxType.EXPENSE -> colors.yellow
                    TxType.INCOME -> colors.teal
                    TxType.TRANSFER -> colors.periwinkle
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                MemphisVectorIcon(
                    icon = MemphisIcon.Check,
                    tint = colors.onMemphisAccent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
                Text(
                    text = when {
                        uiState.isSplitMode -> if (isId) {
                            "Simpan 2 Transaksi (Usaha + Pribadi)"
                        } else {
                            "Save 2 Transactions (Biz + Personal)"
                        }
                        uiState.isEditMode -> strings.actionSaveChanges
                        else -> strings.actionSave
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.txForm.deleteConfirmTitle) },
            text = { Text(strings.txForm.deleteConfirmMessage) },
            confirmButton = {
                val destructiveInk = memphisDestructiveInk()
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                ) {
                    Text(strings.actionDelete, color = destructiveInk, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(strings.actionCancel, color = colors.ink)
                }
            },
        )
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(selectedDate) {
            selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedMillis = datePickerState.selectedDateMillis
                        if (pickedMillis != null) {
                            val pickedDate = Instant.ofEpochMilli(pickedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onUpdateDate(pickedDate)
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
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountInputCard(
    amountInput: String,
    amountError: String?,
    type: TxType,
    onAmountChange: (String) -> Unit,
    onQuickAmount: (Long) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    val targetAccentColor = when (type) {
        TxType.EXPENSE -> colors.coral
        TxType.INCOME -> colors.teal
        TxType.TRANSFER -> colors.periwinkle
    }
    val accentColor by animateColorAsState(
        targetValue = targetAccentColor,
        animationSpec = if (reducedMotion) snap() else tween(200),
        label = "amountStripeColor",
    )
    val parsedAmount = remember(amountInput) { Rupiah.parse(amountInput) }
    val amountPop = remember { Animatable(1f) }
    LaunchedEffect(amountInput, reducedMotion) {
        if (!reducedMotion && amountInput.isNotEmpty()) {
            amountPop.snapTo(1f)
            amountPop.animateTo(1.035f, tween(70))
            amountPop.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
        } else {
            amountPop.snapTo(1f)
        }
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = accentColor,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
    ) {
        Text(
            text = strings.txForm.amountLabel,
            style = MaterialTheme.typography.labelLarge,
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = amountPop.value
                    scaleY = amountPop.value
                }
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceElevated)
                .border(
                    width = 2.dp,
                    color = if (amountError != null) colors.coral else colors.border,
                    shape = RoundedCornerShape(14.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Rp",
                style = MemphisTheme.numericTypography.amountCard,
                color = colors.mutedInk,
            )
            BasicTextField(
                value = amountInput,
                onValueChange = onAmountChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MemphisTheme.numericTypography.amountHero.copy(color = colors.ink),
                cursorBrush = SolidColor(colors.ink),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (amountInput.isEmpty()) {
                            Text(
                                text = "0",
                                style = MemphisTheme.numericTypography.amountHero,
                                color = colors.mutedInk.copy(alpha = 0.5f),
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }

        if (parsedAmount != null && parsedAmount > 0L) {
            Spacer(modifier = Modifier.height(4.dp))
            AnimatedRupiahText(
                amount = parsedAmount,
                style = MemphisTheme.numericTypography.amountCaption,
                color = colors.mutedInk,
            )
        }

        if (amountError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.coral)
                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = amountError,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onMemphisAccent,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(10_000L, 50_000L, 100_000L, 500_000L).forEach { delta ->
                MemphisChip(
                    selected = false,
                    onClick = { onQuickAmount(delta) },
                    label = "+${IndonesianFormatters.formatCompactRupiah(delta, strings.language)}",
                    unselectedColor = colors.surfaceElevated,
                )
            }
            if (amountInput.isNotEmpty()) {
                MemphisChip(
                    selected = false,
                    onClick = { onAmountChange("") },
                    label = strings.txForm.reset,
                    unselectedColor = colors.surface,
                )
            }
        }
    }
}

@Composable
private fun CapitalEffectPreviewCard(
    preview: CapitalEffectPreview,
    txType: TxType,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    val (title, description) = when (preview.effect) {
        CapitalEffect.CAPITAL_IN -> if (txType == TxType.EXPENSE) {
            strings.txForm.capitalPreviewInExpenseTitle to strings.txForm.capitalPreviewInExpenseDesc
        } else {
            strings.txForm.capitalPreviewInTransferTitle to strings.txForm.capitalPreviewInTransferDesc
        }
        CapitalEffect.CAPITAL_OUT -> if (txType == TxType.EXPENSE) {
            strings.txForm.capitalPreviewOutExpenseTitle to strings.txForm.capitalPreviewOutExpenseDesc
        } else {
            strings.txForm.capitalPreviewOutTransferTitle to strings.txForm.capitalPreviewOutTransferDesc
        }
        CapitalEffect.PROFIT_SHARE -> {
            strings.txForm.capitalPreviewProfitShareTitle to strings.txForm.capitalPreviewProfitShareDesc
        }
        CapitalEffect.NONE -> {
            val desc = when (txType) {
                TxType.INCOME -> strings.txForm.capitalPreviewNoneIncomeDesc
                TxType.TRANSFER -> strings.txForm.capitalPreviewNoneTransferDesc
                TxType.EXPENSE -> strings.txForm.capitalPreviewNoneExpenseDesc
            }
            strings.txForm.capitalPreviewNoneTitle to desc
        }
    }
    val targetContainerColor = when (preview.badgeColorKey) {
        "yellow" -> colors.yellow
        "teal" -> colors.teal
        "periwinkle" -> colors.periwinkle
        else -> colors.surfaceElevated
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = if (reducedMotion) snap() else tween(200),
        label = "capitalPreviewBg",
    )
    val textColor = if (preview.badgeColorKey == "neutral") colors.ink else colors.onMemphisAccent

    MemphisCard(
        containerColor = containerColor,
        contentColor = textColor,
        cornerRadius = 16.dp,
        shadowOffset = 2.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        AnimatedContent(
            targetState = title to description,
            transitionSpec = {
                (memphisFadeThroughEnter(reducedMotion) togetherWith memphisFadeThroughExit(reducedMotion))
                    .using(memphisClippedSizeTransform())
            },
            label = "capitalPreviewContent",
        ) { (animTitle, animDesc) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MemphisVectorIcon(
                    icon = if (preview.effect == CapitalEffect.NONE) MemphisIcon.Spark else MemphisIcon.Transfer,
                    tint = textColor,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = animTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = textColor,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = animDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySelectorGrid(
    categories: List<Category>,
    selectedCategoryId: String?,
    onSelectCategory: (String?) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    if (categories.isEmpty()) {
        Text(
            text = strings.txForm.noCategories,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedInk,
        )
        return
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        categories.forEach { category ->
            val selected = category.id == selectedCategoryId
            MemphisChip(
                selected = selected,
                onClick = { onSelectCategory(category.id) },
                label = category.name,
                selectedColor = colors.resolveAccent(category.colorKey),
                leadingIcon = {
                    CategoryGlyph(
                        iconKey = category.iconKey,
                        colorKey = category.colorKey,
                        size = 24.dp,
                    )
                },
            )
        }
    }
}

@Composable
private fun DateSelectorRow(
    date: LocalDate,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenPicker: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val formatted = remember(date, strings.language) {
        IndonesianFormatters.formatDate(date, strings.language)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MemphisChip(
            selected = false,
            onClick = onPreviousDay,
            label = strings.txForm.prevDay,
            unselectedColor = colors.surface,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenPicker)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = formatted,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MemphisChip(
            selected = false,
            onClick = onNextDay,
            label = strings.txForm.nextDay,
            unselectedColor = colors.surface,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PurchaseItemsEditorSection(
    items: List<PurchaseItemDraft>,
    materials: List<id.kasaku.app.domain.model.Material>,
    defaultBookKind: BookKind,
    showBookSplitToggles: Boolean,
    onAddRow: () -> Unit,
    onUpdateRow: (
        id: String,
        nameRaw: String?,
        qtyLabel: String?,
        contentQtyInput: String?,
        contentUnit: String?,
        priceInput: String?,
        materialId: String?,
        updateMaterialId: Boolean,
    ) -> Unit,
    onSetRowBookKind: (String, BookKind) -> Unit,
    onRemoveRow: (String) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == id.kasaku.app.data.preferences.AppLanguage.ID
    var materialPickerRowId by remember { mutableStateOf<String?>(null) }
    var materialPickerSearch by remember { mutableStateOf("") }
    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = colors.teal,
        cornerRadius = 18.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.txForm.itemsSectionTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
                Text(
                    text = strings.txForm.itemsSectionSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedInk,
                )
            }
            MemphisChip(
                selected = true,
                onClick = onAddRow,
                label = strings.txForm.addItemChip,
                selectedColor = colors.teal,
            )
        }

        if (items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEachIndexed { index, row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceElevated)
                            .border(1.5.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = strings.txFormItemHeader(index + 1),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.ink,
                            )
                            val destructiveInk = memphisDestructiveInk()
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onRemoveRow(row.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                MemphisVectorIcon(
                                    icon = MemphisIcon.Delete,
                                    tint = destructiveInk,
                                    modifier = Modifier.size(18.dp),
                                    contentDescription = strings.txForm.deleteItemContentDesc,
                                )
                            }
                        }

                        if (showBookSplitToggles) {
                            val rowBookKind = row.assignedBookKind ?: defaultBookKind
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MemphisChip(
                                    selected = rowBookKind == BookKind.BUSINESS,
                                    onClick = { onSetRowBookKind(row.id, BookKind.BUSINESS) },
                                    label = if (isId) "USAHA" else "BUSINESS",
                                    selectedColor = colors.teal,
                                )
                                MemphisChip(
                                    selected = rowBookKind == BookKind.PERSONAL,
                                    onClick = { onSetRowBookKind(row.id, BookKind.PERSONAL) },
                                    label = if (isId) "PRIBADI" else "PERSONAL",
                                    selectedColor = colors.yellow,
                                )
                            }
                        }

                        if (materials.isNotEmpty() && ((row.assignedBookKind ?: defaultBookKind) == BookKind.BUSINESS)) {
                            val linkedMat = row.materialId?.let { mid -> materials.firstOrNull { it.id == mid } }
                            MemphisChip(
                                selected = linkedMat != null,
                                onClick = {
                                    materialPickerSearch = ""
                                    materialPickerRowId = row.id
                                },
                                label = if (linkedMat != null) {
                                    if (isId) "Bahan: ${linkedMat.name} (${linkedMat.baseUnit})" else "Material: ${linkedMat.name} (${linkedMat.baseUnit})"
                                } else {
                                    if (isId) "Tautkan Bahan Stok..." else "Link Stock Material..."
                                },
                                selectedColor = colors.teal,
                                unselectedColor = colors.surface,
                            )
                        }

                        val itemFieldColors = memphisTextFieldColors(containerColor = colors.surface)
                        OutlinedTextField(
                            value = row.nameRaw,
                            onValueChange = {
                                onUpdateRow(row.id, it, null, null, null, null, null, false)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(strings.txForm.itemNameLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = itemFieldColors,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = row.qtyLabel,
                                onValueChange = {
                                    onUpdateRow(row.id, null, it, null, null, null, null, false)
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text(strings.txForm.itemQtyHintLabel) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = itemFieldColors,
                            )
                            OutlinedTextField(
                                value = row.priceInput,
                                onValueChange = {
                                    onUpdateRow(row.id, null, null, null, null, it, null, false)
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text(strings.txForm.itemPriceLabel) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = itemFieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = row.contentQtyInput,
                                onValueChange = {
                                    onUpdateRow(row.id, null, null, it, null, null, null, false)
                                },
                                modifier = Modifier.weight(1f),
                                label = {
                                    Text(
                                        if (row.contentUnit.isNotBlank()) {
                                            strings.txFormItemContentWithUnit(row.contentUnit)
                                        } else {
                                            strings.txForm.itemContentPlaceholder
                                        },
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = itemFieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                            OutlinedTextField(
                                value = row.contentUnit,
                                onValueChange = {
                                    onUpdateRow(row.id, null, null, null, it, null, null, false)
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text(strings.txForm.itemUnitLabel) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = itemFieldColors,
                            )
                        }
                    }
                }
            }
        }
    }

    val activePickerRow = materialPickerRowId?.let { rid -> items.firstOrNull { it.id == rid } }
    if (activePickerRow != null) {
        val filteredMats = remember(materials, materialPickerSearch) {
            val q = materialPickerSearch.trim().lowercase()
            if (q.isEmpty()) materials else materials.filter {
                it.name.lowercase().contains(q) || it.aliases.any { a -> a.lowercase().contains(q) }
            }
        }
        AlertDialog(
            onDismissRequest = { materialPickerRowId = null },
            containerColor = colors.surface,
            title = {
                Text(
                    text = if (isId) "Pilih Bahan Usaha" else "Pick Business Material",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = materialPickerSearch,
                        onValueChange = { materialPickerSearch = it },
                        label = { Text(if (isId) "Cari bahan..." else "Search material...") },
                        singleLine = true,
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MemphisChip(
                        selected = activePickerRow.materialId == null,
                        onClick = {
                            onUpdateRow(activePickerRow.id, null, null, null, null, null, null, true)
                            materialPickerRowId = null
                        },
                        label = if (isId) "Lepas Tautan / Item Baru" else "Unlink / New Item",
                        selectedColor = colors.coral,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        filteredMats.forEach { mat ->
                            MemphisChip(
                                selected = activePickerRow.materialId == mat.id,
                                onClick = {
                                    onUpdateRow(
                                        activePickerRow.id,
                                        null,
                                        null,
                                        null,
                                        mat.baseUnit,
                                        null,
                                        mat.id,
                                        true,
                                    )
                                    materialPickerRowId = null
                                },
                                label = "${mat.name} (${mat.baseUnit})",
                                selectedColor = colors.teal,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { materialPickerRowId = null }) {
                    Text(if (isId) "TUTUP" else "CLOSE", color = colors.ink)
                }
            },
        )
    }
}

@Composable
private fun FormSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
        color = MemphisTheme.colors.ink,
    )
}
