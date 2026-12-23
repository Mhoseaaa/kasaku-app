package id.kasaku.app.sync

import androidx.room.InvalidationTracker
import id.kasaku.app.BuildConfig
import id.kasaku.app.data.local.KasakuDatabase
import id.kasaku.app.data.preferences.AppPreferenceStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs automatic Google Sheets sync for the BUSINESS book:
 * - On app foreground/resume (with cooldown to respect Apps Script quotas).
 * - Debounced after local edits to business-syncable tables, skipping any HTTP call
 *   when local business hashes already match `sync_state` (zero traffic for PERSONAL edits
 *   and zero pull-induced feedback loops).
 */
@Singleton
class AutoSheetsSyncCoordinator @Inject constructor(
    private val database: KasakuDatabase,
    private val appPreferenceStore: AppPreferenceStore,
    private val sheetsSyncManager: SheetsSyncManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observerRegistered = false
    private var isForeground = false
    private var debouncedPushJob: Job? = null
    private var foregroundPollJob: Job? = null
    @Volatile private var lastAttemptAtMillis = 0L

    private val invalidationObserver = object : InvalidationTracker.Observer(SYNCABLE_TABLES) {
        override fun onInvalidated(tables: Set<String>) {
            if (!BuildConfig.ENABLE_SHEETS_SYNC || !isForeground) return
            scheduleDebouncedChangeSync()
        }
    }

    fun startObserving() {
        if (!BuildConfig.ENABLE_SHEETS_SYNC || observerRegistered) return
        observerRegistered = true
        database.invalidationTracker.addObserver(invalidationObserver)
    }

    fun onAppResume() {
        if (!BuildConfig.ENABLE_SHEETS_SYNC) return
        isForeground = true
        startObserving()
        scope.launch {
            runCatching {
                val url = appPreferenceStore.sheetsBridgeUrl.first().trim()
                if (!url.startsWith("https://") && !url.startsWith("http://")) return@launch
                if (!appPreferenceStore.hasCompletedOnboarding.first()) return@launch
                val now = System.currentTimeMillis()
                if (lastAttemptAtMillis == 0L || (now - lastAttemptAtMillis) >= RESUME_COOLDOWN_MS) {
                    lastAttemptAtMillis = now
                    sheetsSyncManager.trySyncBusinessBookIfIdle()
                }
            }.onFailure { e ->
                if (e is CancellationException) throw e
            }
        }
        startForegroundPolling()
    }

    fun onAppPause() {
        isForeground = false
        debouncedPushJob?.cancel()
        debouncedPushJob = null
        foregroundPollJob?.cancel()
        foregroundPollJob = null
    }

    private fun startForegroundPolling() {
        foregroundPollJob?.cancel()
        foregroundPollJob = scope.launch {
            while (isForeground) {
                delay(FOREGROUND_POLL_MS)
                if (!isForeground) break
                runCatching {
                    val url = appPreferenceStore.sheetsBridgeUrl.first().trim()
                    if (!url.startsWith("https://") && !url.startsWith("http://")) return@runCatching
                    if (!appPreferenceStore.hasCompletedOnboarding.first()) return@runCatching
                    lastAttemptAtMillis = System.currentTimeMillis()
                    sheetsSyncManager.trySyncBusinessBookIfIdle()
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                }
            }
        }
    }

    private fun scheduleDebouncedChangeSync() {
        debouncedPushJob?.cancel()
        debouncedPushJob = scope.launch {
            delay(CHANGE_DEBOUNCE_MS)
            if (!isForeground) return@launch
            runCatching {
                val url = appPreferenceStore.sheetsBridgeUrl.first().trim()
                if (!url.startsWith("https://") && !url.startsWith("http://")) return@launch
                if (!appPreferenceStore.hasCompletedOnboarding.first()) return@launch
                if (!sheetsSyncManager.hasUnsyncedBusinessChanges()) return@launch
                lastAttemptAtMillis = System.currentTimeMillis()
                sheetsSyncManager.trySyncBusinessBookIfIdle()
            }.onFailure { e ->
                if (e is CancellationException) throw e
            }
        }
    }

    companion object {
        private const val RESUME_COOLDOWN_MS = 20_000L
        private const val FOREGROUND_POLL_MS = 20_000L
        private const val CHANGE_DEBOUNCE_MS = 3_500L
        private val SYNCABLE_TABLES = arrayOf(
            "books",
            "categories",
            "wallets",
            "partners",
            "transactions",
            "purchase_items",
            "materials",
            "products",
            "sale_variants",
            "orders",
            "recipe_items",
            "budgets",
            "recurring_transactions",
        )
    }
}
