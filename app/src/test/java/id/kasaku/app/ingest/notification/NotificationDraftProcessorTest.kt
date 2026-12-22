package id.kasaku.app.ingest.notification

import id.kasaku.app.data.local.KasakuSeedBundle
import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.preferences.ThemeMode
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.testing.FakeKasakuRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class NotificationDraftProcessorTest {

    private class FakePrefs(
        enabled: Boolean = true,
        packages: Set<String> = AppPreferenceStore.DEFAULT_NOTIF_PACKAGES,
    ) : AppPreferenceStore {
        private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
        private val _lang = MutableStateFlow(AppLanguage.ID)
        private val _model = MutableStateFlow(AppPreferenceStore.DEFAULT_GEMINI_MODEL)
        private val _enabled = MutableStateFlow(enabled)
        private val _pkgs = MutableStateFlow(packages)
        private val _updateUrl = MutableStateFlow("")
        private val _sheetsUrl = MutableStateFlow("")
        private val _sheetsSecret = MutableStateFlow("")
        private val _legacySheetUrl = MutableStateFlow("")
        private val _lastSheetsSync = MutableStateFlow(0L)
        private val _onboardingDone = MutableStateFlow(true)

        override val themeMode: Flow<ThemeMode> = _theme
        override suspend fun setThemeMode(mode: ThemeMode) { _theme.value = mode }
        override val language: Flow<AppLanguage> = _lang
        override suspend fun setLanguage(language: AppLanguage) { _lang.value = language }
        override val geminiModel: Flow<String> = _model
        override suspend fun setGeminiModel(model: String) { _model.value = model }
        override val notifCaptureEnabled: Flow<Boolean> = _enabled
        override suspend fun setNotifCaptureEnabled(enabled: Boolean) { _enabled.value = enabled }
        override val notifAllowlistPackages: Flow<Set<String>> = _pkgs
        override suspend fun setNotifAllowlistPackages(packages: Set<String>) { _pkgs.value = packages }
        override val updateManifestUrl: Flow<String> = _updateUrl
        override suspend fun setUpdateManifestUrl(url: String) { _updateUrl.value = url }
        override val sheetsBridgeUrl: Flow<String> = _sheetsUrl
        override suspend fun setSheetsBridgeUrl(url: String) { _sheetsUrl.value = url }
        override val sheetsBridgeSecret: Flow<String> = _sheetsSecret
        override suspend fun setSheetsBridgeSecret(secret: String) { _sheetsSecret.value = secret }
        override val legacySheetUrl: Flow<String> = _legacySheetUrl
        override suspend fun setLegacySheetUrl(url: String) { _legacySheetUrl.value = url }
        override val lastSheetsSyncAtMillis: Flow<Long> = _lastSheetsSync
        override suspend fun setLastSheetsSyncAtMillis(millis: Long) { _lastSheetsSync.value = millis }
        override val hasCompletedOnboarding: Flow<Boolean> = _onboardingDone
        override suspend fun setHasCompletedOnboarding(completed: Boolean) { _onboardingDone.value = completed }
        private val _hppVariantOrder = MutableStateFlow<List<String>>(emptyList())
        override val hppVariantOrder: Flow<List<String>> = _hppVariantOrder
        override suspend fun setHppVariantOrder(order: List<String>) { _hppVariantOrder.value = order }
    }

    private val now = Instant.parse("2026-12-18T12:00:00Z")
    private val clock = Clock.fixed(now, DefaultLedgerCalculator.JAKARTA_ZONE)

    @Test
    fun processIncomingNotification_createsDraftMatchesMaskAndDeduplicatesAndPrunesLogs() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(
            KasakuSeedBundle(
                books = listOf(
                    Book(id = "b-pers", name = "Pribadi", kind = BookKind.PERSONAL),
                    Book(id = "b-biz", name = "Produk Demo", kind = BookKind.BUSINESS),
                ),
                wallets = listOf(
                    Wallet(
                        id = "w-xpresi",
                        bookId = "b-pers",
                        name = "BCA Xpresi",
                        accountMask = "1122",
                        openingBalance = 500_000L,
                        openingDate = LocalDate.of(2026, 12, 18),
                    ),
                    Wallet(
                        id = "w-tahapan",
                        bookId = "b-biz",
                        name = "Rekening Usaha",
                        accountMask = "5661",
                        openingBalance = 0L,
                        openingDate = LocalDate.of(2026, 12, 18),
                    ),
                ),
                partners = emptyList(),
                categories = emptyList(),
            ),
        )
        // Old log > 30 days should be pruned
        repo.recordNotificationLogAndPrune(
            NotificationLogEntity(
                id = "old-log",
                packageName = "com.bca.mybca.omni.android",
                postedAtMillis = now.minusSeconds(35 * 86400L).toEpochMilli(),
                title = "Old",
                text = "Old",
            ),
            pruneBeforeMillis = 0L,
        )

        var seq = 0
        val processor = NotificationDraftProcessor(
            repository = repo,
            appPreferenceStore = FakePrefs(),
            clock = clock,
            idGenerator = { "id-${++seq}" },
        )

        val created = processor.process(
            packageName = "com.bca.mybca.omni.android",
            postedAtMillis = now.toEpochMilli(),
            title = "Dana Masuk",
            text = "Transfer masuk Rp 250.000 dari IBU GURU ke Rek **5661.",
        )

        assertNotNull(created)
        assertEquals(TxStatus.DRAFT, created!!.status)
        assertEquals(TxSource.NOTIFICATION, created.source)
        assertEquals(TxType.INCOME, created.type)
        assertEquals("w-tahapan", created.walletId)
        assertEquals("b-biz", created.bookId)

        // Duplicate delivery within same bucket must return null and not add second tx
        val duplicate = processor.process(
            packageName = "com.bca.mybca.omni.android",
            postedAtMillis = now.plusSeconds(10).toEpochMilli(),
            title = "Dana Masuk",
            text = "Transfer masuk Rp 250.000 dari IBU GURU ke Rek **5661.",
        )
        assertNull(duplicate)
        assertEquals(1, repo.observeTransactions().first().size)

        // Old 35-day log pruned
        val logs = repo.observeRecentNotificationLogs().first()
        assertEquals(true, logs.none { it.id == "old-log" })
    }

    @Test
    fun simulateSampleNotifications_createsOneExpenseAndOneIncomeDraft() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(
            KasakuSeedBundle(
                books = listOf(Book(id = "b-pers", name = "Pribadi", kind = BookKind.PERSONAL)),
                wallets = listOf(
                    Wallet(
                        id = "w-xpresi",
                        bookId = "b-pers",
                        name = "BCA Xpresi",
                        accountMask = "1122",
                        openingBalance = 0L,
                        openingDate = LocalDate.of(2026, 12, 18),
                    ),
                ),
                partners = emptyList(),
                categories = emptyList(),
            ),
        )
        var seq = 0
        val processor = NotificationDraftProcessor(
            repository = repo,
            appPreferenceStore = FakePrefs(),
            clock = clock,
            idGenerator = { "sim-${++seq}" },
        )

        val drafts = processor.simulateSampleNotifications()
        assertEquals(2, drafts.size)
        assertEquals(1, drafts.count { it.type == TxType.EXPENSE })
        assertEquals(1, drafts.count { it.type == TxType.INCOME })
        assertEquals(2, repo.observeDraftCount().first())
    }
}
