package id.kasaku.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        WalletEntity::class,
        PartnerEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        PurchaseItemEntity::class,
        MaterialEntity::class,
        ProductEntity::class,
        SaleVariantEntity::class,
        OrderEntity::class,
        RecipeItemEntity::class,
        SyncStateEntity::class,
        NotificationLogEntity::class,
        BudgetEntity::class,
        RecurringTransactionEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class KasakuDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun walletDao(): WalletDao
    abstract fun partnerDao(): PartnerDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun purchaseItemDao(): PurchaseItemDao
    abstract fun materialDao(): MaterialDao
    abstract fun productDao(): ProductDao
    abstract fun saleVariantDao(): SaleVariantDao
    abstract fun orderDao(): OrderDao
    abstract fun recipeItemDao(): RecipeItemDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringTransactionDao(): RecurringTransactionDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recipe_items` (
                        `id` TEXT NOT NULL,
                        `bookId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `variantId` TEXT,
                        `materialId` TEXT NOT NULL,
                        `qtyPerBasePortion` REAL NOT NULL,
                        `unit` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_items_bookId` ON `recipe_items` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_items_productId` ON `recipe_items` (`productId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_items_variantId` ON `recipe_items` (`variantId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_items_materialId` ON `recipe_items` (`materialId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_items_deletedAt` ON `recipe_items` (`deletedAt`)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `materials` ADD COLUMN `manualHighestUnitPrice` REAL")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `orders` ADD COLUMN `stage` TEXT NOT NULL DEFAULT 'ORDERED'")
                db.execSQL("UPDATE `orders` SET `stage` = 'PAID' WHERE `isPaid` = 1")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `materials` ADD COLUMN `stockAdjustment` REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `equipmentCapitalTarget` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `capitalRefillBps` INTEGER NOT NULL DEFAULT 3000")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `fundingPocket` TEXT NOT NULL DEFAULT 'OPERATING'")
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `orders` ADD COLUMN `dueAtMillis` INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `budgets` (
                        `id` TEXT NOT NULL,
                        `bookId` TEXT NOT NULL,
                        `categoryId` TEXT,
                        `monthlyLimit` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_bookId` ON `budgets` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_deletedAt` ON `budgets` (`deletedAt`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_transactions` (
                        `id` TEXT NOT NULL,
                        `bookId` TEXT NOT NULL,
                        `walletId` TEXT NOT NULL,
                        `categoryId` TEXT,
                        `type` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `merchant` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `dayOfMonth` INTEGER NOT NULL,
                        `lastPostedYearMonth` TEXT,
                        `isActive` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_transactions_bookId` ON `recurring_transactions` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_transactions_walletId` ON `recurring_transactions` (`walletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_transactions_deletedAt` ON `recurring_transactions` (`deletedAt`)")
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `orders` ADD COLUMN `deliveredAtMillis` INTEGER")
                db.execSQL("UPDATE `orders` SET `deliveredAtMillis` = COALESCE(NULLIF(`updatedAt`, 0), `occurredAtMillis`) WHERE `isPaid` = 1")
            }
        }
    }
}
