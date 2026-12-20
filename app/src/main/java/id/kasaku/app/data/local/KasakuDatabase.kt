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
    ],
    version = 6,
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
    }
}
