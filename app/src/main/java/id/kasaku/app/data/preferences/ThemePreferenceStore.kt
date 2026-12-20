package id.kasaku.app.data.preferences

import android.content.Context
import id.kasaku.app.BuildConfig
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class AppLanguage {
    ID,
    EN,
}

interface ThemePreferenceStore {
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
}

interface AppPreferenceStore : ThemePreferenceStore {
    val language: Flow<AppLanguage>
    suspend fun setLanguage(language: AppLanguage)

    val geminiModel: Flow<String>
    suspend fun setGeminiModel(model: String)

    val notifCaptureEnabled: Flow<Boolean>
    suspend fun setNotifCaptureEnabled(enabled: Boolean)

    val notifAllowlistPackages: Flow<Set<String>>
    suspend fun setNotifAllowlistPackages(packages: Set<String>)

    val updateManifestUrl: Flow<String>
    suspend fun setUpdateManifestUrl(url: String)

    val githubUpdateToken: Flow<String> get() = kotlinx.coroutines.flow.flowOf("")
    suspend fun setGithubUpdateToken(token: String) {}

    val sheetsBridgeUrl: Flow<String>
    suspend fun setSheetsBridgeUrl(url: String)

    val sheetsBridgeSecret: Flow<String>
    suspend fun setSheetsBridgeSecret(secret: String)

    val legacySheetUrl: Flow<String>
    suspend fun setLegacySheetUrl(url: String)

    val lastSheetsSyncAtMillis: Flow<Long>
    suspend fun setLastSheetsSyncAtMillis(millis: Long)

    val hasCompletedOnboarding: Flow<Boolean>
    suspend fun setHasCompletedOnboarding(completed: Boolean)

    val hppVariantOrder: Flow<List<String>>
    suspend fun setHppVariantOrder(order: List<String>)

    companion object {
        const val DEFAULT_GEMINI_MODEL: String = "gemini-2.5-flash"
        const val DEFAULT_UPDATE_MANIFEST_URL: String = BuildConfig.DEFAULT_UPDATE_URL

        val DEFAULT_NOTIF_PACKAGES: Set<String> = setOf(
            "com.bca.mybca.omni.android",
            "com.bca",
            "com.gojek.app",
            "id.dana",
            "ovo.id",
            "com.shopee.id",
            "com.shopeepay.id",
        )
    }
}

private val Context.kasakuSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kasaku_preferences",
)

@Singleton
class DataStoreThemePreferenceStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppPreferenceStore {

