package id.kasaku.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.BuildConfig
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.ThemeMode
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ingest.notification.DraftNotificationHelper
import id.kasaku.app.ingest.notification.NotificationParserRegistry
import id.kasaku.app.sync.KasakuAppsScriptTemplate
import id.kasaku.app.ui.components.CategoryGlyph
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.MemphisAccordionCard
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisMotionSpecs
import id.kasaku.app.ui.components.MemphisProgressBar
import id.kasaku.app.ui.components.MemphisSquiggle
import id.kasaku.app.ui.components.MemphisSwipeActionRow
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme
import id.kasaku.app.update.UpdateDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

private sealed interface PendingSettingsDelete {
    val label: String

    data class BookItem(val book: Book) : PendingSettingsDelete {
        override val label: String get() = book.name
    }

    data class WalletItem(val wallet: Wallet) : PendingSettingsDelete {
        override val label: String get() = wallet.name
    }

    data class PartnerItem(val partner: Partner) : PendingSettingsDelete {
        override val label: String get() = partner.name
    }

    data class CategoryItem(val category: Category) : PendingSettingsDelete {
        override val label: String get() = category.name
    }

    data class VariantItem(val variant: SaleVariant, override val label: String) : PendingSettingsDelete
}

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onOpenOnboarding: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = MemphisTheme.strings

    var showBookDialog by remember { mutableStateOf<Pair<Boolean, Book?>>(false to null) }
    var showWalletDialog by remember { mutableStateOf<Pair<Boolean, Wallet?>>(false to null) }
    var showPartnersDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf<Pair<Boolean, Category?>>(false to null) }
    var showVariantDialog by remember { mutableStateOf<Pair<Boolean, SaleVariant?>>(false to null) }
    var showPresetConfirm by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingSettingsDelete?>(null) }
    var pendingConfirmAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val json = viewModel.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error(strings.settings.errorOpenDestFile)
                }
                viewModel.onExportSuccess()
            } catch (e: Exception) {
                viewModel.reportStatus(
                    text = strings.settingsExportFailed(e.message ?: strings.settings.errorUnknownIo),
                    isError = true,
                )
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error(strings.settings.errorReadFile)
                }
                viewModel.restoreBackupJson(json)
            } catch (e: Exception) {
                viewModel.reportStatus(
                    text = strings.settingsReadJsonFailed(e.message ?: strings.settings.errorUnknownIo),
                    isError = true,
                )
            }
        }
    }

    SettingsScreenContent(
        uiState = uiState,
        onSelectTheme = viewModel::setThemeMode,
        onSelectLanguage = viewModel::setLanguage,
        onSaveGemini = viewModel::saveGeminiSettings,
        onClearGemini = viewModel::clearGeminiKey,
        onTestGemini = viewModel::testGeminiConnection,
        onRefreshGeminiModels = viewModel::refreshGeminiModels,
        onToggleNotifCapture = viewModel::setNotifCaptureEnabled,
        onToggleNotifPackage = viewModel::toggleNotifPackage,
        onSimulateNotifications = {
            viewModel.simulateSampleNotifications { created ->
                created.forEach { DraftNotificationHelper.postDraftPrompt(context, it) }
            }
        },
        onSaveUpdateUrl = viewModel::saveUpdateManifestUrl,
        onCheckForUpdate = viewModel::checkForAppUpdate,
        onDownloadUpdate = viewModel::downloadAppUpdate,
        onInstallApk = { apkFile -> viewModel.installApk(context, apkFile) },
        onSaveSheetsConfig = viewModel::saveSheetsConfig,
        onSyncSheetsNow = viewModel::syncGoogleSheetsNow,
        onImportLegacySheets = viewModel::importLegacySheetsNow,
        onCopyAppsScript = {
            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Kasaku Apps Script", KasakuAppsScriptTemplate.CODE_GS))
            viewModel.reportStatus(strings.sheetsSync.scriptCopiedToast, isError = false)
        },
        onOpenOnboarding = onOpenOnboarding,
        onExportBackup = {
            val today = LocalDate.now(DefaultLedgerCalculator.JAKARTA_ZONE)
            exportLauncher.launch("kasaku-backup-$today.json")
        },
        onRestoreBackup = {
            restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        },
        onRequestPreset = { showPresetConfirm = true },
        onAddBook = { showBookDialog = true to null },
        onEditBook = { showBookDialog = true to it },
        onRequestDeleteBook = { pendingDelete = PendingSettingsDelete.BookItem(it) },
        onAddWallet = { showWalletDialog = true to null },
        onEditWallet = { showWalletDialog = true to it },
        onRequestDeleteWallet = { pendingDelete = PendingSettingsDelete.WalletItem(it) },
        onToggleWalletArchive = { wallet ->
            val isId = strings.language == AppLanguage.ID
            val msg = if (wallet.isArchived) {
                if (isId) "Apakah Anda yakin ingin mengaktifkan kembali \"${wallet.name}\" ini?" else "Are you sure you want to unarchive \"${wallet.name}\"?"
            } else {
                if (isId) "Apakah Anda yakin ingin membuang/mengarsipkan \"${wallet.name}\" ini?" else "Are you sure you want to archive \"${wallet.name}\"?"
            }
            pendingConfirmAction = msg to { viewModel.toggleWalletArchive(wallet) }
        },
        onManagePartners = { showPartnersDialog = true },
        onRequestDeletePartner = { pendingDelete = PendingSettingsDelete.PartnerItem(it) },
        onAddCategory = { showCategoryDialog = true to null },
        onEditCategory = { showCategoryDialog = true to it },
        onRequestDeleteCategory = { pendingDelete = PendingSettingsDelete.CategoryItem(it) },
        onToggleCategoryArchive = { cat ->
            val isId = strings.language == AppLanguage.ID
            val msg = if (cat.isArchived) {
                if (isId) "Apakah Anda yakin ingin mengaktifkan kembali \"${cat.name}\" ini?" else "Are you sure you want to unarchive \"${cat.name}\"?"
            } else {
                if (isId) "Apakah Anda yakin ingin membuang/mengarsipkan \"${cat.name}\" ini?" else "Are you sure you want to archive \"${cat.name}\"?"
            }
            pendingConfirmAction = msg to { viewModel.toggleCategoryArchive(cat) }
        },
        onAddVariant = { showVariantDialog = true to null },
        onEditVariant = { showVariantDialog = true to it },
        onRequestDeleteVariant = { variant, label ->
            pendingDelete = PendingSettingsDelete.VariantItem(variant, label)
        },
        onRestoreDeleted = viewModel::restoreDeletedRecord,
        onRestoreAllMaterials = viewModel::restoreAllDeletedMaterialsAndRecipes,
        onRequestPermanentDelete = { tableName, id, label ->
            val isId = strings.language == AppLanguage.ID
            val msg = if (isId) {
                "Apakah Anda yakin ingin menghapus permanen \"$label\" ini? Data tidak bisa dipulihkan lagi."
            } else {
                "Permanently delete \"$label\"? This cannot be undone."
            }
            pendingConfirmAction = msg to { viewModel.permanentlyDeleteRecord(tableName, id) }
        },
        onRequestPermanentDeleteAll = { count ->
            val isId = strings.language == AppLanguage.ID
            val msg = if (isId) {
                "Apakah Anda yakin ingin menghapus permanen semua $count data yang terhapus? Data tidak bisa dipulihkan lagi."
            } else {
                "Permanently delete all $count deleted items? This cannot be undone."
            }
            pendingConfirmAction = msg to { viewModel.permanentlyDeleteAllDeleted() }
        },
        onRefreshDeleted = viewModel::refreshDeletedRecords,
        onDismissStatus = viewModel::clearStatusMessage,
        modifier = modifier,
    )

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        val dialogColors = MemphisTheme.colors
        val destructiveInk = memphisDestructiveInk()
        val isId = strings.language == AppLanguage.ID
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(strings.settings.confirmDeleteTitle) },
            text = {
                Text(
                    if (isId) {
                        "Apakah Anda yakin ingin membuang \"${deleteTarget.label}\" ini?"
                    } else {
                        "Are you sure you want to remove \"${deleteTarget.label}\"?"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (deleteTarget) {
                            is PendingSettingsDelete.BookItem -> viewModel.deleteBook(deleteTarget.book)
                            is PendingSettingsDelete.WalletItem -> viewModel.deleteWallet(deleteTarget.wallet)
                            is PendingSettingsDelete.PartnerItem -> viewModel.deletePartner(deleteTarget.partner)
                            is PendingSettingsDelete.CategoryItem -> viewModel.deleteCategory(deleteTarget.category)
                            is PendingSettingsDelete.VariantItem -> viewModel.deleteSaleVariant(deleteTarget.variant)
                        }
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = destructiveInk),
                ) {
                    Text(strings.actionDelete, color = destructiveInk, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = dialogColors.ink),
                ) {
                    Text(strings.actionCancel, color = dialogColors.ink)
                }
            },
        )
    }

    pendingConfirmAction?.let { (message, action) ->
        val dialogColors = MemphisTheme.colors
        val destructiveInk = memphisDestructiveInk()
        val isId = strings.language == AppLanguage.ID
        AlertDialog(
            onDismissRequest = { pendingConfirmAction = null },
            title = { Text(if (isId) "Konfirmasi" else "Confirm") },
            text = { Text(message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        action()
                        pendingConfirmAction = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = destructiveInk),
                ) {
                    Text(if (isId) "Ya, Lanjutkan" else "Confirm", color = destructiveInk, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirmAction = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = dialogColors.ink),
                ) {
                    Text(strings.actionCancel, color = dialogColors.ink)
                }
            },
        )
    }

    if (showPresetConfirm) {
        val dialogColors = MemphisTheme.colors
        AlertDialog(
            onDismissRequest = { showPresetConfirm = false },
            title = { Text(strings.settings.presetConfirmTitle) },
            text = { Text(strings.settings.presetConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPresetConfirm = false
                        viewModel.applyDemoBusinessPreset()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = dialogColors.ink),
                ) {
                    Text(strings.settings.presetConfirmAction, color = dialogColors.ink, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPresetConfirm = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = dialogColors.ink),
                ) {
                    Text(strings.actionCancel, color = dialogColors.ink)
                }
            },
        )
    }

    if (showBookDialog.first) {
        BookEditDialog(
            editing = showBookDialog.second,
            onDismiss = { showBookDialog = false to null },
            onSave = { name, kind ->
                viewModel.saveBook(showBookDialog.second?.id, name, kind)
                showBookDialog = false to null
            },
        )
    }

    if (showWalletDialog.first) {
        WalletEditDialog(
            editing = showWalletDialog.second,
            books = uiState.books,
            onDismiss = { showWalletDialog = false to null },
            onSave = { bookId, name, bankLabel, openingBalance, openingDate, isArchived ->
                viewModel.saveWallet(
                    editingId = showWalletDialog.second?.id,
                    bookId = bookId,
                    name = name,
                    bankLabel = bankLabel,
                    openingBalance = openingBalance,
                    openingDate = openingDate,
                    isArchived = isArchived,
                )
                showWalletDialog = false to null
            },
        )
    }

    val bizBookIdForDialogs = uiState.businessBookId
    if (showPartnersDialog && bizBookIdForDialogs != null) {
        val bizPartners = uiState.partners.filter { it.bookId == bizBookIdForDialogs }
        PartnersManagerDialog(
            existingPartners = bizPartners,
            newIdGenerator = viewModel::newDraftId,
            onDismiss = { showPartnersDialog = false },
            onSave = { drafts ->
                val error = viewModel.savePartners(bizBookIdForDialogs, drafts)
                if (error == null) {
                    showPartnersDialog = false
                }
                error
            },
        )
    }

    if (showCategoryDialog.first) {
        CategoryEditDialog(
            editing = showCategoryDialog.second,
            onDismiss = { showCategoryDialog = false to null },
            onSave = { bookKind, name, iconKey, colorKey, isArchived ->
                viewModel.saveCategory(
                    editingId = showCategoryDialog.second?.id,
                    bookKind = bookKind,
                    name = name,
                    iconKey = iconKey,
                    colorKey = colorKey,
                    isArchived = isArchived,
                )
                showCategoryDialog = false to null
            },
        )
    }

    if (showVariantDialog.first && bizBookIdForDialogs != null) {
        SaleVariantEditDialog(
            editing = showVariantDialog.second,
            products = uiState.products.filter { it.bookId == bizBookIdForDialogs },
            onDismiss = { showVariantDialog = false to null },
            onSave = { productName, variantName, price, portionFactor ->
                viewModel.saveSaleVariant(
                    editingId = showVariantDialog.second?.id,
                    bookId = bizBookIdForDialogs,
                    productName = productName,
                    variantName = variantName,
                    price = price,
                    portionFactor = portionFactor,
                )
                showVariantDialog = false to null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreenContent(
    uiState: SettingsUiState,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSaveGemini: (String, String) -> Unit = { _, _ -> },
    onClearGemini: () -> Unit = {},
    onTestGemini: (String, String) -> Unit = { _, _ -> },
    onRefreshGeminiModels: (String) -> Unit = {},
    onToggleNotifCapture: (Boolean) -> Unit = {},
    onToggleNotifPackage: (String) -> Unit = {},
    onSimulateNotifications: () -> Unit = {},
    onSaveUpdateUrl: (String) -> Unit = {},
    onCheckForUpdate: (String?) -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallApk: (File) -> Unit = {},
    onSaveSheetsConfig: (String, String, String) -> Unit = { _, _, _ -> },
    onSyncSheetsNow: (String?, String?) -> Unit = { _, _ -> },
    onImportLegacySheets: (String?, String?, String?) -> Unit = { _, _, _ -> },
    onCopyAppsScript: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onRequestPreset: () -> Unit,
    onAddBook: () -> Unit,
    onEditBook: (Book) -> Unit,
    onRequestDeleteBook: (Book) -> Unit = {},
    onAddWallet: () -> Unit,
    onEditWallet: (Wallet) -> Unit,
    onRequestDeleteWallet: (Wallet) -> Unit = {},
    onToggleWalletArchive: (Wallet) -> Unit = {},
    onManagePartners: () -> Unit,
    onRequestDeletePartner: (Partner) -> Unit = {},
    onAddCategory: () -> Unit,
    onEditCategory: (Category) -> Unit,
    onRequestDeleteCategory: (Category) -> Unit = {},
    onToggleCategoryArchive: (Category) -> Unit = {},
    onAddVariant: () -> Unit,
    onEditVariant: (SaleVariant) -> Unit,
    onRequestDeleteVariant: (SaleVariant, String) -> Unit = { _, _ -> },
    onRestoreDeleted: (String, String) -> Unit = { _, _ -> },
    onRestoreAllMaterials: () -> Unit = {},
    onRequestPermanentDelete: (String, String, String) -> Unit = { _, _, _ -> },
    onRequestPermanentDeleteAll: (Int) -> Unit = {},
    onRefreshDeleted: () -> Unit = {},
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    val booksById = remember(uiState.books) { uiState.books.associateBy { it.id } }
    val productsById = remember(uiState.products) { uiState.products.associateBy { it.id } }
    var expandedSection by remember { mutableStateOf<String?>(null) }
    var displayedStatus by remember { mutableStateOf<SettingsStatusMessage?>(null) }
    LaunchedEffect(uiState.statusMessage) {
        val current = uiState.statusMessage
        if (current != null) {
            displayedStatus = current
            delay(3000L)
            onDismissStatus()
        }
    }
    fun isExpanded(key: String): Boolean = expandedSection == key
    fun toggleSection(key: String) {
        expandedSection = if (expandedSection == key) null else key
    }
    fun togglePairSection(key: String, peerKey: String) {
        expandedSection = if (expandedSection == key) null else key
    }
    val expandSpec = tween<androidx.compose.ui.unit.IntSize>(
        durationMillis = if (reducedMotion) 90 else 280,
        easing = FastOutSlowInEasing,
    )
    val shrinkSpec = tween<androidx.compose.ui.unit.IntSize>(
        durationMillis = if (reducedMotion) 90 else 220,
        easing = FastOutSlowInEasing,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 128.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        item(key = "settings_header") {
            val isId = uiState.language == AppLanguage.ID
            val nextTheme = when (uiState.themeMode) {
                ThemeMode.DARK -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.SYSTEM
                ThemeMode.SYSTEM -> ThemeMode.DARK
            }
            val themeLabel = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> "AUTO"
                ThemeMode.LIGHT -> if (isId) "TERANG" else "LIGHT"
                ThemeMode.DARK -> if (isId) "GELAP" else "DARK"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "KASAKU",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.mutedInk,
                    )
                    Text(
                        text = strings.settings.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.surfaceElevated)
                            .border(1.5.dp, colors.border, RoundedCornerShape(50))
                            .clickable { onSelectTheme(nextTheme) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = themeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.surfaceElevated)
                            .border(1.5.dp, colors.border, RoundedCornerShape(50))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(AppLanguage.ID, AppLanguage.EN).forEach { lang ->
                            val selected = uiState.language == lang
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) colors.teal else colors.surfaceElevated)
                                    .clickable { onSelectLanguage(lang) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = lang.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = if (selected) colors.onMemphisAccent else colors.mutedInk,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 1: Manage (2x2 animated Bento Grid — tapping a tile expands it across the full row and glides its peer down)
        item(key = "settings_section_manage") {
            val isId = uiState.language == AppLanguage.ID
            val bizPartners = uiState.businessBookId?.let { bid ->
                uiState.partners.filter { it.bookId == bid }
            }.orEmpty()
            val bizVariants = uiState.businessBookId?.let { bid ->
                uiState.saleVariants.filter { it.bookId == bid }
            }.orEmpty()
            val row1Expanded = when {
                isExpanded("books") -> 0
                isExpanded("wallets") -> 1
                else -> null
            }
            val row2Expanded = when {
                isExpanded("partners") -> 0
                isExpanded("variants") -> 1
                else -> null
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isId) "Kelola" else "Manage",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
                AnimatedBentoPairRow(
                    expandedIndex = row1Expanded,
                    reducedMotion = reducedMotion,
                    first = {
                        ExpandableBentoTile(
                            title = if (isId) "Buku" else "Books",
                            badge = "${uiState.books.size} ${if (isId) "aktif" else "active"}",
                            icon = MemphisIcon.BookOpen,
                            accentColor = colors.yellow,
                            isExpanded = isExpanded("books"),
                            reducedMotion = reducedMotion,
                            onClick = { togglePairSection("books", "wallets") },
                        ) {
                            InlineCrudDropdownHeader(
                                swipeHint = strings.settings.swipeHintDeleteOnly,
                                addLabel = strings.actionAdd,
                                accentColor = colors.yellow,
                                onAddClick = onAddBook,
                            )
                            uiState.books.sortedByDescending { it.createdAt }.forEach { book ->
                                MemphisSwipeActionRow(
                                    onDelete = { onRequestDeleteBook(book) },
                                    deleteLabel = strings.settings.swipeDeleteLabel,
                                ) {
                                    SettingsItemRow(
                                        title = book.name,
                                        subtitle = if (book.kind == BookKind.BUSINESS) strings.bookBusiness else strings.bookPersonal,
                                        onClick = { onEditBook(book) },
                                    )
                                }
                            }
                        }
                    },
                    second = {
                        ExpandableBentoTile(
                            title = if (isId) "Dompet" else "Wallets",
                            badge = "${uiState.wallets.size} ${if (isId) "akun" else "accounts"}",
                            icon = MemphisIcon.Wallet,
                            accentColor = colors.teal,
                            isExpanded = isExpanded("wallets"),
                            reducedMotion = reducedMotion,
                            onClick = { togglePairSection("wallets", "books") },
                        ) {
                            InlineCrudDropdownHeader(
                                swipeHint = strings.settings.swipeHintDeleteOrArchive,
                                addLabel = strings.actionAdd,
                                accentColor = colors.teal,
                                addEnabled = uiState.books.isNotEmpty(),
                                onAddClick = onAddWallet,
                            )
                            uiState.wallets.sortedByDescending { it.createdAt }.forEach { wallet ->
                                val bookName = booksById[wallet.bookId]?.name ?: strings.bookDefaultName
                                MemphisSwipeActionRow(
                                    onDelete = { onRequestDeleteWallet(wallet) },
                                    deleteLabel = strings.settings.swipeDeleteLabel,
                                    onToggleArchive = { onToggleWalletArchive(wallet) },
                                    archiveLabel = if (wallet.isArchived) {
                                        strings.settings.swipeActivateLabel
                                    } else {
                                        strings.settings.swipeArchiveLabel
                                    },
                                    isArchived = wallet.isArchived,
                                ) {
                                    SettingsItemRow(
                                        title = wallet.name,
                                        subtitle = strings.settingsWalletSubtitle(
                                            bookName = bookName,
                                            openingBalance = Rupiah.format(wallet.openingBalance),
                                            openingDate = IndonesianFormatters.formatDate(wallet.openingDate, strings.language),
                                            isArchived = wallet.isArchived,
                                        ),
                                        onClick = { onEditWallet(wallet) },
                                    )
                                }
                            }
                        }
                    },
                )
                if (uiState.businessBookId != null) {
                    AnimatedBentoPairRow(
                        expandedIndex = row2Expanded,
                        reducedMotion = reducedMotion,
                        first = {
                            ExpandableBentoTile(
                                title = if (isId) "Mitra" else "Partners",
                                badge = "${bizPartners.size} ${if (isId) "mitra" else "partners"}",
                                icon = MemphisIcon.Partners,
                                accentColor = colors.periwinkle,
                                isExpanded = isExpanded("partners"),
                                reducedMotion = reducedMotion,
                                onClick = { togglePairSection("partners", "variants") },
                            ) {
                                InlineCrudDropdownHeader(
                                    swipeHint = strings.settings.swipeHintDeleteOnly,
                                    addLabel = strings.actionManage,
                                    accentColor = colors.yellow,
                                    onAddClick = onManagePartners,
                                )
                                if (bizPartners.isEmpty()) {
                                    Text(
                                        text = strings.settings.noPartnersYet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedInk,
                                    )
                                } else {
                                    bizPartners.forEach { partner ->
                                        MemphisSwipeActionRow(
                                            onDelete = { onRequestDeletePartner(partner) },
                                            deleteLabel = strings.settings.swipeDeleteLabel,
                                        ) {
                                            SettingsItemRow(
                                                title = if (partner.isSelf) {
                                                    "${partner.name} ${strings.settings.partnerSelfSuffix}"
                                                } else {
                                                    partner.name
                                                },
                                                subtitle = strings.settingsPartnerSubtitle(
                                                    percent = partner.shareBps / 100,
                                                    openingCapital = Rupiah.format(partner.openingCapital),
                                                ),
                                                onClick = onManagePartners,
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        second = {
                            ExpandableBentoTile(
                                title = if (isId) "Varian Jual" else "Sales Variants",
                                badge = "${bizVariants.size} ${if (isId) "varian" else "variants"}",
                                icon = MemphisIcon.Tag,
                                accentColor = colors.coral,
                                isExpanded = isExpanded("variants"),
                                reducedMotion = reducedMotion,
                                onClick = { togglePairSection("variants", "partners") },
                            ) {
                                val sortedVariants = bizVariants.sortedByDescending { it.createdAt }
                                InlineCrudDropdownHeader(
                                    swipeHint = strings.settings.swipeHintDeleteOnly,
                                    addLabel = strings.actionAdd,
                                    accentColor = colors.coral,
                                    onAddClick = onAddVariant,
                                )
                                if (sortedVariants.isEmpty()) {
                                    Text(
                                        text = strings.settings.noVariants,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedInk,
                                    )
                                } else {
                                    sortedVariants.forEach { variant ->
                                        val productName = productsById[variant.productId]?.name ?: strings.settings.productFallback
                                        val deleteLabel = "$productName - ${variant.name}"
                                        MemphisSwipeActionRow(
                                            onDelete = { onRequestDeleteVariant(variant, deleteLabel) },
                                            deleteLabel = strings.settings.swipeDeleteLabel,
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 54.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.surfaceElevated)
                                                    .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                                                    .clickable { onEditVariant(variant) }
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Text(
                                                        text = variant.name,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = colors.ink,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(colors.yellow.copy(alpha = 0.22f))
                                                                .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        ) {
                                                            Text(
                                                                text = productName,
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                                color = colors.ink,
                                                            )
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(colors.periwinkle.copy(alpha = 0.22f))
                                                                .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        ) {
                                                            Text(
                                                                text = strings.formatPortionLabel(variant.portionFactor),
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                                color = colors.ink,
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = Rupiah.format(variant.price),
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = colors.ink,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }

        // Full-width Categories card directly below the 2x2 Bento Grid (NO yellow top stripe, matching mockup 1:1!)
        item(key = "settings_categories") {
            MemphisCard(
                containerColor = colors.surface,
                contentColor = colors.ink,
                accentStripeColor = null,
                cornerRadius = 18.dp,
                shadowOffset = 3.dp,
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { toggleSection("categories") },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceElevated)
                            .border(1.5.dp, colors.border, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        MemphisVectorIcon(
                            icon = MemphisIcon.CategoriesShapes,
                            tint = colors.ink,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (uiState.language == AppLanguage.ID) "Kategori" else "Categories",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "${uiState.categories.size} ${if (uiState.language == AppLanguage.ID) "kategori" else "categories"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.mutedInk,
                            )
                        }
                    }
                    MemphisChip(
                        selected = true,
                        onClick = onAddCategory,
                        label = strings.actionAdd,
                        selectedColor = colors.yellow,
                    )
                }
                AnimatedVisibility(
                    visible = isExpanded("categories"),
                    enter = expandVertically(expandSpec) + fadeIn(tween(180)),
                    exit = shrinkVertically(shrinkSpec) + fadeOut(tween(130)),
                ) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = strings.settings.swipeHintDeleteOrArchive,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedInk,
                        )
                        if (uiState.categories.isEmpty()) {
                            Text(
                                text = strings.settings.noCategoriesYet,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedInk,
                            )
                        } else {
                            uiState.categories.sortedByDescending { it.createdAt }.forEach { cat ->
                                val kindLabel = if (cat.bookKind == BookKind.BUSINESS) strings.bookBusiness else strings.bookPersonal
                                val subtitle = if (cat.isArchived) "$kindLabel (${strings.settings.archivedTag})" else kindLabel
                                MemphisSwipeActionRow(
                                    onDelete = { onRequestDeleteCategory(cat) },
                                    deleteLabel = strings.settings.swipeDeleteLabel,
                                    onToggleArchive = { onToggleCategoryArchive(cat) },
                                    archiveLabel = if (cat.isArchived) {
                                        strings.settings.swipeActivateLabel
                                    } else {
                                        strings.settings.swipeArchiveLabel
                                    },
                                    isArchived = cat.isArchived,
                                ) {
                                    SettingsCategoryRow(
                                        category = cat,
                                        subtitle = subtitle,
                                        onClick = { onEditCategory(cat) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Smart Capture (NO top colored stripes, dark neutral icon boxes, NO right chevron when collapsed — matches mockup 1:1!)
        item(key = "settings_section_capture") {
            val isId = uiState.language == AppLanguage.ID
            val captureExpanded = when {
                isExpanded("ai_gemini") -> 0
                isExpanded("notifications") -> 1
                else -> null
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isId) "Tangkap Otomatis" else "Smart Capture",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
                AnimatedBentoPairRow(
                    expandedIndex = captureExpanded,
                    reducedMotion = reducedMotion,
                    first = {
                        ExpandableBentoTile(
                            title = "Gemini AI OCR",
                            badge = if (uiState.hasGeminiApiKey) (if (isId) "Terhubung" else "Connected") else (if (isId) "Terputus" else "Disconnected"),
                            icon = MemphisIcon.ScanFocus,
                            accentColor = if (uiState.hasGeminiApiKey) colors.teal else colors.coral,
                            isExpanded = isExpanded("ai_gemini"),
                            reducedMotion = reducedMotion,
                            showTopStripe = false,
                            coloredIconBox = false,
                            showChevron = false,
                            statusDotColor = if (uiState.hasGeminiApiKey) colors.teal else colors.coral,
                            onClick = { togglePairSection("ai_gemini", "notifications") },
                        ) {
                            GeminiSettingsInlineContent(
                                hasApiKey = uiState.hasGeminiApiKey,
                                currentModel = uiState.geminiModel,
                                availableModels = uiState.availableGeminiModels,
                                isBusy = uiState.isBusy,
                                onSave = onSaveGemini,
                                onClear = onClearGemini,
                                onTest = onTestGemini,
                                onRefreshModels = onRefreshGeminiModels,
                            )
                        }
                    },
                    second = {
                        ExpandableBentoTile(
                            title = if (isId) "Notif Otomatis" else "Auto-Capture Notif",
                            badge = if (uiState.notifCaptureEnabled) "ON" else "Off",
                            icon = MemphisIcon.Bell,
                            accentColor = if (uiState.notifCaptureEnabled) colors.teal else colors.coral,
                            isExpanded = isExpanded("notifications"),
                            reducedMotion = reducedMotion,
                            showTopStripe = false,
                            coloredIconBox = false,
                            showChevron = false,
                            statusPillColor = if (uiState.notifCaptureEnabled) colors.teal else colors.coral,
                            onClick = { togglePairSection("notifications", "ai_gemini") },
                        ) {
                            NotificationSettingsInlineContent(
                                captureEnabled = uiState.notifCaptureEnabled,
                                allowlistPackages = uiState.notifAllowlistPackages,
                                recentLogs = uiState.recentNotificationLogs,
                                isBusy = uiState.isBusy,
                                onToggleCapture = onToggleNotifCapture,
                                onTogglePackage = onToggleNotifPackage,
                                onSimulate = onSimulateNotifications,
                            )
                        }
                    },
                )
            }
        }

        // Section 3: Unified Sync & System Card with INLINE dropdowns right beneath each row!
        item(key = "settings_section_system") {
            val isId = uiState.language == AppLanguage.ID
            val sheetsActive = uiState.sheetsBridgeUrl.isNotBlank()
            val lastSyncText = if (uiState.lastSheetsSyncAtMillis > 0L) {
                IndonesianFormatters.formatShortDateTime(uiState.lastSheetsSyncAtMillis, strings.language)
            } else {
                if (isId) "Belum sinkron" else "Not synced yet"
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isId) "Sinkronisasi & Sistem" else "Sync & System",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    modifier = Modifier.padding(top = 4.dp),
                )
                MemphisCard(
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    cornerRadius = 18.dp,
                    shadowOffset = 3.dp,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (BuildConfig.ENABLE_SHEETS_SYNC) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toggleSection("sheets_sync") }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surfaceElevated)
                                        .border(1.5.dp, colors.border, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MemphisVectorIcon(
                                        icon = MemphisIcon.Spreadsheet,
                                        tint = colors.ink,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Google Sheets Sync",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = "${if (isId) "Terakhir" else "Last sync"} $lastSyncText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.mutedInk,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (sheetsActive) colors.teal else colors.coral)
                                        .border(1.dp, colors.border, RoundedCornerShape(50))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = if (sheetsActive) "ON" else "OFF",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.onMemphisAccent,
                                    )
                                }
                            }
                            AnimatedVisibility(
                                visible = isExpanded("sheets_sync"),
                                enter = expandVertically(expandSpec) + fadeIn(tween(180)),
                                exit = shrinkVertically(shrinkSpec) + fadeOut(tween(130)),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                ) {
                                    SheetsSyncInlineContent(
                                        bridgeUrl = uiState.sheetsBridgeUrl,
                                        bridgeSecret = uiState.sheetsBridgeSecret,
                                        legacySheetUrl = uiState.legacySheetUrl,
                                        isSyncing = uiState.isSyncingSheets,
                                        onSaveConfig = onSaveSheetsConfig,
                                        onCopyScript = onCopyAppsScript,
                                        onSyncNow = onSyncSheetsNow,
                                        onImportLegacy = onImportLegacySheets,
                                        onOpenOnboarding = onOpenOnboarding,
                                    )
                                }
                            }
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.border.copy(alpha = 0.5f)))
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { toggleSection("backup") }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                MemphisVectorIcon(
                                    icon = MemphisIcon.JsonFile,
                                    tint = colors.ink,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settings.backupTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = colors.ink,
                                )
                                Text(
                                    text = if (isId) "Ekspor / impor file JSON lokal" else "Export / import local file",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.mutedInk,
                                )
                            }
                            MemphisVectorIcon(
                                icon = MemphisIcon.ChevronRight,
                                tint = colors.mutedInk,
                                modifier = Modifier.size(16.dp).rotate(if (isExpanded("backup")) 90f else 0f),
                            )
                        }
                        AnimatedVisibility(
                            visible = isExpanded("backup"),
                            enter = expandVertically(expandSpec) + fadeIn(tween(180)),
                            exit = shrinkVertically(shrinkSpec) + fadeOut(tween(130)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            ) {
                                Text(
                                    text = strings.settings.backupSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.mutedInk,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MemphisButton(
                                        onClick = onExportBackup,
                                        enabled = !uiState.isBusy,
                                        containerColor = colors.yellow,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(strings.settings.exportJson, maxLines = 1)
                                    }
                                    MemphisButton(
                                        onClick = onRestoreBackup,
                                        enabled = !uiState.isBusy,
                                        containerColor = colors.teal,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(strings.settings.restoreJson, maxLines = 1)
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.border.copy(alpha = 0.5f)))

                        // Undo / Restore soft-deleted records (inline dropdown!)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onRefreshDeleted()
                                    toggleSection("undo_restore")
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                MemphisVectorIcon(
                                    icon = MemphisIcon.Undo,
                                    tint = colors.ink,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isId) "Pulihkan Data Terhapus" else "Restore Deleted Items",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = colors.ink,
                                )
                                Text(
                                    text = if (uiState.deletedRecords.isEmpty()) {
                                        if (isId) "Tidak ada item terhapus" else "No deleted items"
                                    } else {
                                        "${uiState.deletedRecords.size} ${if (isId) "item bisa dikembalikan" else "items available"}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.mutedInk,
                                )
                            }
                            MemphisVectorIcon(
                                icon = MemphisIcon.ChevronRight,
                                tint = colors.mutedInk,
                                modifier = Modifier.size(16.dp).rotate(if (isExpanded("undo_restore")) 90f else 0f),
                            )
                        }
                        AnimatedVisibility(
                            visible = isExpanded("undo_restore"),
                            enter = expandVertically(expandSpec) + fadeIn(tween(180)),
                            exit = shrinkVertically(shrinkSpec) + fadeOut(tween(130)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MemphisButton(
                                        onClick = onRestoreAllMaterials,
                                        enabled = !uiState.isBusy && uiState.deletedRecords.isNotEmpty(),
                                        containerColor = colors.teal,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = if (isId) "Pulihkan Bahan" else "Restore All",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    MemphisButton(
                                        onClick = { onRequestPermanentDeleteAll(uiState.deletedRecords.size) },
                                        enabled = !uiState.isBusy && uiState.deletedRecords.isNotEmpty(),
                                        containerColor = colors.coral,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = if (isId) "Hapus Permanen" else "Delete All",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                if (uiState.deletedRecords.isEmpty()) {
                                    Text(
                                        text = if (isId) "Tidak ada item yang sedang terhapus." else "No deleted items found.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedInk,
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (isId) "Geser kiri untuk hapus permanen." else "Swipe left to delete permanently.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.mutedInk,
                                        )
                                        uiState.deletedRecords.take(30).forEach { rec ->
                                            MemphisSwipeActionRow(
                                                onDelete = {
                                                    onRequestPermanentDelete(rec.tableName, rec.id, rec.label)
                                                },
                                                deleteLabel = if (isId) "Hapus" else "Delete",
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(colors.surfaceElevated)
                                                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = rec.label,
                                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                        color = colors.ink,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    MemphisChip(
                                                        selected = true,
                                                        onClick = { onRestoreDeleted(rec.tableName, rec.id) },
                                                        label = if (isId) "Pulihkan" else "Restore",
                                                        selectedColor = colors.yellow,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.border.copy(alpha = 0.5f)))

                        // Update App row with bordered version pill & right-aligned Check Update button (inline dropdown!)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { toggleSection("app_update") }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                MemphisVectorIcon(
                                    icon = MemphisIcon.RefreshCycle,
                                    tint = colors.ink,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = strings.settings.updateTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = colors.ink,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.surfaceElevated)
                                        .border(1.dp, colors.border, RoundedCornerShape(50))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.mutedInk,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.yellow)
                                    .border(1.5.dp, colors.border, RoundedCornerShape(50))
                                    .clickable(enabled = !uiState.isBusy) {
                                        onCheckForUpdate(BuildConfig.DEFAULT_UPDATE_URL)
                                        if (!isExpanded("app_update")) toggleSection("app_update")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = strings.settings.updateCheckCta,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = colors.onMemphisAccent,
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = isExpanded("app_update"),
                            enter = expandVertically(expandSpec) + fadeIn(tween(180)),
                            exit = shrinkVertically(shrinkSpec) + fadeOut(tween(130)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            ) {
                                AppUpdateInlineContent(
                                    manifestUrl = uiState.updateManifestUrl,
                                    updateState = uiState.updateState,
                                    availableUpdate = uiState.availableUpdate,
                                    isBusy = uiState.isBusy,
                                    onSaveUrl = onSaveUpdateUrl,
                                    onCheckForUpdate = onCheckForUpdate,
                                    onDownloadUpdate = onDownloadUpdate,
                                    onInstallApk = onInstallApk,
                                )
                            }
                        }

                        if (BuildConfig.ENABLE_DEV_PRESET) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.border.copy(alpha = 0.5f)))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toggleSection("preset") }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surfaceElevated)
                                        .border(1.5.dp, colors.border, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MemphisVectorIcon(
                                        icon = MemphisIcon.Spark,
                                        tint = colors.ink,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.settings.presetTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = "18 Des",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.mutedInk,
                                    )
                                }
                                MemphisVectorIcon(
                                    icon = MemphisIcon.ChevronRight,
                                    tint = colors.mutedInk,
                                    modifier = Modifier.size(16.dp).rotate(if (isExpanded("preset")) 90f else 0f),
                                )
                            }
                            AnimatedVisibility(
                                visible = isExpanded("preset"),
                                enter = expandVertically(expandSpec) + fadeIn(tween(180)),
                                exit = shrinkVertically(shrinkSpec) + fadeOut(tween(130)),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                ) {
                                    Text(
                                        text = strings.settings.presetSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedInk,
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    MemphisButton(
                                        onClick = onRequestPreset,
                                        enabled = !uiState.isBusy,
                                        containerColor = colors.yellow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        MemphisVectorIcon(
                                            icon = MemphisIcon.Spark,
                                            tint = colors.onMemphisAccent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.settings.presetButton)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

        AnimatedVisibility(
            visible = uiState.statusMessage != null,
            enter = if (reducedMotion) {
                fadeIn(tween(90))
            } else {
                slideInVertically(
                    animationSpec = tween(240, easing = MemphisMotionSpecs.EmphasizedDecelerate),
                    initialOffsetY = { -it },
                ) + fadeIn(tween(180))
            },
            exit = if (reducedMotion) {
                fadeOut(tween(90))
            } else {
                slideOutVertically(
                    animationSpec = tween(180, easing = MemphisMotionSpecs.EmphasizedAccelerate),
                    targetOffsetY = { -it },
                ) + fadeOut(tween(140))
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            val statusMsg = uiState.statusMessage ?: displayedStatus
            if (statusMsg != null) {
                MemphisCard(
                    containerColor = if (statusMsg.isError) colors.coral else colors.teal,
                    contentColor = colors.onMemphisAccent,
                    cornerRadius = 16.dp,
                    shadowOffset = 4.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    onClick = onDismissStatus,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MemphisVectorIcon(
                            icon = if (statusMsg.isError) MemphisIcon.Spark else MemphisIcon.Check,
                            tint = colors.onMemphisAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = statusMsg.text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onMemphisAccent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetsSyncInlineContent(
    bridgeUrl: String,
    bridgeSecret: String,
    legacySheetUrl: String,
    isSyncing: Boolean,
    onSaveConfig: (String, String, String) -> Unit,
    onCopyScript: () -> Unit,
    onSyncNow: (String?, String?) -> Unit,
    onImportLegacy: (String?, String?, String?) -> Unit,
    onOpenOnboarding: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val textFieldColors = memphisTextFieldColors()
    var urlDraft by remember(bridgeUrl) { mutableStateOf(bridgeUrl) }
    var secretDraft by remember(bridgeSecret) { mutableStateOf(bridgeSecret) }
    var legacyUrlDraft by remember(legacySheetUrl) { mutableStateOf(legacySheetUrl) }
    var showGuide by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = strings.sheetsSync.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.sheetsSync.privacyNote,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = urlDraft,
            onValueChange = { urlDraft = it },
            label = { Text(strings.sheetsSync.urlLabel) },
            placeholder = { Text(strings.sheetsSync.urlPlaceholder) },
            singleLine = true,
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = secretDraft,
            onValueChange = { secretDraft = it },
            label = { Text(strings.sheetsSync.secretLabel) },
            placeholder = { Text(strings.sheetsSync.secretPlaceholder) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = legacyUrlDraft,
            onValueChange = { legacyUrlDraft = it },
            label = { Text(strings.sheetsSync.legacyUrlLabel) },
            placeholder = { Text(strings.sheetsSync.legacyUrlPlaceholder) },
            singleLine = true,
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisButton(
                onClick = { onSaveConfig(urlDraft, secretDraft, legacyUrlDraft) },
                enabled = !isSyncing,
                containerColor = colors.yellow,
                modifier = Modifier.weight(1f),
            ) {
                Text(strings.sheetsSync.saveConfigCta, maxLines = 1)
            }
            MemphisButton(
                onClick = onCopyScript,
                enabled = !isSyncing,
                containerColor = colors.periwinkle,
                modifier = Modifier.weight(1f),
            ) {
                Text(strings.sheetsSync.copyScriptCta, maxLines = 1)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisButton(
                onClick = { onImportLegacy(urlDraft, secretDraft, legacyUrlDraft) },
                enabled = !isSyncing,
                containerColor = colors.coral,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    if (isSyncing) strings.sheetsSync.importingLegacyLabel else strings.sheetsSync.importLegacyCta,
                    maxLines = 1,
                )
            }
            MemphisButton(
                onClick = { onSyncNow(urlDraft, secretDraft) },
                enabled = !isSyncing,
                containerColor = colors.teal,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    if (isSyncing) strings.sheetsSync.syncingLabel else strings.sheetsSync.syncNowCta,
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisChip(
                selected = showGuide,
                onClick = { showGuide = !showGuide },
                label = strings.sheetsSync.guideTitle,
                selectedColor = colors.yellow,
            )
            MemphisChip(
                selected = false,
                onClick = onOpenOnboarding,
                label = strings.onboarding.reopenFromSettingsCta,
                unselectedColor = colors.surface,
            )
        }
        AnimatedVisibility(visible = showGuide) {
            Text(
                text = strings.sheetsSync.guideSteps,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun AppUpdateInlineContent(
    manifestUrl: String,
    updateState: UpdateDownloadState,
    availableUpdate: id.kasaku.app.update.UpdateManifest?,
    isBusy: Boolean,
    onSaveUrl: (String) -> Unit,
    onCheckForUpdate: (String?) -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallApk: (File) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID
    val fixedApiUrl = BuildConfig.DEFAULT_UPDATE_URL

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (isId) {
                "Versi terpasang: v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE})"
            } else {
                "Installed version: v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE})"
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(10.dp))
        MemphisButton(
            onClick = { onCheckForUpdate(fixedApiUrl) },
            enabled = !isBusy,
            containerColor = colors.yellow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = strings.settings.updateCheckCta,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            )
        }

        if (updateState is UpdateDownloadState.Checking) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = strings.settings.updateChecking,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
            )
        }

        if (availableUpdate != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated)
                    .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${strings.settings.updateAvailablePrefix} v${availableUpdate.versionName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
                if (availableUpdate.changelog.isNotBlank()) {
                    Text(
                        text = availableUpdate.changelog.take(260),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                    )
                }
                when (updateState) {
                    is UpdateDownloadState.Downloading -> {
                        Text(
                            text = "${strings.settings.updateDownloadingPrefix} (${updateState.progressPercent}%)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        MemphisProgressBar(
                            progress = updateState.progressPercent / 100f,
                            fillColor = colors.teal,
                            height = 14.dp,
                        )
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        MemphisButton(
                            onClick = { onInstallApk(updateState.apkFile) },
                            containerColor = colors.teal,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = strings.settings.updateInstallCta,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            )
                        }
                    }
                    is UpdateDownloadState.PermissionRequired -> {
                        Text(
                            text = strings.settings.updatePermissionNeeded,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = memphisDestructiveInk(),
                        )
                        MemphisButton(
                            onClick = onDownloadUpdate,
                            enabled = !isBusy,
                            containerColor = colors.yellow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(strings.settings.updateInstallCta)
                        }
                    }
                    else -> {
                        MemphisButton(
                            onClick = onDownloadUpdate,
                            enabled = !isBusy,
                            containerColor = colors.teal,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = strings.settings.updateDownloadCta,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeminiSettingsInlineContent(
    hasApiKey: Boolean,
    currentModel: String,
    availableModels: List<String>,
    isBusy: Boolean,
    onSave: (String, String) -> Unit,
    onClear: () -> Unit,
    onTest: (String, String) -> Unit,
    onRefreshModels: (String) -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val textFieldColors = memphisTextFieldColors()
    var keyDraft by remember { mutableStateOf("") }
    var modelDraft by remember(currentModel) { mutableStateOf(currentModel) }

    LaunchedEffect(currentModel) {
        modelDraft = currentModel
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = strings.capture.aiSettingsSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            label = { Text(strings.capture.aiApiKeyLabel) },
            placeholder = { Text(strings.capture.aiApiKeyPlaceholder) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = modelDraft,
            onValueChange = { modelDraft = it },
            label = { Text(strings.capture.aiModelLabel) },
            singleLine = true,
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val chips = availableModels.ifEmpty { id.kasaku.app.ingest.ai.GeminiExtractionService.PRESET_MODELS }.take(6)
            chips.forEach { preset ->
                MemphisChip(
                    selected = modelDraft.trim().equals(preset, ignoreCase = true),
                    onClick = { modelDraft = preset },
                    label = preset,
                    selectedColor = colors.yellow,
                    unselectedColor = colors.surface,
                )
            }
            if (hasApiKey || keyDraft.isNotBlank()) {
                MemphisChip(
                    selected = false,
                    onClick = { onRefreshModels(keyDraft) },
                    label = if (strings.language == AppLanguage.ID) "Cek Model Aktif" else "Fetch Models",
                    unselectedColor = colors.periwinkle,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisButton(
                onClick = {
                    onSave(keyDraft, modelDraft)
                    keyDraft = ""
                },
                enabled = !isBusy,
                containerColor = colors.teal,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = strings.capture.aiSaveKey,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            }
            MemphisButton(
                onClick = { onTest(keyDraft, modelDraft) },
                enabled = !isBusy && (hasApiKey || keyDraft.isNotBlank()),
                containerColor = colors.yellow,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = strings.capture.aiTestConnection,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            }
        }
        if (hasApiKey) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onClear,
                enabled = !isBusy,
                colors = ButtonDefaults.textButtonColors(contentColor = memphisDestructiveInk()),
            ) {
                Text(
                    text = strings.capture.aiClearKey,
                    color = memphisDestructiveInk(),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = strings.capture.aiPrivacyNote,
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationSettingsInlineContent(
    captureEnabled: Boolean,
    allowlistPackages: Set<String>,
    recentLogs: List<NotificationLogEntity>,
    isBusy: Boolean,
    onToggleCapture: (Boolean) -> Unit,
    onTogglePackage: (String) -> Unit,
    onSimulate: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings

    var listenerEnabled by remember {
        mutableStateOf(
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
        )
    }
    var postPermissionGranted by remember {
        mutableStateOf(DraftNotificationHelper.hasPostPermission(context))
    }
    var showGuide by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }

    val postPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        postPermissionGranted = granted || DraftNotificationHelper.hasPostPermission(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        listenerEnabled = NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)
        postPermissionGranted = DraftNotificationHelper.hasPostPermission(context)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.capture.notifSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (listenerEnabled) colors.teal else colors.coral)
                    .border(1.dp, colors.border, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (listenerEnabled) strings.capture.notifPermissionOn else strings.capture.notifPermissionOff,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.onMemphisAccent,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        MemphisButton(
            onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            },
            containerColor = colors.yellow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = strings.capture.notifOpenListenerSettings,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Spacer(modifier = Modifier.height(8.dp))
            if (postPermissionGranted) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.teal)
                        .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = strings.capture.notifPostPermissionGranted,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.onMemphisAccent,
                    )
                }
            } else {
                MemphisButton(
                    onClick = {
                        postPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    containerColor = colors.coral,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = strings.capture.notifRequestPostPermission,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated)
                .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                .clickable { showGuide = !showGuide }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = strings.capture.notifRestrictedGuideTitle,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            MemphisVectorIcon(
                icon = MemphisIcon.ArrowRight,
                tint = colors.ink,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(if (showGuide) 90f else 0f),
            )
        }
        AnimatedVisibility(visible = showGuide) {
            Text(
                text = strings.capture.notifRestrictedGuideSteps,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, start = 4.dp, end = 4.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        MemphisChip(
            selected = captureEnabled,
            onClick = { onToggleCapture(!captureEnabled) },
            label = strings.capture.notifEnableSwitch,
            selectedColor = colors.yellow,
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = strings.capture.notifAllowlistTitle,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NotificationParserRegistry.supportedPackages.forEach { (pkg, label) ->
                MemphisChip(
                    selected = pkg in allowlistPackages,
                    onClick = { onTogglePackage(pkg) },
                    label = label,
                    selectedColor = colors.teal,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        MemphisButton(
            onClick = onSimulate,
            enabled = !isBusy,
            containerColor = colors.teal,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = strings.capture.notifSimulateCta,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated)
                .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                .clickable { showLogs = !showLogs }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${strings.capture.notifLogsTitle} (${recentLogs.size})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            MemphisVectorIcon(
                icon = MemphisIcon.ArrowRight,
                tint = colors.ink,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(if (showLogs) 90f else 0f),
            )
        }
        AnimatedVisibility(visible = showLogs) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (recentLogs.isEmpty()) {
                    Text(
                        text = strings.capture.notifLogsEmpty,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                    )
                } else {
                    recentLogs.take(20).forEach { log ->
                        val isParsed = log.parsedTxId != null
                        val statusLabel = if (isParsed) "DRAFT" else (log.ignoredReason ?: "SKIPPED")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${log.title.ifBlank { log.packageName }}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (log.text.isNotBlank()) {
                                    Text(
                                        text = log.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedInk,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isParsed) colors.teal else colors.yellow)
                                    .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = colors.onMemphisAccent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Midrange-friendly animated Bento pair layout (60fps on Galaxy A36).
 * When either tile is tapped (`expandedIndex = 0 or 1`), the active tile smoothly grows from half
 * width to full width across its peer's space while the peer glides underneath it.
 */
@Composable
private fun AnimatedBentoPairRow(
    expandedIndex: Int?,
    reducedMotion: Boolean,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    var lastExpanded by remember { mutableStateOf(0) }
    LaunchedEffect(expandedIndex) {
        if (expandedIndex != null) {
            lastExpanded = expandedIndex
        }
    }
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expandedIndex != null) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 90 else 280,
            easing = FastOutSlowInEasing,
        ),
        label = "bento_pair_takeover",
    )

    Layout(
        content = {
            first()
            second()
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val fullW = constraints.maxWidth
        val gapPx = 10.dp.roundToPx()
        val halfW = ((fullW - gapPx) / 2).coerceAtLeast(1)
        val t = progress
        val activeIdx = expandedIndex ?: lastExpanded
        val inactiveIdx = 1 - activeIdx

        fun lerpPx(a: Int, b: Int, frac: Float): Int = (a + (b - a) * frac).toInt()

        val activeW = lerpPx(halfW, fullW, t)
        val inactiveW = lerpPx(halfW, fullW, t)

        val activePlaceable = measurables[activeIdx].measure(Constraints.fixedWidth(activeW))
        val inactivePlaceable = measurables[inactiveIdx].measure(Constraints.fixedWidth(inactiveW))

        val collapsedH = maxOf(activePlaceable.height, inactivePlaceable.height)
        val expandedH = activePlaceable.height + gapPx + inactivePlaceable.height
        val totalH = lerpPx(collapsedH, expandedH, t)

        val activeStartX = if (activeIdx == 0) 0 else halfW + gapPx
        val inactiveStartX = if (inactiveIdx == 0) 0 else halfW + gapPx

        val activeX = lerpPx(activeStartX, 0, t)
        val inactiveX = lerpPx(inactiveStartX, 0, t)
        val inactiveY = lerpPx(0, activePlaceable.height + gapPx, t)

        layout(fullW, totalH) {
            inactivePlaceable.placeRelative(x = inactiveX, y = inactiveY, zIndex = 0f)
            activePlaceable.placeRelative(x = activeX, y = 0, zIndex = 1f)
        }
    }
}

@Composable
private fun ExpandableBentoTile(
    title: String,
    badge: String,
    icon: MemphisIcon,
    accentColor: androidx.compose.ui.graphics.Color,
    isExpanded: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showTopStripe: Boolean = true,
    coloredIconBox: Boolean = true,
    showChevron: Boolean = true,
    statusDotColor: androidx.compose.ui.graphics.Color? = null,
    statusPillColor: androidx.compose.ui.graphics.Color? = null,
    dropdownContent: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = MemphisTheme.colors
    val iconBoxBg = if (coloredIconBox) accentColor else colors.surfaceElevated
    val iconTint = if (coloredIconBox) colors.onMemphisAccent else colors.ink
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(
                width = if (isExpanded) 2.dp else 1.5.dp,
                color = if (isExpanded) accentColor else colors.border,
                shape = RoundedCornerShape(16.dp),
            ),
    ) {
        if (showTopStripe) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(accentColor),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBoxBg)
                    .border(1.5.dp, colors.border, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                MemphisVectorIcon(
                    icon = icon,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    statusPillColor != null -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(statusPillColor)
                                .border(1.dp, colors.border, RoundedCornerShape(50))
                                .padding(horizontal = 9.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.onMemphisAccent,
                                maxLines = 1,
                            )
                        }
                    }
                    statusDotColor != null -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor),
                            )
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = statusDotColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.mutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (showChevron || isExpanded) {
                MemphisVectorIcon(
                    icon = MemphisIcon.ChevronRight,
                    tint = colors.mutedInk,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(if (isExpanded) 90f else 0f),
                )
            }
        }
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(
                tween(if (reducedMotion) 90 else 280, easing = FastOutSlowInEasing),
            ) + fadeIn(tween(180)),
            exit = shrinkVertically(
                tween(if (reducedMotion) 90 else 220, easing = FastOutSlowInEasing),
            ) + fadeOut(tween(130)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.border.copy(alpha = 0.45f)),
                )
                dropdownContent()
            }
        }
    }
}

@Composable
private fun InlineCrudDropdownHeader(
    swipeHint: String,
    addLabel: String,
    accentColor: androidx.compose.ui.graphics.Color,
    onAddClick: () -> Unit,
    addEnabled: Boolean = true,
) {
    val colors = MemphisTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = swipeHint,
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        MemphisChip(
            selected = true,
            enabled = addEnabled,
            onClick = onAddClick,
            label = addLabel,
            selectedColor = accentColor,
        )
    }
}

@Composable
private fun SettingsItemRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        MemphisVectorIcon(
            icon = MemphisIcon.ChevronRight,
            tint = colors.mutedInk,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SettingsCategoryRow(
    category: Category,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = MemphisTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CategoryGlyph(
            iconKey = category.iconKey,
            colorKey = category.colorKey,
            size = 34.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
            )
        }
        MemphisVectorIcon(
            icon = MemphisIcon.ChevronRight,
            tint = colors.mutedInk,
            modifier = Modifier.size(16.dp),
        )
    }
}
