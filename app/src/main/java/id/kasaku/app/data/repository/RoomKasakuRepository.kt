package id.kasaku.app.data.repository

import androidx.room.withTransaction
import id.kasaku.app.BuildConfig
import id.kasaku.app.data.local.KasakuDatabase
import id.kasaku.app.data.local.KasakuSeedBundle
import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.local.SaleVariantEntity
import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.local.TransactionEntity
import id.kasaku.app.data.local.toDomain
import id.kasaku.app.data.local.toEntity
import id.kasaku.app.sync.LegacySheetParser
import id.kasaku.app.sync.isLegacyConsumableMaterial
import kotlin.math.roundToLong
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.sync.resolveBusinessCategoryId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomKasakuRepository @Inject constructor(
    private val database: KasakuDatabase,
    private val ledgerCalculator: LedgerCalculator,
) : KasakuRepository {

    private val bookDao = database.bookDao()
    private val walletDao = database.walletDao()
    private val partnerDao = database.partnerDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val purchaseItemDao = database.purchaseItemDao()
    private val materialDao = database.materialDao()
    private val productDao = database.productDao()
    private val saleVariantDao = database.saleVariantDao()
    private val orderDao = database.orderDao()
    private val recipeItemDao = database.recipeItemDao()
    private val syncStateDao = database.syncStateDao()
    private val notificationLogDao = database.notificationLogDao()

    override fun observeBooks(): Flow<List<Book>> =
        bookDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeWallets(): Flow<List<Wallet>> =
        walletDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observePartners(): Flow<List<Partner>> =
        partnerDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeTransactions(): Flow<List<Transaction>> =
        transactionDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeAllTransactionsIncludingDeleted(): Flow<List<Transaction>> =
        transactionDao.observeAllIncludingDeleted().map { rows -> rows.map { it.toDomain() } }

    override fun observePurchaseItems(): Flow<List<PurchaseItem>> =
        purchaseItemDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeMaterials(): Flow<List<Material>> =
        materialDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeProducts(): Flow<List<Product>> =
        productDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeSaleVariants(): Flow<List<SaleVariant>> =
        saleVariantDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeOrders(): Flow<List<Order>> =
        orderDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeRecipeItems(): Flow<List<RecipeItem>> =
        recipeItemDao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeDraftCount(): Flow<Int> = transactionDao.observeDraftCount()

    override fun observeRecentNotificationLogs(limit: Int): Flow<List<NotificationLogEntity>> =
        notificationLogDao.observeRecent(limit)

    override suspend fun existsTransactionBySourceRef(sourceRef: String): Boolean =
        transactionDao.existsBySourceRef(sourceRef)

    override suspend fun recordNotificationLogAndPrune(
        log: NotificationLogEntity,
        pruneBeforeMillis: Long,
    ) {
        database.withTransaction {
            notificationLogDao.upsert(log)
            notificationLogDao.deleteOlderThan(pruneBeforeMillis)
        }
    }

    override suspend fun getBookById(id: String): Book? =
        bookDao.getById(id)?.takeIf { it.deletedAt == null }?.toDomain()

    override suspend fun getWalletById(id: String): Wallet? =
        walletDao.getById(id)?.takeIf { it.deletedAt == null }?.toDomain()

    override suspend fun getTransactionById(id: String): Transaction? =
        transactionDao.getById(id)?.takeIf { it.deletedAt == null }?.toDomain()

    override suspend fun getOrderById(id: String): Order? =
        orderDao.getById(id)?.takeIf { it.deletedAt == null }?.toDomain()

    override suspend fun upsertBook(book: Book) {
        bookDao.upsert(book.toEntity())
    }

    override suspend fun upsertWallet(wallet: Wallet) {
        walletDao.upsert(wallet.toEntity())
    }

    override suspend fun upsertPartner(partner: Partner) {
        partnerDao.upsert(partner.toEntity())
    }

    override suspend fun upsertCategory(category: Category) {
        categoryDao.upsert(category.toEntity())
    }

    override suspend fun upsertTransaction(transaction: Transaction) {
        transactionDao.upsert(transaction.toEntity())
    }

    override suspend fun saveTransactionWithItems(
        transaction: Transaction,
        items: List<PurchaseItem>,
    ) {
        database.withTransaction {
            transactionDao.upsert(transaction.toEntity())
            purchaseItemDao.deleteByTransactionId(transaction.id)
            if (items.isNotEmpty()) {
                val normalized = items.map { it.copy(transactionId = transaction.id).toEntity() }
                purchaseItemDao.upsertAll(normalized)
            }
        }
    }

    override suspend fun softDeleteTransaction(id: String, deletedAt: Long) {
        database.withTransaction {
            transactionDao.softDelete(id, deletedAt)
            purchaseItemDao.softDeleteByTransactionId(id, deletedAt)
        }
    }

    override suspend fun upsertMaterial(material: Material) {
        materialDao.upsert(material.toEntity())
    }

    override suspend fun softDeleteMaterial(id: String, deletedAt: Long) {
        materialDao.softDelete(id, deletedAt)
    }

    override suspend fun upsertProduct(product: Product) {
        productDao.upsert(product.toEntity())
    }

    override suspend fun upsertSaleVariant(variant: SaleVariant) {
        saleVariantDao.upsert(variant.toEntity())
    }

    override suspend fun upsertOrder(order: Order) {
        orderDao.upsert(order.toEntity())
    }

    override suspend fun softDeleteOrder(id: String, deletedAt: Long) {
        orderDao.softDelete(id, deletedAt)
    }

    override suspend fun upsertRecipeItem(item: RecipeItem) {
        recipeItemDao.upsert(item.toEntity())
    }

    override suspend fun softDeleteRecipeItem(id: String, deletedAt: Long) {
        recipeItemDao.softDelete(id, deletedAt)
    }

    override suspend fun markOrderProcessed(
        orderId: String,
        processedAt: Long,
    ): Order = database.withTransaction {
        val existingOrder = orderDao.getById(orderId)?.takeIf { it.deletedAt == null }
            ?: throw IllegalArgumentException("Order not found: $orderId")
        if (existingOrder.isPaid || existingOrder.stage == OrderStage.PROCESSED.name) {
            return@withTransaction existingOrder.toDomain()
        }
        val updated = existingOrder.copy(
            stage = OrderStage.PROCESSED.name,
            updatedAt = processedAt,
        )
        orderDao.upsert(updated)
        updated.toDomain()
    }

    override suspend fun markOrderPaid(
        orderId: String,
        walletId: String,
        paidAt: Long,
    ): Transaction = database.withTransaction {
        val existingOrder = orderDao.getById(orderId)?.takeIf { it.deletedAt == null }
            ?: throw IllegalArgumentException("Order not found: $orderId")

        if (existingOrder.isPaid) {
            val linkedTx = existingOrder.paidTransactionId
                ?.let { transactionDao.getById(it) }
                ?.takeIf { it.deletedAt == null }
            if (linkedTx != null) {
                return@withTransaction linkedTx.toDomain()
            }
            throw IllegalStateException("Order $orderId is already marked paid without linked transaction")
        }

        val wallet = walletDao.getById(walletId)?.takeIf { it.deletedAt == null && !it.isArchived }
            ?: throw IllegalArgumentException("Active wallet not found: $walletId")

        val orderBookKind = bookDao.getById(existingOrder.bookId)?.let { BookKind.valueOf(it.kind) }
            ?: BookKind.BUSINESS
        val walletBookKind = bookDao.getById(wallet.bookId)?.let { BookKind.valueOf(it.kind) }
            ?: orderBookKind

        val variant = saleVariantDao.getById(existingOrder.variantId)
        val now = System.currentTimeMillis()
        val txId = UUID.randomUUID().toString()
        val amount = existingOrder.qty.toLong() * existingOrder.unitPrice
        val capitalEffect = ledgerCalculator.deriveCapitalEffect(
            type = TxType.INCOME,
            sourceWalletBookKind = walletBookKind,
            targetBookKind = orderBookKind,
        )

        val saleLabel = variant?.let { "${it.name} x${existingOrder.qty}" } ?: "Pesanan x${existingOrder.qty}"
        val note = if (existingOrder.note.isBlank()) {
            saleLabel
        } else {
            "$saleLabel - ${existingOrder.note}"
        }

        val tx = Transaction(
            id = txId,
            type = TxType.INCOME,
            status = TxStatus.CONFIRMED,
            source = TxSource.MANUAL,
            walletId = wallet.id,
            bookId = existingOrder.bookId,
            amount = amount,
            occurredAtMillis = paidAt,
            merchant = existingOrder.buyer,
            note = note,
            capitalEffect = capitalEffect,
            orderId = existingOrder.id,
            createdAt = now,
            updatedAt = now,
        )

        val updatedOrder = existingOrder.copy(
            isPaid = true,
            stage = OrderStage.PAID.name,
            paidTransactionId = txId,
            updatedAt = now,
        )

        transactionDao.upsert(tx.toEntity())
        orderDao.upsert(updatedOrder)
        tx
    }

    override suspend fun ensureDefaultLocalSeed() {
        database.withTransaction {
            if (bookDao.countAll() == 0) {
                insertSeedBundle(SeedData.buildDefaultLocalSeed())
                return@withTransaction
            }

            val now = System.currentTimeMillis()
            // Auto-upgrade untouched Dec 18 seed balances to revolving Pemilik capital (Rp 2.012.800) in dev flavor only
            if (BuildConfig.ENABLE_DEV_PRESET) {
                val tahapan = walletDao.getById("wallet-tahapan")
                val hijau = partnerDao.getById("partner-hijau")
                if (tahapan != null && hijau != null &&
                    tahapan.openingBalance == 0L &&
                    hijau.openingCapital == 0L
                ) {
                    walletDao.upsert(tahapan.copy(openingBalance = 0L, updatedAt = now))
                    partnerDao.upsert(hijau.copy(openingCapital = 0L, updatedAt = now))
                }
            }

            var bizCats = categoryDao.getAllOnce()
                .filter { it.deletedAt == null && it.bookKind == BookKind.BUSINESS.name }
            if (bizCats.isEmpty()) {
                val defaults = SeedData.defaultBusinessCategories(now).map { it.toEntity() }
                categoryDao.upsertAll(defaults)
                bizCats = defaults
            }

            // Auto-backfill uncategorized legacy imported transactions
            val uncategorized = transactionDao.getAllOnce()
                .filter { it.deletedAt == null && it.id.startsWith("legacy-tx-") && it.categoryId == null }
            if (uncategorized.isNotEmpty()) {
                val itemsByTxId = purchaseItemDao.getAllOnce()
                    .filter { it.deletedAt == null }
                    .groupBy { it.transactionId }
                val materialsById = materialDao.getAllOnce()
                    .associateBy { it.id }

                for (tx in uncategorized) {
                    val item = itemsByTxId[tx.id]?.firstOrNull()
                    val kind = item?.materialId?.let { materialsById[it]?.kind }.orEmpty()
                    val itemName = item?.nameRaw?.ifBlank { tx.note } ?: tx.note
                    val resolvedCatId = resolveBusinessCategoryId(kind, itemName, bizCats)
                    if (resolvedCatId != null) {
                        transactionDao.upsert(tx.copy(categoryId = resolvedCatId, updatedAt = now))
                    }
                }
            }

            // Auto-backfill historical INCOME transactions for paid legacy orders so Business History shows real Income
            val unlinkedPaidLegacyOrders = orderDao.getAllOnce()
                .filter { it.deletedAt == null && it.id.startsWith("legacy-ord-") && it.isPaid && it.paidTransactionId == null }
            if (unlinkedPaidLegacyOrders.isNotEmpty()) {
                val activeWallets = walletDao.getAllOnce().filter { it.deletedAt == null }
                val variantsById = saleVariantDao.getAllOnce().associateBy { it.id }
                val penjualanCatId = bizCats.firstOrNull {
                    it.id == "cat-biz-penjualan" || it.name.contains("penjualan", ignoreCase = true)
                }?.id ?: bizCats.firstOrNull()?.id

                for (order in unlinkedPaidLegacyOrders) {
                    val bizWallet = activeWallets.firstOrNull { it.bookId == order.bookId } ?: continue
                    val incTxId = order.id.replace("legacy-ord-", "legacy-inc-")
                    val varName = variantsById[order.variantId]?.name.orEmpty()
                    transactionDao.upsert(
                        TransactionEntity(
                            id = incTxId,
                            type = "INCOME",
                            status = "CONFIRMED",
                            source = "IMPORT",
                            walletId = bizWallet.id,
                            bookId = order.bookId,
                            categoryId = penjualanCatId,
                            amount = order.qty.toLong() * order.unitPrice,
                            occurredAtMillis = order.occurredAtMillis,
                            merchant = order.buyer,
                            note = varName,
                            orderId = order.id,
                            capitalEffect = "NONE",
                            isHistorical = true,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    orderDao.upsert(
                        order.copy(
                            paidTransactionId = incTxId,
                            updatedAt = now,
                            stage = OrderStage.PAID.name,
                        ),
                    )
                }
            }

            // Auto-repair 1000x corrupted manualHighestUnitPrice values (e.g. Dancow 145352, Gula Pasir 17895)
            val confirmedTxIds = transactionDao.getAllOnce()
                .filter { it.deletedAt == null && it.status == "CONFIRMED" }
                .mapTo(HashSet()) { it.id }
            val allPurchaseItems = purchaseItemDao.getAllOnce().filter { it.deletedAt == null && it.contentQty > 0.0 && it.price > 0L }
            val allMaterials = materialDao.getAllOnce()
            val maxPriceByMatId = mutableMapOf<String, Double>()
            for (pi in allPurchaseItems) {
                if (pi.transactionId !in confirmedTxIds) continue
                val matId = pi.materialId ?: allMaterials.firstOrNull {
                    it.deletedAt == null && it.name.trim().equals(pi.nameRaw.trim(), ignoreCase = true)
                }?.id ?: continue
                val unitPrice = pi.price.toDouble() / pi.contentQty
                val prev = maxPriceByMatId[matId] ?: 0.0
                if (unitPrice > prev) maxPriceByMatId[matId] = unitPrice
            }
            for (mat in allMaterials) {
                if (mat.deletedAt != null) continue
                val manual = mat.manualHighestUnitPrice ?: continue
                val realMax = maxPriceByMatId[mat.id] ?: continue
                if (realMax > 0.0 && manual > realMax * 2.0) {
                    val fixed = (realMax * 100.0).roundToLong() / 100.0
                    materialDao.upsert(mat.copy(manualHighestUnitPrice = fixed, updatedAt = now))
                }
            }

            if (BuildConfig.ENABLE_DEV_PRESET) {
                // Auto-restore accidentally deleted valid legacy materials & recipes (HPP/Stock/Prices)
                val activeMaterialIds = mutableSetOf<String>()
                for (mat in allMaterials) {
                    val kind = runCatching { id.kasaku.app.domain.model.MaterialKind.valueOf(mat.kind) }
                        .getOrDefault(id.kasaku.app.domain.model.MaterialKind.INGREDIENT)
                    if (mat.deletedAt != null && mat.id.startsWith("legacy-mat-") &&
                        isLegacyConsumableMaterial(mat.name, kind)
                    ) {
                        materialDao.upsert(mat.copy(deletedAt = null, updatedAt = now))
                        activeMaterialIds += mat.id
                    } else if (mat.deletedAt == null) {
                        activeMaterialIds += mat.id
                    }
                }
                recipeItemDao.getAllOnce().forEach { rec ->
                    if (rec.deletedAt != null && rec.id.startsWith("legacy-rec-") && rec.materialId in activeMaterialIds) {
                        recipeItemDao.upsert(rec.copy(deletedAt = null, updatedAt = now))
                    }
                }

                // Auto-normalize dev business sale variants to the clean 6-variant catalog
                val bizBook = bookDao.getAllOnce().firstOrNull { it.deletedAt == null && it.kind == BookKind.BUSINESS.name }
                if (bizBook != null) {
                    val products = productDao.getAllOnce().filter { it.deletedAt == null && it.bookId == bizBook.id }
                    val prodById = products.associateBy { it.id }
                    val lapisProd = products.firstOrNull { it.name.contains("lapis", ignoreCase = true) }
                    val variants = saleVariantDao.getAllOnce().filter { it.deletedAt == null && it.bookId == bizBook.id }
                    val existingNamesLower = mutableSetOf<String>()

                    for (v in variants) {
                        val low = v.name.trim().lowercase()
                        val prodName = prodById[v.productId]?.name.orEmpty().lowercase()
                        when {
                            low == "setengah loyang" || low.contains("setengah potong") || low.contains("tester") -> {
                                saleVariantDao.upsert(v.copy(deletedAt = now, updatedAt = now))
                            }
                            low.contains("mama-mama") || (low.contains("mama") && low.contains("20x10")) -> {
                                val renamed = "Mama - Setengah Loyang (20x10x4)"
                                saleVariantDao.upsert(v.copy(name = renamed, portionFactor = 1.0, updatedAt = now))
                                existingNamesLower += renamed.lowercase()
                            }
                            low.contains("gym") || low.contains("sbm") || low.contains("temen michael") -> {
                                val renamed = "Temen Michael - Setengah Loyang (20x10x4)"
                                saleVariantDao.upsert(v.copy(name = renamed, portionFactor = 1.0, updatedAt = now))
                                existingNamesLower += renamed.lowercase()
                            }
                            low == "loyang utuh" -> {
                                val renamed = "Full Loyang (20x20x4)"
                                saleVariantDao.upsert(v.copy(name = renamed, portionFactor = 2.0, updatedAt = now))
                                existingNamesLower += renamed.lowercase()
                            }
                            (low == "toples 500g" || low == "toples 500gr") && prodName.contains("nastar") -> {
                                val renamed = "Nastar - Toples 500gr"
                                saleVariantDao.upsert(v.copy(name = renamed, portionFactor = 1.0, updatedAt = now))
                                existingNamesLower += renamed.lowercase()
                            }
                            (low == "toples 500g" || low == "toples 500gr") && prodName.contains("kastengel") -> {
                                val renamed = "Kastengels - Toples 500gr"
                                saleVariantDao.upsert(v.copy(name = renamed, portionFactor = 1.0, updatedAt = now))
                                existingNamesLower += renamed.lowercase()
                            }
                            else -> {
                                existingNamesLower += low
                            }
                        }
                    }
                    if (lapisProd != null) {
                        if ("full loyang (20x20x4)" !in existingNamesLower) {
                            saleVariantDao.upsert(
                                SaleVariantEntity(
                                    id = "var-lapis-utuh",
                                    bookId = bizBook.id,
                                    productId = lapisProd.id,
                                    name = "Full Loyang (20x20x4)",
                                    price = 300_000L,
                                    portionFactor = 2.0,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                        }
                        if ("mama - seperempat loyang (10x10x4)" !in existingNamesLower) {
                            saleVariantDao.upsert(
                                SaleVariantEntity(
                                    id = "var-lapis-mama-seperempat",
                                    bookId = bizBook.id,
                                    productId = lapisProd.id,
                                    name = "Mama - Seperempat Loyang (10x10x4)",
                                    price = 75_000L,
                                    portionFactor = 0.5,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    override suspend fun getDeletedRecords(): List<DeletedRecordSummary> = database.withTransaction {
        val out = mutableListOf<DeletedRecordSummary>()
        materialDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            out += DeletedRecordSummary("materials", it.id, "Bahan: ${it.name}", it.deletedAt!!)
        }
        recipeItemDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            val matName = materialDao.getById(it.materialId)?.name ?: it.materialId
            out += DeletedRecordSummary("recipe_items", it.id, "Resep HPP: $matName (${it.qtyPerBasePortion} ${it.unit})", it.deletedAt!!)
        }
        saleVariantDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            out += DeletedRecordSummary("sale_variants", it.id, "Varian: ${it.name}", it.deletedAt!!)
        }
        categoryDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            out += DeletedRecordSummary("categories", it.id, "Kategori: ${it.name}", it.deletedAt!!)
        }
        walletDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            out += DeletedRecordSummary("wallets", it.id, "Dompet: ${it.name}", it.deletedAt!!)
        }
        partnerDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            out += DeletedRecordSummary("partners", it.id, "Mitra: ${it.name}", it.deletedAt!!)
        }
        bookDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            out += DeletedRecordSummary("books", it.id, "Buku: ${it.name}", it.deletedAt!!)
        }
        out.sortedByDescending { it.deletedAt }
    }

    override suspend fun restoreDeletedRecord(tableName: String, id: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            when (tableName) {
                "materials" -> materialDao.getById(id)?.let { materialDao.upsert(it.copy(deletedAt = null, updatedAt = now)) }
                "recipe_items" -> recipeItemDao.getById(id)?.let { recipeItemDao.upsert(it.copy(deletedAt = null, updatedAt = now)) }
                "sale_variants" -> saleVariantDao.getById(id)?.let { saleVariantDao.upsert(it.copy(deletedAt = null, updatedAt = now)) }
                "categories" -> categoryDao.getById(id)?.let { categoryDao.upsert(it.copy(deletedAt = null, updatedAt = now)) }
                "wallets" -> walletDao.getById(id)?.let { walletDao.upsert(it.copy(deletedAt = null, updatedAt = now)) }
                "partners" -> partnerDao.getById(id)?.let { partnerDao.upsert(it.copy(deletedAt = null, updatedAt = now)) }
                "books" -> bookDao.getById(id)?.let { bookDao.upsert(it.copy(deletedAt = null, updatedAt = now)) }
            }
        }
    }

    override suspend fun restoreAllDeletedMaterialsAndRecipes(): Int = database.withTransaction {
        val now = System.currentTimeMillis()
        var count = 0
        materialDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            materialDao.upsert(it.copy(deletedAt = null, updatedAt = now))
            count++
        }
        recipeItemDao.getAllOnce().filter { it.deletedAt != null }.forEach {
            recipeItemDao.upsert(it.copy(deletedAt = null, updatedAt = now))
            count++
        }
        count
    }

    override suspend fun permanentlyDeleteRecord(tableName: String, id: String) {
        database.withTransaction {
            when (tableName) {
                "materials" -> materialDao.deleteById(id)
                "recipe_items" -> recipeItemDao.deleteById(id)
                "sale_variants" -> saleVariantDao.deleteById(id)
                "categories" -> categoryDao.deleteById(id)
                "wallets" -> walletDao.deleteById(id)
                "partners" -> partnerDao.deleteById(id)
                "books" -> bookDao.deleteById(id)
            }
        }
    }

    override suspend fun permanentlyDeleteAllDeleted(): Int = database.withTransaction {
        var count = 0
        materialDao.getAllOnce().filter { it.deletedAt != null }.forEach { materialDao.deleteById(it.id); count++ }
        recipeItemDao.getAllOnce().filter { it.deletedAt != null }.forEach { recipeItemDao.deleteById(it.id); count++ }
        saleVariantDao.getAllOnce().filter { it.deletedAt != null }.forEach { saleVariantDao.deleteById(it.id); count++ }
        categoryDao.getAllOnce().filter { it.deletedAt != null }.forEach { categoryDao.deleteById(it.id); count++ }
        walletDao.getAllOnce().filter { it.deletedAt != null }.forEach { walletDao.deleteById(it.id); count++ }
        partnerDao.getAllOnce().filter { it.deletedAt != null }.forEach { partnerDao.deleteById(it.id); count++ }
        bookDao.getAllOnce().filter { it.deletedAt != null }.forEach { bookDao.deleteById(it.id); count++ }
        count
    }

    override suspend fun applyDemoBusinessPreset() {
        database.withTransaction {
            clearAllTables()
            insertSeedBundle(SeedData.buildDemoBusinessPreset())
        }
    }

    private suspend fun clearAllTables() {
        purchaseItemDao.deleteAll()
        recipeItemDao.deleteAll()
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
    }

    private suspend fun insertSeedBundle(bundle: KasakuSeedBundle) {
        if (bundle.books.isNotEmpty()) bookDao.upsertAll(bundle.books.map { it.toEntity() })
        if (bundle.wallets.isNotEmpty()) walletDao.upsertAll(bundle.wallets.map { it.toEntity() })
        if (bundle.partners.isNotEmpty()) partnerDao.upsertAll(bundle.partners.map { it.toEntity() })
        if (bundle.categories.isNotEmpty()) categoryDao.upsertAll(bundle.categories.map { it.toEntity() })
        if (bundle.materials.isNotEmpty()) materialDao.upsertAll(bundle.materials.map { it.toEntity() })
        if (bundle.products.isNotEmpty()) productDao.upsertAll(bundle.products.map { it.toEntity() })
        if (bundle.saleVariants.isNotEmpty()) saleVariantDao.upsertAll(bundle.saleVariants.map { it.toEntity() })
        if (bundle.transactions.isNotEmpty()) transactionDao.upsertAll(bundle.transactions.map { it.toEntity() })
        if (bundle.purchaseItems.isNotEmpty()) purchaseItemDao.upsertAll(bundle.purchaseItems.map { it.toEntity() })
        if (bundle.orders.isNotEmpty()) orderDao.upsertAll(bundle.orders.map { it.toEntity() })
    }
}
