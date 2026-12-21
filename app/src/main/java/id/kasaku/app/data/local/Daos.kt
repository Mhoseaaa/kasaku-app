package id.kasaku.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books WHERE deletedAt IS NULL ORDER BY createdAt ASC, id ASC")
    fun observeActive(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BookEntity?

    @Query("SELECT COUNT(*) FROM books")
    suspend fun countAll(): Int

    @Upsert
    suspend fun upsert(entity: BookEntity)

    @Upsert
    suspend fun upsertAll(entities: List<BookEntity>)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM books")
    suspend fun deleteAll()
}

@Dao
interface WalletDao {
    @Query("SELECT * FROM wallets WHERE deletedAt IS NULL ORDER BY isArchived ASC, createdAt ASC, id ASC")
    fun observeActive(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<WalletEntity>

    @Query("SELECT * FROM wallets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WalletEntity?

    @Upsert
    suspend fun upsert(entity: WalletEntity)

    @Upsert
    suspend fun upsertAll(entities: List<WalletEntity>)

    @Query("DELETE FROM wallets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM wallets")
    suspend fun deleteAll()
}

@Dao
interface PartnerDao {
    @Query("SELECT * FROM partners WHERE deletedAt IS NULL ORDER BY isSelf DESC, createdAt ASC, id ASC")
    fun observeActive(): Flow<List<PartnerEntity>>

    @Query("SELECT * FROM partners ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<PartnerEntity>

    @Query("SELECT * FROM partners WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PartnerEntity?

    @Upsert
    suspend fun upsert(entity: PartnerEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PartnerEntity>)

    @Query("DELETE FROM partners WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM partners")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE deletedAt IS NULL ORDER BY sortOrder ASC, name ASC, id ASC")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Upsert
    suspend fun upsert(entity: CategoryEntity)

    @Upsert
    suspend fun upsertAll(entities: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL ORDER BY occurredAtMillis DESC, createdAt DESC, id ASC")
    fun observeActive(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY occurredAtMillis DESC, createdAt DESC, id ASC")
    fun observeAllIncludingDeleted(): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE status = 'DRAFT' AND deletedAt IS NULL")
    fun observeDraftCount(): Flow<Int>

    @Query("SELECT * FROM transactions ORDER BY occurredAtMillis DESC, createdAt DESC, id ASC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE sourceRef = :sourceRef AND deletedAt IS NULL)")
    suspend fun existsBySourceRef(sourceRef: String): Boolean

    @Upsert
    suspend fun upsert(entity: TransactionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TransactionEntity>)

    @Query("UPDATE transactions SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface PurchaseItemDao {
    @Query("SELECT * FROM purchase_items WHERE deletedAt IS NULL ORDER BY createdAt ASC, id ASC")
    fun observeActive(): Flow<List<PurchaseItemEntity>>

    @Query("SELECT * FROM purchase_items ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<PurchaseItemEntity>

    @Query("SELECT * FROM purchase_items WHERE transactionId = :transactionId AND deletedAt IS NULL ORDER BY createdAt ASC, id ASC")
    suspend fun getActiveByTransactionId(transactionId: String): List<PurchaseItemEntity>

    @Upsert
    suspend fun upsert(entity: PurchaseItemEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PurchaseItemEntity>)

    @Query("UPDATE purchase_items SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE transactionId = :transactionId AND deletedAt IS NULL")
    suspend fun softDeleteByTransactionId(transactionId: String, deletedAt: Long)

    @Query("DELETE FROM purchase_items WHERE transactionId = :transactionId")
    suspend fun deleteByTransactionId(transactionId: String)

    @Query("DELETE FROM purchase_items")
    suspend fun deleteAll()
}

@Dao
interface MaterialDao {
    @Query("SELECT * FROM materials WHERE deletedAt IS NULL ORDER BY name ASC, id ASC")
    fun observeActive(): Flow<List<MaterialEntity>>

    @Query("SELECT * FROM materials ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<MaterialEntity>

    @Query("SELECT * FROM materials WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MaterialEntity?

    @Upsert
    suspend fun upsert(entity: MaterialEntity)

    @Upsert
    suspend fun upsertAll(entities: List<MaterialEntity>)

    @Query("UPDATE materials SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM materials WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM materials")
    suspend fun deleteAll()
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE deletedAt IS NULL ORDER BY name ASC, id ASC")
    fun observeActive(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProductEntity?

    @Upsert
    suspend fun upsert(entity: ProductEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ProductEntity>)

    @Query("UPDATE products SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM products")
    suspend fun deleteAll()
}

@Dao
interface SaleVariantDao {
    @Query("SELECT * FROM sale_variants WHERE deletedAt IS NULL ORDER BY name ASC, id ASC")
    fun observeActive(): Flow<List<SaleVariantEntity>>

    @Query("SELECT * FROM sale_variants ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<SaleVariantEntity>

    @Query("SELECT * FROM sale_variants WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SaleVariantEntity?

    @Upsert
    suspend fun upsert(entity: SaleVariantEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SaleVariantEntity>)

    @Query("DELETE FROM sale_variants WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sale_variants")
    suspend fun deleteAll()
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders WHERE deletedAt IS NULL ORDER BY occurredAtMillis DESC, createdAt DESC, id ASC")
    fun observeActive(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders ORDER BY occurredAtMillis DESC, createdAt DESC, id ASC")
    suspend fun getAllOnce(): List<OrderEntity>

    @Query("SELECT * FROM orders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OrderEntity?

    @Upsert
    suspend fun upsert(entity: OrderEntity)

    @Upsert
    suspend fun upsertAll(entities: List<OrderEntity>)

    @Query("UPDATE orders SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM orders")
    suspend fun deleteAll()
}

@Dao
interface RecipeItemDao {
    @Query("SELECT * FROM recipe_items WHERE deletedAt IS NULL ORDER BY productId ASC, createdAt ASC, id ASC")
    fun observeActive(): Flow<List<RecipeItemEntity>>

    @Query("SELECT * FROM recipe_items ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<RecipeItemEntity>

    @Query("SELECT * FROM recipe_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecipeItemEntity?

    @Upsert
    suspend fun upsert(entity: RecipeItemEntity)

    @Upsert
    suspend fun upsertAll(entities: List<RecipeItemEntity>)

    @Query("UPDATE recipe_items SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM recipe_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM recipe_items")
    suspend fun deleteAll()
}

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state")
    suspend fun getAllOnce(): List<SyncStateEntity>

    @Upsert
    suspend fun upsert(entity: SyncStateEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SyncStateEntity>)

    @Query("DELETE FROM sync_state")
    suspend fun deleteAll()
}

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM notification_logs ORDER BY postedAtMillis DESC")
    suspend fun getAllOnce(): List<NotificationLogEntity>

    @Query("SELECT * FROM notification_logs ORDER BY postedAtMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<NotificationLogEntity>>

    @Upsert
    suspend fun upsert(entity: NotificationLogEntity)

    @Upsert
    suspend fun upsertAll(entities: List<NotificationLogEntity>)

    @Query("DELETE FROM notification_logs WHERE postedAtMillis < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM notification_logs")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE deletedAt IS NULL ORDER BY createdAt ASC, id ASC")
    fun observeActive(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<BudgetEntity>

    @Upsert
    suspend fun upsert(entity: BudgetEntity)

    @Upsert
    suspend fun upsertAll(entities: List<BudgetEntity>)

    @Query("UPDATE budgets SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface RecurringTransactionDao {
    @Query("SELECT * FROM recurring_transactions WHERE deletedAt IS NULL ORDER BY dayOfMonth ASC, createdAt ASC, id ASC")
    fun observeActive(): Flow<List<RecurringTransactionEntity>>

    @Query("SELECT * FROM recurring_transactions ORDER BY dayOfMonth ASC, createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<RecurringTransactionEntity>

    @Upsert
    suspend fun upsert(entity: RecurringTransactionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<RecurringTransactionEntity>)

    @Query("UPDATE recurring_transactions SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM recurring_transactions")
    suspend fun deleteAll()
}
