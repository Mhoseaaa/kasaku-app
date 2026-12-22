package id.kasaku.app.data.backup

import androidx.room.withTransaction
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
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

class JsonBackupCodec(
    private val json: Json = DEFAULT_JSON,
) : BackupCodec {

    override fun encode(snapshot: BackupSnapshot): String =
        json.encodeToString(BackupSnapshot.serializer(), snapshot)

    override fun decode(json: String): Result<BackupSnapshot> {
        if (json.isBlank()) {
            return Result.failure(IllegalArgumentException("Backup JSON is empty"))
        }
        return try {
            Result.success(this.json.decodeFromString(BackupSnapshot.serializer(), json))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        val DEFAULT_JSON: Json = Json {
            prettyPrint = true
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
    }
}

interface BackupTransactionRunner {
    suspend fun <T> runInTransaction(block: suspend () -> T): T
}

class RoomBackupTransactionRunner(
    private val database: KasakuDatabase,
) : BackupTransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        database.withTransaction { block() }
}

@Singleton
class BackupService internal constructor(
    private val codec: BackupCodec,
    private val transactionRunner: BackupTransactionRunner,
    private val bookDao: BookDao,
    private val walletDao: WalletDao,
    private val partnerDao: PartnerDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val purchaseItemDao: PurchaseItemDao,
    private val materialDao: MaterialDao,
    private val productDao: ProductDao,
    private val saleVariantDao: SaleVariantDao,
    private val orderDao: OrderDao,
    private val syncStateDao: SyncStateDao,
    private val notificationLogDao: NotificationLogDao,
    private val recipeItemDao: RecipeItemDao? = null,
    private val budgetDao: BudgetDao? = null,
    private val recurringDao: RecurringTransactionDao? = null,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {

    @Inject
    constructor(
        database: KasakuDatabase,
        codec: BackupCodec,
    ) : this(
        codec = codec,
        transactionRunner = RoomBackupTransactionRunner(database),
        bookDao = database.bookDao(),
        walletDao = database.walletDao(),
        partnerDao = database.partnerDao(),
        categoryDao = database.categoryDao(),
        transactionDao = database.transactionDao(),
        purchaseItemDao = database.purchaseItemDao(),
        materialDao = database.materialDao(),
        productDao = database.productDao(),
        saleVariantDao = database.saleVariantDao(),
        orderDao = database.orderDao(),
        syncStateDao = database.syncStateDao(),
        notificationLogDao = database.notificationLogDao(),
        recipeItemDao = database.recipeItemDao(),
        budgetDao = database.budgetDao(),
        recurringDao = database.recurringTransactionDao(),
    )

    suspend fun exportSnapshot(): BackupSnapshot = transactionRunner.runInTransaction {
        BackupSnapshot(
            schemaVersion = BackupSnapshot.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = nowMillis(),
            books = bookDao.getAllOnce(),
            wallets = walletDao.getAllOnce(),
            partners = partnerDao.getAllOnce(),
            categories = categoryDao.getAllOnce(),
            transactions = transactionDao.getAllOnce(),
            purchaseItems = purchaseItemDao.getAllOnce(),
            materials = materialDao.getAllOnce(),
            products = productDao.getAllOnce(),
            variants = saleVariantDao.getAllOnce(),
            orders = orderDao.getAllOnce(),
            recipeItems = recipeItemDao?.getAllOnce().orEmpty(),
            syncStates = syncStateDao.getAllOnce(),
            notificationLogs = notificationLogDao.getAllOnce(),
            budgets = budgetDao?.getAllOnce().orEmpty(),
            recurringTransactions = recurringDao?.getAllOnce().orEmpty(),
        )
    }

    suspend fun exportToJson(): String = codec.encode(exportSnapshot())

    suspend fun restoreFromJson(json: String): BackupResult {
        val snapshot = codec.decode(json).getOrElse { error ->
            return BackupResult.Failure(
                code = BackupError.INVALID_JSON,
                message = error.message ?: "Malformed backup JSON",
            )
        }
        return restoreSnapshot(snapshot)
    }

    suspend fun restoreSnapshot(snapshot: BackupSnapshot): BackupResult {
        validateSnapshot(snapshot)?.let { return it }

        return try {
            transactionRunner.runInTransaction {
                replaceAllTables(snapshot)
            }
            BackupResult.Success(snapshot.toCounts())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BackupResult.Failure(
                code = BackupError.IO_ERROR,
                message = e.message ?: "Failed to restore backup atomically",
            )
        }
    }

    private fun validateSnapshot(snapshot: BackupSnapshot): BackupResult.Failure? {
        if (snapshot.schemaVersion <= 0 || snapshot.schemaVersion > BackupSnapshot.CURRENT_SCHEMA_VERSION) {
            return BackupResult.Failure(
                code = BackupError.UNSUPPORTED_VERSION,
                message = "Unsupported backup schemaVersion: ${snapshot.schemaVersion}",
            )
        }
        if (snapshot.books.none { it.deletedAt == null }) {
            return BackupResult.Failure(
                code = BackupError.INVALID_DATA,
                message = "Backup must contain at least one active book",
            )
        }

        val hasBlankIds = snapshot.books.any { it.id.isBlank() } ||
            snapshot.wallets.any { it.id.isBlank() } ||
            snapshot.partners.any { it.id.isBlank() } ||
            snapshot.categories.any { it.id.isBlank() } ||
            snapshot.transactions.any { it.id.isBlank() } ||
            snapshot.purchaseItems.any { it.id.isBlank() } ||
            snapshot.materials.any { it.id.isBlank() } ||
            snapshot.products.any { it.id.isBlank() } ||
            snapshot.variants.any { it.id.isBlank() } ||
            snapshot.orders.any { it.id.isBlank() } ||
            snapshot.recipeItems.any { it.id.isBlank() } ||
            snapshot.syncStates.any { it.tableName.isBlank() || it.rowId.isBlank() } ||
            snapshot.notificationLogs.any { it.id.isBlank() }
        if (hasBlankIds) {
            return BackupResult.Failure(
                code = BackupError.INVALID_DATA,
                message = "Backup contains entity with blank id",
            )
        }

        val hasDuplicateIds = hasDuplicates(snapshot.books) { it.id } ||
            hasDuplicates(snapshot.wallets) { it.id } ||
            hasDuplicates(snapshot.partners) { it.id } ||
            hasDuplicates(snapshot.categories) { it.id } ||
            hasDuplicates(snapshot.transactions) { it.id } ||
            hasDuplicates(snapshot.purchaseItems) { it.id } ||
            hasDuplicates(snapshot.materials) { it.id } ||
            hasDuplicates(snapshot.products) { it.id } ||
            hasDuplicates(snapshot.variants) { it.id } ||
            hasDuplicates(snapshot.orders) { it.id } ||
            hasDuplicates(snapshot.recipeItems) { it.id } ||
            hasDuplicates(snapshot.syncStates) { it.tableName to it.rowId } ||
            hasDuplicates(snapshot.notificationLogs) { it.id }
        if (hasDuplicateIds) {
            return BackupResult.Failure(
                code = BackupError.INVALID_DATA,
                message = "Backup contains duplicate entity ids",
            )
        }

        val invalidEnums = snapshot.books.any {
            !isValidEnum<BookKind>(it.kind) || !isValidEnum<HppPricePolicy>(it.hppPricePolicy)
        } || snapshot.categories.any {
            !isValidEnum<BookKind>(it.bookKind)
        } || snapshot.transactions.any {
            !isValidEnum<TxType>(it.type) ||
                !isValidEnum<TxStatus>(it.status) ||
                !isValidEnum<TxSource>(it.source) ||
                !isValidEnum<CapitalEffect>(it.capitalEffect)
        } || snapshot.materials.any {
            !isValidEnum<MaterialKind>(it.kind)
        }

        if (invalidEnums) {
            return BackupResult.Failure(
                code = BackupError.INVALID_DATA,
                message = "Backup contains unrecognized enum value",
            )
        }

        return null
    }

    private suspend fun replaceAllTables(snapshot: BackupSnapshot) {
        purchaseItemDao.deleteAll()
        recipeItemDao?.deleteAll()
        orderDao.deleteAll()
        transactionDao.deleteAll()
        saleVariantDao.deleteAll()
        productDao.deleteAll()
        materialDao.deleteAll()
        categoryDao.deleteAll()
        partnerDao.deleteAll()
        walletDao.deleteAll()
        bookDao.deleteAll()
        syncStateDao.deleteAll()
        notificationLogDao.deleteAll()
        budgetDao?.deleteAll()
        recurringDao?.deleteAll()

        if (snapshot.books.isNotEmpty()) bookDao.upsertAll(snapshot.books)
        if (snapshot.wallets.isNotEmpty()) walletDao.upsertAll(snapshot.wallets)
        if (snapshot.partners.isNotEmpty()) partnerDao.upsertAll(snapshot.partners)
        if (snapshot.categories.isNotEmpty()) categoryDao.upsertAll(snapshot.categories)
        if (snapshot.materials.isNotEmpty()) materialDao.upsertAll(snapshot.materials)
        if (snapshot.products.isNotEmpty()) productDao.upsertAll(snapshot.products)
        if (snapshot.variants.isNotEmpty()) saleVariantDao.upsertAll(snapshot.variants)
        if (snapshot.transactions.isNotEmpty()) transactionDao.upsertAll(snapshot.transactions)
        if (snapshot.purchaseItems.isNotEmpty()) purchaseItemDao.upsertAll(snapshot.purchaseItems)
        if (snapshot.orders.isNotEmpty()) orderDao.upsertAll(snapshot.orders)
        if (snapshot.recipeItems.isNotEmpty()) recipeItemDao?.upsertAll(snapshot.recipeItems)
        if (snapshot.syncStates.isNotEmpty()) syncStateDao.upsertAll(snapshot.syncStates)
        if (snapshot.notificationLogs.isNotEmpty()) notificationLogDao.upsertAll(snapshot.notificationLogs)
        if (snapshot.budgets.isNotEmpty()) budgetDao?.upsertAll(snapshot.budgets)
        if (snapshot.recurringTransactions.isNotEmpty()) recurringDao?.upsertAll(snapshot.recurringTransactions)
    }

    private inline fun <T, K> hasDuplicates(items: List<T>, keySelector: (T) -> K): Boolean {
        if (items.size <= 1) return false
        val seen = HashSet<K>(items.size)
        for (item in items) {
            if (!seen.add(keySelector(item))) return true
        }
        return false
    }

    private inline fun <reified E : Enum<E>> isValidEnum(value: String): Boolean =
        enumValues<E>().any { it.name == value }
}
