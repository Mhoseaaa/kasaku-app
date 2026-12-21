package id.kasaku.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.BuildConfig
import id.kasaku.app.data.backup.BackupError
import id.kasaku.app.data.backup.BackupResult
import id.kasaku.app.data.backup.BackupService
import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.preferences.ThemeMode
import id.kasaku.app.data.preferences.ThemePreferenceStore
import id.kasaku.app.data.repository.DeletedRecordSummary
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ingest.ai.ExtractionService
import id.kasaku.app.ingest.ai.GeminiConnectionTestResult
import id.kasaku.app.ingest.ai.GeminiKeyStore
import id.kasaku.app.ingest.notification.NotificationDraftProcessor
import id.kasaku.app.ui.i18n.KasakuStrings
import id.kasaku.app.ui.i18n.stringsFor
import id.kasaku.app.sync.LegacyImportResult
import id.kasaku.app.sync.SheetsSyncManager
import id.kasaku.app.sync.SheetsSyncResult
import id.kasaku.app.update.AppUpdateManager
import id.kasaku.app.update.UpdateCheckResult
import id.kasaku.app.update.UpdateDownloadState
import id.kasaku.app.update.UpdateManifest
import id.kasaku.app.update.UpdateManifestParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

data class SettingsStatusMessage(
    val text: String,
    val isError: Boolean,
)

data class PartnerDraft(
    val id: String,
    val name: String,
    val sharePercentText: String,
    val isSelf: Boolean,
    val openingCapital: Long,
    val createdAt: Long,
    val isDeleted: Boolean = false,
)

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ID,
    val hasGeminiApiKey: Boolean = false,
    val geminiModel: String = AppPreferenceStore.DEFAULT_GEMINI_MODEL,
    val availableGeminiModels: List<String> = emptyList(),
    val notifCaptureEnabled: Boolean = true,
    val notifAllowlistPackages: Set<String> = AppPreferenceStore.DEFAULT_NOTIF_PACKAGES,
    val recentNotificationLogs: List<NotificationLogEntity> = emptyList(),
    val updateManifestUrl: String = "",
    val updateState: UpdateDownloadState = UpdateDownloadState.Idle,
    val availableUpdate: UpdateManifest? = null,
    val sheetsBridgeUrl: String = "",
    val sheetsBridgeSecret: String = "",
    val legacySheetUrl: String = "",
    val lastSheetsSyncAtMillis: Long = 0L,
    val isSyncingSheets: Boolean = false,
    val books: List<Book> = emptyList(),
    val wallets: List<Wallet> = emptyList(),
    val partners: List<Partner> = emptyList(),
    val categories: List<Category> = emptyList(),
    val products: List<Product> = emptyList(),
    val saleVariants: List<SaleVariant> = emptyList(),
    val deletedRecords: List<DeletedRecordSummary> = emptyList(),
    val businessBookId: String? = null,
    val statusMessage: SettingsStatusMessage? = null,
    val isBusy: Boolean = false,
    val isLoading: Boolean = true,
)

private class ThemeOnlyAppPreferenceAdapter(
    private val delegate: ThemePreferenceStore,
) : AppPreferenceStore {
    override val themeMode: Flow<ThemeMode> = delegate.themeMode
    override suspend fun setThemeMode(mode: ThemeMode) = delegate.setThemeMode(mode)

    private val _language = MutableStateFlow(AppLanguage.ID)
    override val language: Flow<AppLanguage> = _language
    override suspend fun setLanguage(language: AppLanguage) {
        _language.value = language
    }

    private val _geminiModel = MutableStateFlow(AppPreferenceStore.DEFAULT_GEMINI_MODEL)
    override val geminiModel: Flow<String> = _geminiModel
    override suspend fun setGeminiModel(model: String) {
        _geminiModel.value = model
    }

    private val _notifEnabled = MutableStateFlow(true)
    override val notifCaptureEnabled: Flow<Boolean> = _notifEnabled
    override suspend fun setNotifCaptureEnabled(enabled: Boolean) {
        _notifEnabled.value = enabled
    }

    private val _notifPackages = MutableStateFlow(AppPreferenceStore.DEFAULT_NOTIF_PACKAGES)
    override val notifAllowlistPackages: Flow<Set<String>> = _notifPackages
    override suspend fun setNotifAllowlistPackages(packages: Set<String>) {
        _notifPackages.value = packages
    }

    private val _updateManifestUrl = MutableStateFlow("")
    override val updateManifestUrl: Flow<String> = _updateManifestUrl
    override suspend fun setUpdateManifestUrl(url: String) {
        _updateManifestUrl.value = url
    }

    private val _sheetsBridgeUrl = MutableStateFlow("")
    override val sheetsBridgeUrl: Flow<String> = _sheetsBridgeUrl
    override suspend fun setSheetsBridgeUrl(url: String) {
        _sheetsBridgeUrl.value = url
    }

    private val _sheetsBridgeSecret = MutableStateFlow("")
    override val sheetsBridgeSecret: Flow<String> = _sheetsBridgeSecret
    override suspend fun setSheetsBridgeSecret(secret: String) {
        _sheetsBridgeSecret.value = secret
    }

    private val _legacySheetUrl = MutableStateFlow("")
    override val legacySheetUrl: Flow<String> = _legacySheetUrl
    override suspend fun setLegacySheetUrl(url: String) {
        _legacySheetUrl.value = url
    }

    private val _lastSheetsSyncAt = MutableStateFlow(0L)
    override val lastSheetsSyncAtMillis: Flow<Long> = _lastSheetsSyncAt
    override suspend fun setLastSheetsSyncAtMillis(millis: Long) {
        _lastSheetsSyncAt.value = millis
    }

    private val _hasCompletedOnboarding = MutableStateFlow(true)
    override val hasCompletedOnboarding: Flow<Boolean> = _hasCompletedOnboarding
    override suspend fun setHasCompletedOnboarding(completed: Boolean) {
        _hasCompletedOnboarding.value = completed
    }

    private val _hppVariantOrder = MutableStateFlow<List<String>>(emptyList())
    override val hppVariantOrder: Flow<List<String>> = _hppVariantOrder
    override suspend fun setHppVariantOrder(order: List<String>) {
        _hppVariantOrder.value = order
    }
}

