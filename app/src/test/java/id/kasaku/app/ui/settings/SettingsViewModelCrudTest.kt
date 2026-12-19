package id.kasaku.app.ui.settings

import id.kasaku.app.data.local.KasakuSeedBundle
import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.preferences.ThemeMode
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.testing.FakeKasakuRepository
import id.kasaku.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelCrudTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeAppPrefs : AppPreferenceStore {
        private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
        private val _lang = MutableStateFlow(AppLanguage.ID)
        private val _model = MutableStateFlow(AppPreferenceStore.DEFAULT_GEMINI_MODEL)
        private val _notifEnabled = MutableStateFlow(true)
        private val _notifPackages = MutableStateFlow(AppPreferenceStore.DEFAULT_NOTIF_PACKAGES)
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
        override val notifCaptureEnabled: Flow<Boolean> = _notifEnabled
        override suspend fun setNotifCaptureEnabled(enabled: Boolean) { _notifEnabled.value = enabled }
        override val notifAllowlistPackages: Flow<Set<String>> = _notifPackages
        override suspend fun setNotifAllowlistPackages(packages: Set<String>) { _notifPackages.value = packages }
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

    private val fixedInstant = Instant.parse("2026-12-18T12:00:00Z")
    private val fixedClock = Clock.fixed(fixedInstant, DefaultLedgerCalculator.JAKARTA_ZONE)

    private fun createVm(repo: FakeKasakuRepository): SettingsViewModel {
        var seq = 0
        return SettingsViewModel(
            repository = repo,
            appPreferenceStore = FakeAppPrefs(),
            backupService = null,
            clock = fixedClock,
            idGenerator = { "gen-${++seq}" },
        )
    }

    @Test
    fun deleteBook_blocksLastBook_andDeletesWhenMultipleExist() = runTest {
        val repo = FakeKasakuRepository()
        val onlyBook = Book(id = "b1", name = "Pribadi", kind = BookKind.PERSONAL)
        repo.setSeed(
            KasakuSeedBundle(
                books = listOf(onlyBook),
                wallets = listOf(
                    Wallet(id = "w1", bookId = "b1", name = "Cash", openingDate = LocalDate.of(2026, 12, 18)),
                ),
                partners = emptyList(),
                categories = emptyList(),
            ),
        )
        val vm = createVm(repo)

        vm.deleteBook(onlyBook)
        assertTrue(vm.uiState.value.statusMessage?.isError == true)
        assertEquals(1, vm.uiState.value.books.size)

        val secondBook = Book(id = "b2", name = "Produk Demo", kind = BookKind.BUSINESS)
        repo.upsertBook(secondBook)

        vm.deleteBook(secondBook)
        assertFalse(vm.uiState.value.statusMessage?.isError == true)
        assertEquals(1, vm.uiState.value.books.size)
        val activeBooks = repo.observeBooks().first()
        assertTrue(activeBooks.none { it.id == "b2" })
    }

    @Test
    fun walletSwipeDeleteAndArchive_guardsLastActiveWallet() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))
        val vm = createVm(repo)

        val wallets = vm.uiState.value.wallets
        assertTrue(wallets.size >= 2)
        val firstWallet = wallets[0]
        val secondWallet = wallets[1]

        // Archive first wallet succeeds
        vm.toggleWalletArchive(firstWallet)
        assertTrue(vm.uiState.value.wallets.first { it.id == firstWallet.id }.isArchived)

        // Cannot archive or delete the only remaining active wallet
        val activeRemaining = vm.uiState.value.wallets.filter { !it.isArchived }
        assertEquals(1, activeRemaining.size)
        vm.toggleWalletArchive(secondWallet)
        assertTrue(vm.uiState.value.statusMessage?.isError == true)
        assertFalse(vm.uiState.value.wallets.first { it.id == secondWallet.id }.isArchived)

        vm.deleteWallet(secondWallet)
        assertTrue(vm.uiState.value.statusMessage?.isError == true)

        // Reactivating archived wallet and then deleting it succeeds
        val archivedFirst = vm.uiState.value.wallets.first { it.id == firstWallet.id }
        vm.toggleWalletArchive(archivedFirst)
        assertFalse(vm.uiState.value.wallets.first { it.id == firstWallet.id }.isArchived)

        val reactivatedFirst = vm.uiState.value.wallets.first { it.id == firstWallet.id }
        vm.deleteWallet(reactivatedFirst)
        assertFalse(vm.uiState.value.statusMessage?.isError == true)
        assertTrue(vm.uiState.value.wallets.none { it.id == firstWallet.id })
    }

    @Test
    fun deletePartner_softDeletesAndRebalancesSingleRemainingPartnerTo100Percent() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli()))
        val vm = createVm(repo)

        val bizPartners = vm.uiState.value.partners.filter { it.bookId == "book-business" }
        assertEquals(2, bizPartners.size)

        vm.deletePartner(bizPartners[1])
        val remaining = vm.uiState.value.partners.filter { it.bookId == "book-business" }
        assertEquals(1, remaining.size)
        assertEquals(10_000, remaining.first().shareBps)
    }

    @Test
    fun categoryArchiveAndDelete_andSaleVariantDelete_workCleanly() = runTest {
        val repo = FakeKasakuRepository()
        val bizBook = Book(id = "b-biz", name = "Usaha", kind = BookKind.BUSINESS)
        val cat = Category(id = "c1", bookKind = BookKind.BUSINESS, name = "Bahan", isArchived = false)
        val prod = Product(id = "p1", bookId = "b-biz", name = "Lapis")
        val variant = SaleVariant(id = "v1", bookId = "b-biz", productId = "p1", name = "Utuh", price = 250_000L)
        repo.setSeed(
            KasakuSeedBundle(
                books = listOf(bizBook),
                wallets = listOf(Wallet(id = "w1", bookId = "b-biz", name = "BCA", openingDate = LocalDate.of(2026, 12, 18))),
                partners = emptyList(),
                categories = listOf(cat),
                products = listOf(prod),
                saleVariants = listOf(variant),
            ),
        )
        val vm = createVm(repo)

        vm.toggleCategoryArchive(cat)
        assertTrue(vm.uiState.value.categories.first().isArchived)

        vm.toggleCategoryArchive(vm.uiState.value.categories.first())
        assertFalse(vm.uiState.value.categories.first().isArchived)

        vm.deleteCategory(vm.uiState.value.categories.first())
        assertTrue(vm.uiState.value.categories.isEmpty())

        vm.deleteSaleVariant(variant)
        assertTrue(vm.uiState.value.saleVariants.isEmpty())
    }

    @Test
    fun saveUpdateManifestUrl_rejectsUnsafePublicHttp_acceptsHttpsAndTailscale() = runTest {
        val repo = FakeKasakuRepository()
        repo.setSeed(SeedData.buildDefaultLocalSeed())
        val vm = createVm(repo)

        vm.saveUpdateManifestUrl("http://public-server.com/version.json")
        assertTrue(vm.uiState.value.statusMessage?.isError == true)
        assertEquals("", vm.uiState.value.updateManifestUrl)

        vm.saveUpdateManifestUrl("https://api.github.com/repos/user/kasaku/releases/latest")
        assertFalse(vm.uiState.value.statusMessage?.isError == true)
        assertEquals("https://api.github.com/repos/user/kasaku/releases/latest", vm.uiState.value.updateManifestUrl)

        vm.saveUpdateManifestUrl("http://homeserver.ts.net/version.json")
        assertFalse(vm.uiState.value.statusMessage?.isError == true)
        assertEquals("http://homeserver.ts.net/version.json", vm.uiState.value.updateManifestUrl)
    }
}