    override val themeMode: Flow<ThemeMode> = context.kasakuSettingsDataStore.data.map { prefs ->
        val raw = prefs[THEME_MODE_KEY]
        raw?.let { value -> runCatching { ThemeMode.valueOf(value) }.getOrNull() }
            ?: ThemeMode.SYSTEM
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = mode.name
        }
    }

    override val language: Flow<AppLanguage> = context.kasakuSettingsDataStore.data.map { prefs ->
        val raw = prefs[LANGUAGE_KEY]
        raw?.let { value -> runCatching { AppLanguage.valueOf(value) }.getOrNull() }
            ?: AppLanguage.ID
    }

    override suspend fun setLanguage(language: AppLanguage) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[LANGUAGE_KEY] = language.name
        }
    }

    override val geminiModel: Flow<String> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[GEMINI_MODEL_KEY]?.takeIf { it.isNotBlank() }
            ?: AppPreferenceStore.DEFAULT_GEMINI_MODEL
    }

    override suspend fun setGeminiModel(model: String) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[GEMINI_MODEL_KEY] = model.trim().ifEmpty { AppPreferenceStore.DEFAULT_GEMINI_MODEL }
        }
    }

    override val notifCaptureEnabled: Flow<Boolean> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[NOTIF_CAPTURE_ENABLED_KEY] ?: true
    }

    override suspend fun setNotifCaptureEnabled(enabled: Boolean) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[NOTIF_CAPTURE_ENABLED_KEY] = enabled
        }
    }

    override val notifAllowlistPackages: Flow<Set<String>> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[NOTIF_ALLOWLIST_PACKAGES_KEY] ?: AppPreferenceStore.DEFAULT_NOTIF_PACKAGES
    }

    override suspend fun setNotifAllowlistPackages(packages: Set<String>) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[NOTIF_ALLOWLIST_PACKAGES_KEY] = packages.toSet()
        }
    }

    override val updateManifestUrl: Flow<String> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[UPDATE_MANIFEST_URL_KEY]?.takeIf { it.isNotBlank() }
            ?: AppPreferenceStore.DEFAULT_UPDATE_MANIFEST_URL
    }

    override suspend fun setUpdateManifestUrl(url: String) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[UPDATE_MANIFEST_URL_KEY] = url.trim()
        }
    }

    override val githubUpdateToken: Flow<String> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[GITHUB_UPDATE_TOKEN_KEY]?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_GITHUB_UPDATE_TOKEN
    }

    override suspend fun setGithubUpdateToken(token: String) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[GITHUB_UPDATE_TOKEN_KEY] = token.trim()
        }
    }

    override val sheetsBridgeUrl: Flow<String> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[SHEETS_BRIDGE_URL_KEY]?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_SHEETS_BRIDGE_URL
    }

    override suspend fun setSheetsBridgeUrl(url: String) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[SHEETS_BRIDGE_URL_KEY] = url.trim()
        }
    }

    override val sheetsBridgeSecret: Flow<String> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[SHEETS_BRIDGE_SECRET_KEY]?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_SHEETS_BRIDGE_SECRET
    }

    override suspend fun setSheetsBridgeSecret(secret: String) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[SHEETS_BRIDGE_SECRET_KEY] = secret.trim()
        }
    }

    override val legacySheetUrl: Flow<String> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[LEGACY_SHEET_URL_KEY].orEmpty()
    }

    override suspend fun setLegacySheetUrl(url: String) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[LEGACY_SHEET_URL_KEY] = url.trim()
        }
    }

    override val lastSheetsSyncAtMillis: Flow<Long> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[LAST_SHEETS_SYNC_AT_KEY] ?: 0L
    }

    override suspend fun setLastSheetsSyncAtMillis(millis: Long) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[LAST_SHEETS_SYNC_AT_KEY] = millis
        }
    }

    override val hasCompletedOnboarding: Flow<Boolean> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[HAS_COMPLETED_ONBOARDING_KEY] ?: false
    }

    override suspend fun setHasCompletedOnboarding(completed: Boolean) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[HAS_COMPLETED_ONBOARDING_KEY] = completed
        }
    }

    override val hppVariantOrder: Flow<List<String>> = context.kasakuSettingsDataStore.data.map { prefs ->
        prefs[HPP_VARIANT_ORDER_KEY]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
    }

    override suspend fun setHppVariantOrder(order: List<String>) {
        context.kasakuSettingsDataStore.edit { prefs ->
            prefs[HPP_VARIANT_ORDER_KEY] = order.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")
        }
    }

    companion object {
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val LANGUAGE_KEY = stringPreferencesKey("app_language")
        private val GEMINI_MODEL_KEY = stringPreferencesKey("gemini_model")
        private val NOTIF_CAPTURE_ENABLED_KEY = booleanPreferencesKey("notif_capture_enabled")
        private val NOTIF_ALLOWLIST_PACKAGES_KEY = stringSetPreferencesKey("notif_allowlist_packages")
        private val UPDATE_MANIFEST_URL_KEY = stringPreferencesKey("update_manifest_url")
        private val GITHUB_UPDATE_TOKEN_KEY = stringPreferencesKey("github_update_token")
        private val SHEETS_BRIDGE_URL_KEY = stringPreferencesKey("sheets_bridge_url")
        private val SHEETS_BRIDGE_SECRET_KEY = stringPreferencesKey("sheets_bridge_secret")
        private val LEGACY_SHEET_URL_KEY = stringPreferencesKey("legacy_sheet_url")
        private val LAST_SHEETS_SYNC_AT_KEY = longPreferencesKey("last_sheets_sync_at")
        private val HAS_COMPLETED_ONBOARDING_KEY = booleanPreferencesKey("has_completed_onboarding")
        private val HPP_VARIANT_ORDER_KEY = stringPreferencesKey("hpp_variant_order")
    }
}
