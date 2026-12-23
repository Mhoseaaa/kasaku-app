package id.kasaku.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import id.kasaku.app.data.backup.BackupCodec
import id.kasaku.app.data.backup.BackupService
import id.kasaku.app.data.backup.JsonBackupCodec
import id.kasaku.app.data.local.BookDao
import id.kasaku.app.data.local.BudgetDao
import id.kasaku.app.data.local.CategoryDao
import id.kasaku.app.data.local.KasakuDatabase
import id.kasaku.app.data.local.MaterialDao
import id.kasaku.app.data.local.NotificationLogDao
import id.kasaku.app.data.local.OrderDao
import id.kasaku.app.data.local.PartnerDao
import id.kasaku.app.data.local.ProductDao
import id.kasaku.app.data.local.PurchaseItemDao
import id.kasaku.app.data.local.RecipeItemDao
import id.kasaku.app.data.local.RecurringTransactionDao
import id.kasaku.app.data.local.SaleVariantDao
import id.kasaku.app.data.local.SyncStateDao
import id.kasaku.app.data.local.TransactionDao
import id.kasaku.app.data.local.WalletDao
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.preferences.DataStoreThemePreferenceStore
import id.kasaku.app.data.preferences.ThemePreferenceStore
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.data.repository.RoomKasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.ingest.ai.AndroidKeystoreGeminiKeyStore
import id.kasaku.app.ingest.ai.ExtractionService
import id.kasaku.app.ingest.ai.GeminiExtractionService
import id.kasaku.app.ingest.ai.GeminiKeyStore
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideKasakuDatabase(
        @ApplicationContext context: Context,
    ): KasakuDatabase = Room.databaseBuilder(
        context,
        KasakuDatabase::class.java,
        "kasaku.db",
    )
        .addMigrations(
            KasakuDatabase.MIGRATION_1_2,
            KasakuDatabase.MIGRATION_2_3,
            KasakuDatabase.MIGRATION_3_4,
            KasakuDatabase.MIGRATION_4_5,
            KasakuDatabase.MIGRATION_5_6,
            KasakuDatabase.MIGRATION_6_7,
            KasakuDatabase.MIGRATION_7_8,
        )
        .build()

    @Provides
    fun provideBookDao(database: KasakuDatabase): BookDao = database.bookDao()

    @Provides
    fun provideWalletDao(database: KasakuDatabase): WalletDao = database.walletDao()

    @Provides
    fun providePartnerDao(database: KasakuDatabase): PartnerDao = database.partnerDao()

    @Provides
    fun provideCategoryDao(database: KasakuDatabase): CategoryDao = database.categoryDao()

    @Provides
    fun provideTransactionDao(database: KasakuDatabase): TransactionDao = database.transactionDao()

    @Provides
    fun providePurchaseItemDao(database: KasakuDatabase): PurchaseItemDao = database.purchaseItemDao()

    @Provides
    fun provideMaterialDao(database: KasakuDatabase): MaterialDao = database.materialDao()

    @Provides
    fun provideProductDao(database: KasakuDatabase): ProductDao = database.productDao()

    @Provides
    fun provideSaleVariantDao(database: KasakuDatabase): SaleVariantDao = database.saleVariantDao()

    @Provides
    fun provideOrderDao(database: KasakuDatabase): OrderDao = database.orderDao()

    @Provides
    fun provideRecipeItemDao(database: KasakuDatabase): RecipeItemDao = database.recipeItemDao()

    @Provides
    fun provideSyncStateDao(database: KasakuDatabase): SyncStateDao = database.syncStateDao()

    @Provides
    fun provideNotificationLogDao(database: KasakuDatabase): NotificationLogDao =
        database.notificationLogDao()

    @Provides
    fun provideBudgetDao(database: KasakuDatabase): BudgetDao = database.budgetDao()

    @Provides
    fun provideRecurringTransactionDao(database: KasakuDatabase): RecurringTransactionDao =
        database.recurringTransactionDao()

    @Provides
    @Singleton
    fun provideLedgerCalculator(): LedgerCalculator = DefaultLedgerCalculator()

    @Provides
    @Singleton
    fun provideKasakuRepository(
        database: KasakuDatabase,
        ledgerCalculator: LedgerCalculator,
    ): KasakuRepository = RoomKasakuRepository(
        database = database,
        ledgerCalculator = ledgerCalculator,
    )

    @Provides
    @Singleton
    fun provideThemePreferenceStore(
        store: DataStoreThemePreferenceStore,
    ): ThemePreferenceStore = store

    @Provides
    @Singleton
    fun provideAppPreferenceStore(
        store: DataStoreThemePreferenceStore,
    ): AppPreferenceStore = store

    @Provides
    @Singleton
    fun provideBackupCodec(): BackupCodec = JsonBackupCodec()

    @Provides
    @Singleton
    fun provideBackupService(
        database: KasakuDatabase,
        codec: BackupCodec,
    ): BackupService = BackupService(
        database = database,
        codec = codec,
    )

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideGeminiKeyStore(
        store: AndroidKeystoreGeminiKeyStore,
    ): GeminiKeyStore = store

    @Provides
    @Singleton
    fun provideExtractionService(
        service: GeminiExtractionService,
    ): ExtractionService = service
}
