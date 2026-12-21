package id.kasaku.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.preferences.ThemeMode
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.ingest.notification.DraftNotificationHelper
import id.kasaku.app.security.AppLockManager
import id.kasaku.app.sync.AutoSheetsSyncCoordinator
import id.kasaku.app.sync.SheetsSyncManager
import id.kasaku.app.sync.SheetsSyncStatus
import id.kasaku.app.ui.navigation.KasakuNavHost
import id.kasaku.app.ui.navigation.KasakuRoutes
import id.kasaku.app.ui.security.AppLockOverlay
import id.kasaku.app.ui.theme.KasakuTheme
import id.kasaku.app.ui.theme.MemphisTheme
import id.kasaku.app.update.AppUpdateManager
import id.kasaku.app.update.UpdateNotificationHelper
import id.kasaku.app.widget.KasakuWidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appPreferenceStore: AppPreferenceStore

    @Inject
    lateinit var repository: KasakuRepository

    @Inject
    lateinit var autoSheetsSyncCoordinator: AutoSheetsSyncCoordinator

    @Inject
    lateinit var appUpdateManager: AppUpdateManager

    @Inject
    lateinit var appLockManager: AppLockManager

    @Inject
    lateinit var sheetsSyncManager: SheetsSyncManager

    private var openDraftsSignal by mutableIntStateOf(0)
    private var openAddTxSignal by mutableIntStateOf(0)
    private var openScanSignal by mutableIntStateOf(0)
    private var openSettingsSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enableHighRefreshRate()
        consumeLaunchExtras(intent)
        setContent {
            val themeMode by appPreferenceStore.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.SYSTEM,
            )
            val language by appPreferenceStore.language.collectAsStateWithLifecycle(
                initialValue = AppLanguage.ID,
            )

            val availableUpdate by appUpdateManager.availableUpdate.collectAsStateWithLifecycle()
            val isLocked by appLockManager.isLocked.collectAsStateWithLifecycle()
            val syncStatus by sheetsSyncManager.syncStatus.collectAsStateWithLifecycle()

            var startDest by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                repository.ensureDefaultLocalSeed()
                runCatching { repository.runDueRecurringTransactions() }
                val completed = appPreferenceStore.hasCompletedOnboarding.first()
                if (completed) {
                    startDest = KasakuRoutes.HOME
                } else {
                    val txCount = repository.observeTransactions().first().size
                    val bookCount = repository.observeBooks().first().size
                    if (txCount > 0 || bookCount > 1) {
                        // Existing user upgrading from v0.3.1: never interrupt with onboarding.
                        appPreferenceStore.setHasCompletedOnboarding(true)
                        startDest = KasakuRoutes.HOME
                    } else {
                        startDest = KasakuRoutes.ONBOARDING
                    }
                }
            }

            KasakuTheme(
                themeMode = themeMode,
                language = language,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MemphisTheme.colors.background,
                    contentColor = MemphisTheme.colors.ink,
                ) {
                    val resolvedStart = startDest
                    if (isLocked) {
                        AppLockOverlay(
                            onVerifyPin = appLockManager::verifyAndUnlock,
                            onDeviceCredentialUnlocked = appLockManager::markUnlockedByDeviceCredential,
                        )
                    } else if (resolvedStart != null) {
                        KasakuNavHost(
                            startDestination = resolvedStart,
                            openDraftsSignal = openDraftsSignal,
                            openAddTxSignal = openAddTxSignal,
                            openScanSignal = openScanSignal,
                            openSettingsSignal = openSettingsSignal,
                            availableUpdateVersion = availableUpdate?.versionName,
                            syncStatus = syncStatus,
                            onManualSync = {
                                lifecycleScope.launch {
                                    runCatching { sheetsSyncManager.syncBusinessBook() }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLaunchExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        runCatching {
            KasakuWidgetUpdater.requestUpdateAll(applicationContext)
        }
        autoSheetsSyncCoordinator.onAppResume()
        appLockManager.onAppResume()
        lifecycleScope.launch {
            runCatching {
                val manifestUrl = appPreferenceStore.updateManifestUrl.first()
                val ghToken = appPreferenceStore.githubUpdateToken.first()
                appUpdateManager.checkInBackgroundIfDue(
                    manifestUrl = manifestUrl,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    authToken = ghToken,
                )
            }
        }
    }

    override fun onPause() {
        autoSheetsSyncCoordinator.onAppPause()
        appLockManager.onAppBackground()
        super.onPause()
    }

    private fun enableHighRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val currentDisplay = display ?: return
                val currentMode = currentDisplay.mode
                val bestMode = currentDisplay.supportedModes
                    .filter {
                        it.physicalWidth == currentMode.physicalWidth &&
                            it.physicalHeight == currentMode.physicalHeight
                    }
                    .maxByOrNull { it.refreshRate }
                if (bestMode != null && bestMode.modeId != currentMode.modeId) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = bestMode.modeId
                    }
                }
            }
        }
    }

    private fun consumeLaunchExtras(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(DraftNotificationHelper.EXTRA_OPEN_DRAFTS, false)) {
            intent.removeExtra(DraftNotificationHelper.EXTRA_OPEN_DRAFTS)
            openDraftsSignal += 1
        }
        if (intent.getBooleanExtra(KasakuWidgetUpdater.EXTRA_OPEN_SCAN, false)) {
            intent.removeExtra(KasakuWidgetUpdater.EXTRA_OPEN_SCAN)
            openScanSignal += 1
        }
        if (intent.getBooleanExtra(KasakuWidgetUpdater.EXTRA_OPEN_ADD_TX, false)) {
            intent.removeExtra(KasakuWidgetUpdater.EXTRA_OPEN_ADD_TX)
            openAddTxSignal += 1
        }
        if (intent.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_SETTINGS, false)) {
            intent.removeExtra(UpdateNotificationHelper.EXTRA_OPEN_SETTINGS)
            openSettingsSignal += 1
        }
    }
}