@HiltViewModel
class SettingsViewModel(
    private val repository: KasakuRepository,
    private val appPreferenceStore: AppPreferenceStore,
    private val backupService: BackupService? = null,
    private val clock: Clock,
    private val idGenerator: () -> String,
    private val geminiKeyStore: GeminiKeyStore? = null,
    private val extractionService: ExtractionService? = null,
    private val notificationDraftProcessor: NotificationDraftProcessor? = null,
    private val appUpdateManager: AppUpdateManager? = null,
    private val sheetsSyncManager: SheetsSyncManager? = null,
) : ViewModel() {

    constructor(
        repository: KasakuRepository,
        themePreferenceStore: ThemePreferenceStore,
        backupService: BackupService,
        clock: Clock,
        idGenerator: () -> String,
    ) : this(
        repository = repository,
        appPreferenceStore = (themePreferenceStore as? AppPreferenceStore)
            ?: ThemeOnlyAppPreferenceAdapter(themePreferenceStore),
        backupService = backupService,
        clock = clock,
        idGenerator = idGenerator,
    )

    @Inject
    constructor(
        repository: KasakuRepository,
        appPreferenceStore: AppPreferenceStore,
        backupService: BackupService,
        geminiKeyStore: GeminiKeyStore,
        extractionService: ExtractionService,
        notificationDraftProcessor: NotificationDraftProcessor,
        appUpdateManager: AppUpdateManager,
        sheetsSyncManager: SheetsSyncManager,
    ) : this(
        repository = repository,
        appPreferenceStore = appPreferenceStore,
        backupService = backupService,
        clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE),
        idGenerator = { UUID.randomUUID().toString() },
        geminiKeyStore = geminiKeyStore,
        extractionService = extractionService,
        notificationDraftProcessor = notificationDraftProcessor,
        appUpdateManager = appUpdateManager,
        sheetsSyncManager = sheetsSyncManager,
    )

    private val statusMessage = MutableStateFlow<SettingsStatusMessage?>(null)
    private val isBusy = MutableStateFlow(false)
    private val updateState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    private val availableUpdate = MutableStateFlow<UpdateManifest?>(null)
    private val isSyncingSheets = MutableStateFlow(false)
    private val deletedRecordsFlow = MutableStateFlow<List<DeletedRecordSummary>>(emptyList())

    init {
        refreshDeletedRecords()
    }
    private val availableGeminiModelsFlow = MutableStateFlow<List<String>>(emptyList())

    private data class LedgerRefBundle(
        val books: List<Book>,
        val wallets: List<Wallet>,
        val partners: List<Partner>,
        val categories: List<Category>,
        val products: List<Product>,
        val variants: List<SaleVariant>,
    )

    private data class PrefBundle(
        val themeMode: ThemeMode,
        val language: AppLanguage,
        val hasGeminiKey: Boolean,
        val geminiModel: String,
        val availableGeminiModels: List<String>,
        val updateManifestUrl: String,
    )

    private data class NotifBundle(
        val captureEnabled: Boolean,
        val allowlistPackages: Set<String>,
        val recentLogs: List<NotificationLogEntity>,
    )

    private data class UpdateBundle(
        val state: UpdateDownloadState,
        val manifest: UpdateManifest?,
        val sheetsUrl: String,
        val sheetsSecret: String,
        val legacySheetUrl: String,
        val lastSheetsSyncAt: Long,
        val isSyncingSheets: Boolean,
    )

    private val prefBundleFlow = combine(
        appPreferenceStore.themeMode,
        appPreferenceStore.language,
        geminiKeyStore?.hasApiKey ?: flowOf(false),
        combine(appPreferenceStore.geminiModel, availableGeminiModelsFlow) { m, list -> m to list },
        appPreferenceStore.updateManifestUrl,
    ) { themeMode, language, hasKey, (model, modelList), updateUrl ->
        PrefBundle(themeMode, language, hasKey, model, modelList, updateUrl)
    }

    private val notifBundleFlow = combine(
        appPreferenceStore.notifCaptureEnabled,
        appPreferenceStore.notifAllowlistPackages,
        repository.observeRecentNotificationLogs(limit = 50),
    ) { enabled, allowlist, logs ->
        NotifBundle(enabled, allowlist, logs)
    }

    private val statusBusyFlow = combine(statusMessage, isBusy, deletedRecordsFlow) { status, busy, deleted ->
        Triple(status, busy, deleted)
    }

    private val updateBundleFlow = combine(
        updateState,
        availableUpdate,
        appPreferenceStore.sheetsBridgeUrl,
        combine(appPreferenceStore.sheetsBridgeSecret, appPreferenceStore.legacySheetUrl) { sec, leg -> sec to leg },
        combine(appPreferenceStore.lastSheetsSyncAtMillis, isSyncingSheets) { t, s -> t to s },
    ) { state, manifest, sUrl, (sSecret, legUrl), (lastSync, syncing) ->
        UpdateBundle(state, manifest, sUrl, sSecret, legUrl, lastSync, syncing)
    }

    private val ledgerRefFlow = combine(
        repository.observeBooks(),
        repository.observeWallets(),
        repository.observePartners(),
        repository.observeCategories(),
        repository.observeProducts(),
        repository.observeSaleVariants(),
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        LedgerRefBundle(
            books = arr[0] as List<Book>,
            wallets = arr[1] as List<Wallet>,
            partners = arr[2] as List<Partner>,
            categories = arr[3] as List<Category>,
            products = arr[4] as List<Product>,
            variants = arr[5] as List<SaleVariant>,
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        prefBundleFlow,
        notifBundleFlow,
        ledgerRefFlow,
        statusBusyFlow,
        updateBundleFlow,
    ) { prefs, notif, bundle, (status, busy, deleted), update ->
        val activeBooks = bundle.books.filter { it.deletedAt == null }
        val businessBook = activeBooks.firstOrNull { it.kind == BookKind.BUSINESS }
        SettingsUiState(
            themeMode = prefs.themeMode,
            language = prefs.language,
            hasGeminiApiKey = prefs.hasGeminiKey,
            geminiModel = prefs.geminiModel,
            availableGeminiModels = prefs.availableGeminiModels,
            notifCaptureEnabled = notif.captureEnabled,
            notifAllowlistPackages = notif.allowlistPackages,
            recentNotificationLogs = notif.recentLogs,
            updateManifestUrl = prefs.updateManifestUrl,
            updateState = update.state,
            availableUpdate = update.manifest,
            sheetsBridgeUrl = update.sheetsUrl,
            sheetsBridgeSecret = update.sheetsSecret,
            legacySheetUrl = update.legacySheetUrl,
            lastSheetsSyncAtMillis = update.lastSheetsSyncAt,
            isSyncingSheets = update.isSyncingSheets,
            books = activeBooks,
            wallets = bundle.wallets.filter { it.deletedAt == null },
            partners = bundle.partners.filter { it.deletedAt == null },
            categories = bundle.categories.filter { it.deletedAt == null },
            products = bundle.products.filter { it.deletedAt == null },
            saleVariants = bundle.variants.filter { it.deletedAt == null },
            deletedRecords = deleted,
            businessBookId = businessBook?.id,
            statusMessage = status,
            isBusy = busy,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SettingsUiState(),
    )

    init {
        checkForAppUpdate(BuildConfig.DEFAULT_UPDATE_URL, silent = true)
    }

    private fun currentStrings(): KasakuStrings = stringsFor(uiState.value.language)

    fun setThemeMode(mode: ThemeMode) {
        val strings = currentStrings()
        launchRepositoryAction(strings.settings.errorSaveTheme) {
            appPreferenceStore.setThemeMode(mode)
        }
    }

    fun setLanguage(language: AppLanguage) {
        val strings = currentStrings()
        launchRepositoryAction(strings.settings.errorSaveLanguage) {
            appPreferenceStore.setLanguage(language)
        }
    }

    fun saveSheetsConfig(url: String, secret: String, legacyUrl: String = "") {
        val strings = currentStrings()
        val cleanUrl = url.trim()
        if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            reportStatus(strings.settings.updateErrorInvalidUrl, isError = true)
            return
        }
        viewModelScope.launch {
            runCatching {
                appPreferenceStore.setSheetsBridgeUrl(cleanUrl)
                appPreferenceStore.setSheetsBridgeSecret(secret.trim())
                appPreferenceStore.setLegacySheetUrl(legacyUrl.trim())
            }.onSuccess {
                reportStatus(strings.sheetsSync.configSavedToast, isError = false)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                reportStatus(e.message ?: strings.settings.errorUnknown, isError = true)
            }
        }
    }

    fun syncGoogleSheetsNow(urlOverride: String? = null, secretOverride: String? = null) {
        val manager = sheetsSyncManager ?: return
        viewModelScope.launch {
            isSyncingSheets.value = true
            try {
                if (urlOverride != null) appPreferenceStore.setSheetsBridgeUrl(urlOverride.trim())
                if (secretOverride != null) appPreferenceStore.setSheetsBridgeSecret(secretOverride.trim())
                when (val result = manager.syncBusinessBook()) {
                    is SheetsSyncResult.Success -> {
                        val msg = if (uiState.value.language == AppLanguage.ID) {
                            "Sinkron selesai: kirim ${result.pushedCount}, tarik ${result.pulledCount}, konflik ${result.conflictCount}."
                        } else {
                            "Sync done: pushed ${result.pushedCount}, pulled ${result.pulledCount}, conflicts ${result.conflictCount}."
                        }
                        reportStatus(msg, isError = false)
                    }
                    is SheetsSyncResult.Error -> {
                        reportStatus(result.message, isError = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(e.message ?: "Sync failed", isError = true)
            } finally {
                isSyncingSheets.value = false
            }
        }
    }

    fun importLegacySheetsNow(
        urlOverride: String? = null,
        secretOverride: String? = null,
        legacyUrlOverride: String? = null,
    ) {
        val manager = sheetsSyncManager ?: return
        viewModelScope.launch {
            isSyncingSheets.value = true
            try {
                if (urlOverride != null) appPreferenceStore.setSheetsBridgeUrl(urlOverride.trim())
                if (secretOverride != null) appPreferenceStore.setSheetsBridgeSecret(secretOverride.trim())
                if (legacyUrlOverride != null) appPreferenceStore.setLegacySheetUrl(legacyUrlOverride.trim())
                when (val result = manager.importFromLegacySheet()) {
                    is LegacyImportResult.Success -> {
                        val total = result.materialsImported + result.purchasesImported + result.ordersImported + result.recipesImported
                        val msg = if (total == 0) {
                            val tabs = result.availableTabs.joinToString(", ").ifBlank { "-" }
                            val note = result.diagnosticNote.ifBlank { "" }
                            "Data 0 terbaca. Tab ditemukan: [$tabs]. $note Pastikan Web App sudah di-redeploy versi terbaru & Link Spreadsheet Lama benar."
                        } else if (uiState.value.language == AppLanguage.ID) {
                            "Migrasi selesai: ${result.materialsImported} bahan, ${result.purchasesImported} belanja, ${result.ordersImported} pesanan, ${result.recipesImported} resep."
                        } else {
                            "Migration done: ${result.materialsImported} materials, ${result.purchasesImported} purchases, ${result.ordersImported} orders, ${result.recipesImported} recipes."
                        }
                        reportStatus(msg, isError = total == 0)
                    }
                    is LegacyImportResult.Error -> {
                        reportStatus(result.message, isError = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(e.message ?: "Import failed", isError = true)
            } finally {
                isSyncingSheets.value = false
            }
        }
    }

    fun saveGeminiSettings(apiKeyInput: String, modelInput: String) {
        val strings = currentStrings()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val cleanModel = modelInput.trim().ifEmpty { AppPreferenceStore.DEFAULT_GEMINI_MODEL }
                appPreferenceStore.setGeminiModel(cleanModel)
                val cleanKey = apiKeyInput.trim()
                if (cleanKey.isNotEmpty()) {
                    geminiKeyStore?.setApiKey(cleanKey)
                }
                reportStatus(strings.capture.aiKeySaved, isError = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(e.message ?: strings.settings.errorUnknown, isError = true)
            } finally {
                isBusy.value = false
            }
        }
    }

    fun clearGeminiKey() {
        val strings = currentStrings()
        viewModelScope.launch {
            isBusy.value = true
            try {
                geminiKeyStore?.clearApiKey()
                reportStatus(strings.capture.aiKeyCleared, isError = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(e.message ?: strings.settings.errorUnknown, isError = true)
            } finally {
                isBusy.value = false
            }
        }
    }

    fun testGeminiConnection(apiKeyInput: String, modelInput: String) {
        val service = extractionService ?: return
        val strings = currentStrings()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val keyToUse = apiKeyInput.trim().ifEmpty { geminiKeyStore?.getApiKey().orEmpty() }
                val modelToUse = modelInput.trim().ifEmpty { uiState.value.geminiModel }
                when (val res = service.testConnection(keyToUse, modelToUse)) {
                    is GeminiConnectionTestResult.Success -> {
                        reportStatus("${strings.capture.aiTestSuccessPrefix} ${res.model}", isError = false)
                    }
                    is GeminiConnectionTestResult.Failure -> {
                        if (res.detail.startsWith("HTTP 404")) {
                            service.listAvailableModels(keyToUse).onSuccess { live ->
                                if (live.isNotEmpty()) availableGeminiModelsFlow.value = live
                            }
                        }
                        reportStatus("${strings.capture.aiTestFailedPrefix} ${res.detail}", isError = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus("${strings.capture.aiTestFailedPrefix} ${e.message ?: strings.settings.errorUnknown}", isError = true)
            } finally {
                isBusy.value = false
            }
        }
    }

    fun refreshGeminiModels(apiKeyInput: String) {
        val service = extractionService ?: return
        viewModelScope.launch {
            isBusy.value = true
            try {
                val keyToUse = apiKeyInput.trim().ifEmpty { geminiKeyStore?.getApiKey().orEmpty() }
                service.listAvailableModels(keyToUse)
                    .onSuccess { live ->
                        availableGeminiModelsFlow.value = live
                        val msg = if (live.isEmpty()) {
                            if (uiState.value.language == AppLanguage.ID) {
                                "Tidak ada model Gemini aktif ditemukan untuk API key ini."
                            } else {
                                "No active Gemini models found for this API key."
                            }
                        } else if (uiState.value.language == AppLanguage.ID) {
                            "Ditemukan ${live.size} model aktif. Pilih chip di bawah lalu Simpan Kunci."
                        } else {
                            "Found ${live.size} active models. Tap a chip below then Save Key."
                        }
                        reportStatus(msg, isError = live.isEmpty())
                    }
                    .onFailure { err ->
                        reportStatus(err.message ?: "Failed to list models", isError = true)
                    }
            } catch (e: CancellationException) {
                throw e
            } finally {
                isBusy.value = false
            }
        }
    }

    fun setNotifCaptureEnabled(enabled: Boolean) {
        val strings = currentStrings()
        launchRepositoryAction(strings.settings.errorUnknown) {
            appPreferenceStore.setNotifCaptureEnabled(enabled)
        }
    }

    fun toggleNotifPackage(packageName: String) {
        val strings = currentStrings()
        val current = uiState.value.notifAllowlistPackages
        val updated = if (packageName in current) current - packageName else current + packageName
        launchRepositoryAction(strings.settings.errorUnknown) {
            appPreferenceStore.setNotifAllowlistPackages(updated)
        }
    }

    fun simulateSampleNotifications(onCreated: (List<Transaction>) -> Unit = {}) {
        val processor = notificationDraftProcessor ?: return
        val strings = currentStrings()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val created = processor.simulateSampleNotifications()
                onCreated(created)
                reportStatus(strings.capture.notifSimulateSuccess, isError = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(e.message ?: strings.settings.errorUnknown, isError = true)
            } finally {
                isBusy.value = false
            }
        }
    }

    private inline fun launchRepositoryAction(
        fallbackErrorMessage: String,
        crossinline block: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(
                    text = e.message ?: fallbackErrorMessage,
                    isError = true,
                )
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun reportStatus(text: String, isError: Boolean) {
        statusMessage.value = SettingsStatusMessage(text = text, isError = isError)
    }

    suspend fun exportBackupJson(): String = backupService?.exportToJson().orEmpty()

    fun onExportSuccess() {
        val state = uiState.value
        val strings = currentStrings()
        reportStatus(
            text = strings.settingsExportSuccess(state.books.size, state.wallets.size),
            isError = false,
        )
    }

    fun restoreBackupJson(json: String) {
        val service = backupService ?: return
        val strings = currentStrings()
        viewModelScope.launch {
            isBusy.value = true
            try {
                when (val result = service.restoreFromJson(json)) {
                    is BackupResult.Success -> {
                        val c = result.counts
                        reportStatus(
                            text = strings.settingsRestoreSuccess(
                                books = c.books,
                                wallets = c.wallets,
                                transactions = c.transactions,
                                orders = c.orders,
                            ),
                            isError = false,
                        )
                    }
                    is BackupResult.Failure -> {
                        val prefix = when (result.code) {
                            BackupError.INVALID_JSON -> strings.settings.errorInvalidJson
                            BackupError.UNSUPPORTED_VERSION -> strings.settings.errorUnsupportedVersion
                            BackupError.INVALID_DATA -> strings.settings.errorInvalidBackupData
                            BackupError.IO_ERROR -> strings.settings.errorRestoreBackup
                        }
                        reportStatus(
                            text = "$prefix: ${result.message}",
                            isError = true,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(
                    text = strings.settingsRestoreReadFailed(
                        e.message ?: strings.settings.errorUnknown,
                    ),
                    isError = true,
                )
            } finally {
                isBusy.value = false
            }
        }
    }

    fun refreshDeletedRecords() {
        viewModelScope.launch {
            runCatching { repository.getDeletedRecords() }
                .onSuccess { deletedRecordsFlow.value = it }
        }
    }

    fun restoreDeletedRecord(tableName: String, id: String) {
        viewModelScope.launch {
            runCatching {
                repository.restoreDeletedRecord(tableName, id)
                deletedRecordsFlow.value = repository.getDeletedRecords()
            }.onSuccess {
                val msg = if (uiState.value.language == AppLanguage.ID) {
                    "Data berhasil dipulihkan."
                } else {
                    "Record restored."
                }
                reportStatus(msg, isError = false)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                reportStatus(e.message ?: "Restore failed", isError = true)
            }
        }
    }

    fun restoreAllDeletedMaterialsAndRecipes() {
        viewModelScope.launch {
            runCatching {
                val restored = repository.restoreAllDeletedMaterialsAndRecipes()
                deletedRecordsFlow.value = repository.getDeletedRecords()
                restored
            }.onSuccess { count ->
                val msg = if (uiState.value.language == AppLanguage.ID) {
                    "$count data bahan/resep HPP dipulihkan."
                } else {
                    "Restored $count material/recipe records."
                }
                reportStatus(msg, isError = false)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                reportStatus(e.message ?: "Restore failed", isError = true)
            }
        }
    }

    fun permanentlyDeleteRecord(tableName: String, id: String) {
        viewModelScope.launch {
            runCatching {
                repository.permanentlyDeleteRecord(tableName, id)
                deletedRecordsFlow.value = repository.getDeletedRecords()
            }.onSuccess {
                val msg = if (uiState.value.language == AppLanguage.ID) {
                    "Data dihapus permanen."
                } else {
                    "Item permanently deleted."
                }
                reportStatus(msg, isError = false)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                reportStatus(e.message ?: "Delete failed", isError = true)
            }
        }
    }

    fun permanentlyDeleteAllDeleted() {
        viewModelScope.launch {
            runCatching {
                val deleted = repository.permanentlyDeleteAllDeleted()
                deletedRecordsFlow.value = repository.getDeletedRecords()
                deleted
            }.onSuccess { count ->
                val msg = if (uiState.value.language == AppLanguage.ID) {
                    "$count data dihapus permanen."
                } else {
                    "Permanently deleted $count items."
                }
                reportStatus(msg, isError = false)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                reportStatus(e.message ?: "Delete failed", isError = true)
            }
        }
    }

    fun applyDemoBusinessPreset() {
        val strings = currentStrings()
        viewModelScope.launch {
            isBusy.value = true
            try {
                repository.applyDemoBusinessPreset()
                reportStatus(
                    text = strings.settings.presetSuccess,
                    isError = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportStatus(
                    text = e.message ?: strings.settings.errorPresetFailed,
                    isError = true,
                )
            } finally {
                isBusy.value = false
            }
        }
    }

    fun saveBook(
        editingId: String?,
        name: String,
        kind: BookKind,
    ) {
        val strings = currentStrings()
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            reportStatus(strings.settings.errorBookEmpty, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorSaveBook) {
            val now = clock.millis()
            val existing = editingId?.let { repository.getBookById(it) }
            val bookId = existing?.id ?: idGenerator()
            val isNewBusiness = existing == null && kind == BookKind.BUSINESS

            repository.upsertBook(
                Book(
                    id = bookId,
                    name = cleanName,
                    kind = kind,
                    syncSheetId = existing?.syncSheetId,
                    hppPricePolicy = existing?.hppPricePolicy ?: id.kasaku.app.domain.model.HppPricePolicy.LATEST,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                ),
            )
            if (isNewBusiness && uiState.value.categories.none { it.bookKind == BookKind.BUSINESS }) {
                SeedData.defaultBusinessCategories(now).forEach { category ->
                    repository.upsertCategory(category)
                }
            }
            reportStatus(strings.settingsBookSaved(cleanName), isError = false)
        }
    }

    fun saveWallet(
        editingId: String?,
        bookId: String,
        name: String,
        bankLabel: String,
        openingBalance: Long,
        openingDate: LocalDate,
        isArchived: Boolean = false,
    ) {
        val strings = currentStrings()
        val cleanName = name.trim()
        if (cleanName.isEmpty() || bookId.isBlank()) {
            reportStatus(strings.settings.errorWalletRequired, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorSaveWallet) {
            val now = clock.millis()
            val existing = editingId?.let { repository.getWalletById(it) }
            repository.upsertWallet(
                Wallet(
                    id = existing?.id ?: idGenerator(),
                    bookId = bookId,
                    name = cleanName,
                    bankLabel = bankLabel.trim().ifEmpty { cleanName },
                    accountMask = existing?.accountMask.orEmpty(),
                    openingBalance = openingBalance,
                    openingDate = openingDate,
                    isArchived = isArchived,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                ),
            )
            reportStatus(strings.settingsWalletSaved(cleanName), isError = false)
        }
    }

    /**
     * Validates that active partners for [bookId] sum to exactly 10,000 bps (100%)
     * before persisting creates, updates, and soft-deletes.
     */
    fun savePartners(
        bookId: String,
        drafts: List<PartnerDraft>,
    ): String? {
        val strings = currentStrings()
        val activeDrafts = drafts.filter { !it.isDeleted }
        if (activeDrafts.any { it.name.trim().isEmpty() }) {
            return strings.settings.errorPartnerNameRequired
        }
        val parsedBps = activeDrafts.map { draft ->
            val pct = draft.sharePercentText.trim().toIntOrNull()
                ?: return strings.settingsPartnerShareNotInt(draft.name)
            if (pct < 0 || pct > 100) {
                return strings.settings.errorPartnerShareRange
            }
            pct * 100
        }
        val totalBps = parsedBps.sum()
        if (activeDrafts.isNotEmpty() && totalBps != 10_000) {
            return strings.settingsPartnerTotalMismatch(totalBps / 100)
        }

        launchRepositoryAction(strings.settings.errorSavePartners) {
            val now = clock.millis()
            drafts.forEach { draft ->
                val cleanName = draft.name.trim()
                if (draft.isDeleted) {
                    if (draft.createdAt > 0L) {
                        repository.upsertPartner(
                            Partner(
                                id = draft.id,
                                bookId = bookId,
                                name = cleanName.ifEmpty { "Mitra" },
                                shareBps = 0,
                                isSelf = draft.isSelf,
                                openingCapital = draft.openingCapital,
                                createdAt = draft.createdAt,
                                updatedAt = now,
                                deletedAt = now,
                            ),
                        )
                    }
                } else {
                    val bps = (draft.sharePercentText.trim().toIntOrNull() ?: 0) * 100
                    repository.upsertPartner(
                        Partner(
                            id = draft.id.ifBlank { idGenerator() },
                            bookId = bookId,
                            name = cleanName,
                            shareBps = bps,
                            isSelf = draft.isSelf,
                            openingCapital = draft.openingCapital,
                            createdAt = if (draft.createdAt > 0L) draft.createdAt else now,
                            updatedAt = now,
                        ),
                    )
                }
            }
            reportStatus(strings.settings.partnersSaved, isError = false)
        }
        return null
    }

    fun saveCategory(
        editingId: String?,
        bookKind: BookKind,
        name: String,
        iconKey: String,
        colorKey: String,
        isArchived: Boolean = false,
    ) {
        val strings = currentStrings()
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            reportStatus(strings.settings.dialogCategoryNameRequired, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorSaveCategory) {
            val now = clock.millis()
            val existing = uiState.value.categories.firstOrNull { it.id == editingId }
            val nextOrder = existing?.sortOrder
                ?: ((uiState.value.categories.maxOfOrNull { it.sortOrder } ?: 0) + 1)
            repository.upsertCategory(
                Category(
                    id = existing?.id ?: idGenerator(),
                    bookKind = bookKind,
                    name = cleanName,
                    iconKey = iconKey,
                    colorKey = colorKey,
                    sortOrder = nextOrder,
                    isArchived = isArchived,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                ),
            )
            reportStatus(strings.settingsCategorySaved(cleanName), isError = false)
        }
    }

    fun saveSaleVariant(
        editingId: String?,
        bookId: String,
        productName: String,
        variantName: String,
        price: Long,
        portionFactor: Double,
    ) {
        val strings = currentStrings()
        val cleanProduct = productName.trim()
        val cleanVariant = variantName.trim()
        if (cleanProduct.isEmpty()) {
            reportStatus(strings.settings.dialogProductNameRequired, isError = true)
            return
        }
        if (cleanVariant.isEmpty()) {
            reportStatus(strings.settings.dialogVariantNameRequired, isError = true)
            return
        }
        if (price <= 0L) {
            reportStatus(strings.settings.dialogVariantPriceInvalid, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorSaveVariant) {
            val now = clock.millis()
            val existingVariant = uiState.value.saleVariants.firstOrNull { it.id == editingId }
            val existingProduct = uiState.value.products.firstOrNull {
                it.bookId == bookId && it.name.equals(cleanProduct, ignoreCase = true)
            }
            val productId = existingProduct?.id ?: idGenerator()
            if (existingProduct == null) {
                repository.upsertProduct(
                    Product(
                        id = productId,
                        bookId = bookId,
                        name = cleanProduct,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
            repository.upsertSaleVariant(
                SaleVariant(
                    id = existingVariant?.id ?: idGenerator(),
                    bookId = bookId,
                    productId = productId,
                    name = cleanVariant,
                    price = price,
                    portionFactor = portionFactor.coerceAtLeast(0.1),
                    createdAt = existingVariant?.createdAt ?: now,
                    updatedAt = now,
                ),
            )
            reportStatus(strings.settingsVariantSaved(cleanProduct, cleanVariant), isError = false)
        }
    }

    fun newDraftId(): String = idGenerator()

    fun saveUpdateManifestUrl(rawUrl: String) {
        val strings = currentStrings()
        val clean = rawUrl.trim()
        if (clean.isNotEmpty() && !UpdateManifestParser.isSafeUpdateUrl(clean)) {
            reportStatus(strings.settings.updateErrorInvalidUrl, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorUnknown) {
            appPreferenceStore.setUpdateManifestUrl(clean)
            reportStatus(strings.settings.updateUrlSaved, isError = false)
        }
    }

    fun checkForAppUpdate(urlOverride: String? = null, silent: Boolean = false) {
        val manager = appUpdateManager ?: return
        val strings = currentStrings()
        val targetUrl = (urlOverride ?: uiState.value.updateManifestUrl).trim()
        if (!UpdateManifestParser.isSafeUpdateUrl(targetUrl)) {
            if (!silent) {
                updateState.value = UpdateDownloadState.Error(strings.settings.updateErrorInvalidUrl)
                reportStatus(strings.settings.updateErrorInvalidUrl, isError = true)
            }
            return
        }

        viewModelScope.launch {
            if (!silent) isBusy.value = true
            updateState.value = UpdateDownloadState.Checking
            try {
                if (targetUrl != uiState.value.updateManifestUrl) {
                    appPreferenceStore.setUpdateManifestUrl(targetUrl)
                }
                val ghToken = appPreferenceStore.githubUpdateToken.first()
                when (
                    val res = manager.checkForUpdate(
                        manifestUrl = targetUrl,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        currentVersionName = BuildConfig.VERSION_NAME,
                        authToken = ghToken,
                    )
                ) {
                    is UpdateCheckResult.Available -> {
                        availableUpdate.value = res.manifest
                        updateState.value = UpdateDownloadState.Available(res.manifest)
                        if (!silent) {
                            reportStatus("${strings.settings.updateAvailablePrefix} v${res.manifest.versionName}", isError = false)
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        availableUpdate.value = null
                        updateState.value = UpdateDownloadState.UpToDate
                        if (!silent) {
                            reportStatus(strings.settings.updateUpToDate, isError = false)
                        }
                    }
                    is UpdateCheckResult.Error -> {
                        updateState.value = UpdateDownloadState.Error(res.detail)
                        if (!silent) {
                            reportStatus("${strings.settings.updateErrorCheckFailed} ${res.detail}", isError = true)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: strings.settings.errorUnknown
                updateState.value = UpdateDownloadState.Error(msg)
                if (!silent) {
                    reportStatus("${strings.settings.updateErrorCheckFailed} $msg", isError = true)
                }
            } finally {
                if (!silent) isBusy.value = false
            }
        }
    }

    fun downloadAppUpdate() {
        val manager = appUpdateManager ?: return
        val manifest = availableUpdate.value ?: return
        val strings = currentStrings()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val ghToken = appPreferenceStore.githubUpdateToken.first()
                manager.downloadApk(
                    apkUrl = manifest.apkUrl,
                    expectedSha256 = manifest.sha256,
                    authToken = ghToken,
                    apiAssetUrl = manifest.apiAssetUrl,
                ).collect { state ->
                    updateState.value = state
                    if (state is UpdateDownloadState.Error) {
                        reportStatus("${strings.settings.updateErrorDownloadFailed} ${state.detail}", isError = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: strings.settings.errorUnknown
                updateState.value = UpdateDownloadState.Error(msg)
                reportStatus("${strings.settings.updateErrorDownloadFailed} $msg", isError = true)
            } finally {
                isBusy.value = false
            }
        }
    }

    fun installApk(context: android.content.Context, apkFile: File): Boolean {
        val manager = appUpdateManager ?: return false
        val launched = manager.launchApkInstaller(context, apkFile)
        if (!launched) {
            markUpdatePermissionNeeded()
        }
        return launched
    }

    fun markUpdatePermissionNeeded() {
        val strings = currentStrings()
        updateState.value = UpdateDownloadState.PermissionRequired
        reportStatus(strings.settings.updatePermissionNeeded, isError = false)
    }

    fun deleteBook(book: Book) {
        val strings = currentStrings()
        if (uiState.value.books.size <= 1) {
            reportStatus(strings.settings.errorCannotDeleteLastBook, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorSaveBook) {
            val now = clock.millis()
            repository.upsertBook(book.copy(deletedAt = now, updatedAt = now))
            reportStatus(strings.settings.bookDeleted, isError = false)
        }
    }

    fun deleteWallet(wallet: Wallet) {
        val strings = currentStrings()
        val activeWallets = uiState.value.wallets.filter { !it.isArchived }
        if (!wallet.isArchived && activeWallets.size <= 1) {
            reportStatus(strings.settings.errorCannotDeleteLastWallet, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorSaveWallet) {
            val now = clock.millis()
            repository.upsertWallet(wallet.copy(deletedAt = now, updatedAt = now))
            reportStatus(strings.settings.walletDeleted, isError = false)
        }
    }

    fun toggleWalletArchive(wallet: Wallet) {
        val strings = currentStrings()
        val otherActiveCount = uiState.value.wallets.count { !it.isArchived && it.id != wallet.id }
        if (!wallet.isArchived && otherActiveCount == 0) {
            reportStatus(strings.settings.errorCannotArchiveLastWallet, isError = true)
            return
        }
        launchRepositoryAction(strings.settings.errorSaveWallet) {
            val now = clock.millis()
            val nextArchived = !wallet.isArchived
            repository.upsertWallet(wallet.copy(isArchived = nextArchived, updatedAt = now))
            reportStatus(
                text = if (nextArchived) strings.settings.walletArchived else strings.settings.walletActivated,
                isError = false,
            )
        }
    }

    fun deletePartner(partner: Partner) {
        val strings = currentStrings()
        launchRepositoryAction(strings.settings.errorSavePartners) {
            val now = clock.millis()
            repository.upsertPartner(partner.copy(deletedAt = now, updatedAt = now))
            val remaining = uiState.value.partners.filter { it.bookId == partner.bookId && it.id != partner.id }
            if (remaining.size == 1 && remaining.first().shareBps != 10_000) {
                repository.upsertPartner(
                    remaining.first().copy(shareBps = 10_000, updatedAt = now),
                )
            }
            reportStatus(strings.settings.partnerDeleted, isError = false)
        }
    }

    fun deleteCategory(category: Category) {
        val strings = currentStrings()
        launchRepositoryAction(strings.settings.errorSaveCategory) {
            val now = clock.millis()
            repository.upsertCategory(category.copy(deletedAt = now, updatedAt = now))
            reportStatus(strings.settings.categoryDeleted, isError = false)
        }
    }

    fun toggleCategoryArchive(category: Category) {
        val strings = currentStrings()
        launchRepositoryAction(strings.settings.errorSaveCategory) {
            val now = clock.millis()
            val nextArchived = !category.isArchived
            repository.upsertCategory(category.copy(isArchived = nextArchived, updatedAt = now))
            reportStatus(
                text = if (nextArchived) strings.settings.categoryArchived else strings.settings.categoryActivated,
                isError = false,
            )
        }
    }

    fun deleteSaleVariant(variant: SaleVariant) {
        val strings = currentStrings()
        launchRepositoryAction(strings.settings.errorSaveVariant) {
            val now = clock.millis()
            repository.upsertSaleVariant(variant.copy(deletedAt = now, updatedAt = now))
            reportStatus(strings.settings.variantDeleted, isError = false)
        }
    }
}
