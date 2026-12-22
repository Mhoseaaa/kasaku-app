package id.kasaku.app.data.backup

import id.kasaku.app.data.local.BookDao
import id.kasaku.app.data.local.BookEntity
import id.kasaku.app.data.local.CategoryDao
import id.kasaku.app.data.local.CategoryEntity
import id.kasaku.app.data.local.MaterialDao
import id.kasaku.app.data.local.MaterialEntity
import id.kasaku.app.data.local.NotificationLogDao
import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.local.OrderDao
import id.kasaku.app.data.local.OrderEntity
import id.kasaku.app.data.local.PartnerDao
import id.kasaku.app.data.local.PartnerEntity
import id.kasaku.app.data.local.ProductDao
import id.kasaku.app.data.local.ProductEntity
import id.kasaku.app.data.local.PurchaseItemDao
import id.kasaku.app.data.local.PurchaseItemEntity
import id.kasaku.app.data.local.SaleVariantDao
import id.kasaku.app.data.local.SaleVariantEntity
import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.local.SyncStateDao
import id.kasaku.app.data.local.SyncStateEntity
import id.kasaku.app.data.local.TransactionDao
import id.kasaku.app.data.local.TransactionEntity
import id.kasaku.app.data.local.WalletDao
import id.kasaku.app.data.local.WalletEntity
import id.kasaku.app.data.local.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupServiceTest {

    @Test
    fun codecEncodeDecodeRoundTrip_preservesEveryRupiahAndEntityVerbatim() {
        val codec: BackupCodec = JsonBackupCodec()
        val snapshot = richSampleSnapshot()

        val encoded = codec.encode(snapshot)
        val decodedResult = codec.decode(encoded)

        assertTrue("Expected decode to succeed, got $decodedResult", decodedResult.isSuccess)
        assertEquals(snapshot, decodedResult.getOrThrow())
    }

    @Test
    fun codecEncodeDecodeRoundTrip_userDec18PresetPreservesAllRupiahAmounts() {
        val codec: BackupCodec = JsonBackupCodec()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = 1_797_552_000_000L)
        val snapshot = BackupSnapshot(
            schemaVersion = BackupSnapshot.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = 1_797_600_000_000L,
            appVersion = "0.1.0",
            books = preset.books.map { it.toEntity() },
            wallets = preset.wallets.map { it.toEntity() },
            partners = preset.partners.map { it.toEntity() },
            categories = preset.categories.map { it.toEntity() },
            transactions = preset.transactions.map { it.toEntity() },
            purchaseItems = preset.purchaseItems.map { it.toEntity() },
            materials = preset.materials.map { it.toEntity() },
            products = preset.products.map { it.toEntity() },
            variants = preset.saleVariants.map { it.toEntity() },
            orders = preset.orders.map { it.toEntity() },
        )

        val encoded = codec.encode(snapshot)
        val decoded = codec.decode(encoded).getOrThrow()

        assertEquals(snapshot, decoded)
    }

    @Test
    fun restoreFromJson_malformedJson_returnsInvalidJsonWithoutTouchingDatabase() = runTest {
        val harness = FakeBackupDatabaseHarness()
        val existingBook = BookEntity(
            id = "existing-book",
            name = "Existing",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        harness.state.books["existing-book"] = existingBook

        val malformedInputs = listOf("", "   ", "{not-json", "[1,2,3]", "null")
        for (badJson in malformedInputs) {
            val result = harness.service.restoreFromJson(badJson)
            assertTrue("Expected Failure for '$badJson', got $result", result is BackupResult.Failure)
            val failure = result as BackupResult.Failure
            assertEquals(BackupError.INVALID_JSON, failure.code)
        }

        assertEquals(0, harness.txRunner.runCount)
        assertEquals(0, harness.deleteAllCallCount)
        assertEquals(mapOf("existing-book" to existingBook), harness.state.books)
    }

    @Test
    fun restoreFromJson_unsupportedSchemaVersion_returnsUnsupportedVersionWithoutTouchingDatabase() = runTest {
        val harness = FakeBackupDatabaseHarness()
        val existingBook = BookEntity(
            id = "existing-book",
            name = "Existing",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        harness.state.books["existing-book"] = existingBook

        val base = richSampleSnapshot()
        for (badVersion in listOf(-1, 0, 2, 99)) {
            val json = harness.codec.encode(base.copy(schemaVersion = badVersion))
            val result = harness.service.restoreFromJson(json)
            assertTrue("Expected Failure for version $badVersion", result is BackupResult.Failure)
            val failure = result as BackupResult.Failure
            assertEquals(BackupError.UNSUPPORTED_VERSION, failure.code)
        }

        assertEquals(0, harness.txRunner.runCount)
        assertEquals(0, harness.deleteAllCallCount)
        assertEquals(mapOf("existing-book" to existingBook), harness.state.books)
    }

    @Test
    fun restoreFromJson_emptyBooksList_returnsInvalidDataWithoutTouchingDatabase() = runTest {
        val harness = FakeBackupDatabaseHarness()
        val existingBook = BookEntity(
            id = "existing-book",
            name = "Existing",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        harness.state.books["existing-book"] = existingBook

        val emptyBooksSnapshot = richSampleSnapshot().copy(books = emptyList())
        val json = harness.codec.encode(emptyBooksSnapshot)

        val result = harness.service.restoreFromJson(json)

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.INVALID_DATA, (result as BackupResult.Failure).code)
        assertEquals(0, harness.txRunner.runCount)
        assertEquals(0, harness.deleteAllCallCount)
        assertEquals(mapOf("existing-book" to existingBook), harness.state.books)
    }

    @Test
    fun restoreFromJson_allBooksDeleted_returnsInvalidDataWithoutTouchingDatabase() = runTest {
        val harness = FakeBackupDatabaseHarness()
        val existingBook = BookEntity(
            id = "existing-book",
            name = "Existing",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        harness.state.books["existing-book"] = existingBook

        val allDeletedBooksSnapshot = richSampleSnapshot().let { snap ->
            snap.copy(books = snap.books.map { it.copy(deletedAt = 999_999L) })
        }
        val json = harness.codec.encode(allDeletedBooksSnapshot)

        val result = harness.service.restoreFromJson(json)

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.INVALID_DATA, (result as BackupResult.Failure).code)
        assertEquals(0, harness.txRunner.runCount)
        assertEquals(0, harness.deleteAllCallCount)
        assertEquals(mapOf("existing-book" to existingBook), harness.state.books)
    }

    @Test
    fun restoreFromJson_invalidEnumInEntity_returnsInvalidDataWithoutTouchingDatabase() = runTest {
        val harness = FakeBackupDatabaseHarness()
        val existingBook = BookEntity(
            id = "existing-book",
            name = "Existing",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        harness.state.books["existing-book"] = existingBook

        val invalidSnapshot = richSampleSnapshot().let { snap ->
            snap.copy(books = snap.books.map { it.copy(kind = "UNKNOWN_KIND") })
        }
        val json = harness.codec.encode(invalidSnapshot)

        val result = harness.service.restoreFromJson(json)

        assertTrue(result is BackupResult.Failure)
        assertEquals(BackupError.INVALID_DATA, (result as BackupResult.Failure).code)
        assertEquals(0, harness.txRunner.runCount)
        assertEquals(0, harness.deleteAllCallCount)
        assertEquals(mapOf("existing-book" to existingBook), harness.state.books)
    }

    @Test
    fun restoreFromJson_blankOrDuplicateIds_returnsInvalidDataWithoutTouchingDatabase() = runTest {
        val harness = FakeBackupDatabaseHarness()
        val existingBook = BookEntity(
            id = "existing-book",
            name = "Existing",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        harness.state.books["existing-book"] = existingBook

        val base = richSampleSnapshot()
        val blankIdSnap = base.copy(
            wallets = listOf(base.wallets.first().copy(id = "   ")),
        )
        val duplicateIdSnap = base.copy(
            books = listOf(base.books.first(), base.books.first()),
        )

        for (bad in listOf(blankIdSnap, duplicateIdSnap)) {
            val result = harness.service.restoreFromJson(harness.codec.encode(bad))
            assertTrue(result is BackupResult.Failure)
            assertEquals(BackupError.INVALID_DATA, (result as BackupResult.Failure).code)
        }

        assertEquals(0, harness.txRunner.runCount)
        assertEquals(0, harness.deleteAllCallCount)
        assertEquals(mapOf("existing-book" to existingBook), harness.state.books)
    }

    @Test
    fun restoreFromJson_validSnapshot_replacesAllTablesAtomicallyInsideTransaction() = runTest {
        val harness = FakeBackupDatabaseHarness()
        // Pre-populate stale rows across tables that should be wiped cleanly
        harness.state.books["stale-book"] = BookEntity(
            id = "stale-book",
            name = "Stale",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        harness.state.wallets["stale-wallet"] = WalletEntity(
            id = "stale-wallet",
            bookId = "stale-book",
            name = "Stale Wallet",
            openingBalance = 99_999L,
            openingDateEpochDay = 20_000L,
        )
        harness.state.transactions["stale-tx"] = TransactionEntity(
            id = "stale-tx",
            type = "EXPENSE",
            status = "CONFIRMED",
            source = "MANUAL",
            walletId = "stale-wallet",
            bookId = "stale-book",
            amount = 50_000L,
            occurredAtMillis = 1_700_000_000_000L,
            capitalEffect = "NONE",
        )
        harness.state.syncStates["books" to "stale-book"] = SyncStateEntity(
            tableName = "books",
            rowId = "stale-book",
            baseHash = "abc",
            baseJson = "{}",
            lastSyncedAt = 1L,
        )
        harness.state.notificationLogs["stale-notif"] = NotificationLogEntity(
            id = "stale-notif",
            packageName = "com.bank",
            postedAtMillis = 1L,
            title = "Old",
            text = "Old",
        )

        val snapshot = richSampleSnapshot()
        val json = harness.codec.encode(snapshot)

        val result = harness.service.restoreFromJson(json)

        assertTrue("Expected Success, got $result", result is BackupResult.Success)
        val counts = (result as BackupResult.Success).counts
        assertEquals(snapshot.books.size, counts.books)
        assertEquals(snapshot.wallets.size, counts.wallets)
        assertEquals(snapshot.partners.size, counts.partners)
        assertEquals(snapshot.categories.size, counts.categories)
        assertEquals(snapshot.transactions.size, counts.transactions)
        assertEquals(snapshot.purchaseItems.size, counts.purchaseItems)
        assertEquals(snapshot.materials.size, counts.materials)
        assertEquals(snapshot.products.size, counts.products)
        assertEquals(snapshot.variants.size, counts.variants)
        assertEquals(snapshot.orders.size, counts.orders)

        assertEquals(1, harness.txRunner.runCount)
        assertEquals(1, harness.txRunner.committedCount)
        assertEquals(0, harness.txRunner.rolledBackCount)
        assertTrue(
            "All DB writes/deletes must execute inside transaction, outside=${harness.operationsOutsideTransaction}",
            harness.operationsOutsideTransaction.isEmpty(),
        )

        // Stale data wiped and new data + tombstones restored verbatim
        assertEquals(snapshot.books.associateBy { it.id }, harness.state.books)
        assertEquals(snapshot.wallets.associateBy { it.id }, harness.state.wallets)
        assertEquals(snapshot.partners.associateBy { it.id }, harness.state.partners)
        assertEquals(snapshot.categories.associateBy { it.id }, harness.state.categories)
        assertEquals(snapshot.transactions.associateBy { it.id }, harness.state.transactions)
        assertEquals(snapshot.purchaseItems.associateBy { it.id }, harness.state.purchaseItems)
        assertEquals(snapshot.materials.associateBy { it.id }, harness.state.materials)
        assertEquals(snapshot.products.associateBy { it.id }, harness.state.products)
        assertEquals(snapshot.variants.associateBy { it.id }, harness.state.variants)
        assertEquals(snapshot.orders.associateBy { it.id }, harness.state.orders)
        assertEquals(
            snapshot.syncStates.associateBy { it.tableName to it.rowId },
            harness.state.syncStates,
        )
        assertEquals(
            snapshot.notificationLogs.associateBy { it.id },
            harness.state.notificationLogs,
        )
    }

    @Test
    fun restoreFromJson_failureMidTransaction_rollsBackAndPreservesExistingState() = runTest {
        val harness = FakeBackupDatabaseHarness()
        val originalBook = BookEntity(
            id = "orig-book",
            name = "Original",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )
        val originalWallet = WalletEntity(
            id = "orig-wallet",
            bookId = "orig-book",
            name = "Original Tunai",
            openingBalance = 250_000L,
            openingDateEpochDay = 20_805L,
        )
        harness.state.books["orig-book"] = originalBook
        harness.state.wallets["orig-wallet"] = originalWallet

        harness.throwOnOrderUpsert = IllegalStateException("Simulated SQLite write error")

        val json = harness.codec.encode(richSampleSnapshot())
        val result = harness.service.restoreFromJson(json)

        assertTrue("Expected Failure on mid-transaction exception, got $result", result is BackupResult.Failure)
        assertEquals(BackupError.IO_ERROR, (result as BackupResult.Failure).code)
        assertEquals(1, harness.txRunner.runCount)
        assertEquals(0, harness.txRunner.committedCount)
        assertEquals(1, harness.txRunner.rolledBackCount)

        // Original database state must remain completely intact after rollback
        assertEquals(mapOf("orig-book" to originalBook), harness.state.books)
        assertEquals(mapOf("orig-wallet" to originalWallet), harness.state.wallets)
    }

    @Test
    fun exportToJson_thenRestoreFromJson_roundTripsDatabaseInsideTransactions() = runTest {
        val harness = FakeBackupDatabaseHarness(fixedNowMillis = 1_797_611_111_000L)
        val source = richSampleSnapshot().copy(exportedAtMillis = 1_797_611_111_000L)
        harness.loadSnapshot(source)

        val exportedJson = harness.service.exportToJson()

        // Wipe state in harness and put dummy data
        harness.state.clear()
        harness.state.books["dummy"] = BookEntity(
            id = "dummy",
            name = "Dummy",
            kind = "PERSONAL",
            hppPricePolicy = "LATEST",
        )

        val restoreResult = harness.service.restoreFromJson(exportedJson)
        assertTrue(restoreResult is BackupResult.Success)
        assertEquals(2, harness.txRunner.runCount) // 1 for export, 1 for restore
        assertEquals(2, harness.txRunner.committedCount)

        assertEquals(source.books.associateBy { it.id }, harness.state.books)
        assertEquals(source.transactions.associateBy { it.id }, harness.state.transactions)
        assertEquals(source.orders.associateBy { it.id }, harness.state.orders)
    }

    private fun richSampleSnapshot(): BackupSnapshot = BackupSnapshot(
        schemaVersion = BackupSnapshot.CURRENT_SCHEMA_VERSION,
        exportedAtMillis = 1_797_600_000_000L,
        appVersion = "0.1.0",
        books = listOf(
            BookEntity(
                id = "book-personal",
                name = "Pribadi",
                kind = "PERSONAL",
                syncSheetId = null,
                hppPricePolicy = "LATEST",
                createdAt = 100L,
                updatedAt = 200L,
                deletedAt = null,
            ),
            BookEntity(
                id = "book-business",
                name = "Usaha Demo",
                kind = "BUSINESS",
                syncSheetId = "sheet-123",
                hppPricePolicy = "AVERAGE",
                createdAt = 101L,
                updatedAt = 201L,
                deletedAt = null,
            ),
        ),
        wallets = listOf(
            WalletEntity(
                id = "wallet-bca",
                bookId = "book-business",
                name = "BCA Usaha",
                bankLabel = "BCA",
                accountMask = "4321",
                openingBalance = 0L,
                openingDateEpochDay = 20_805L,
                isArchived = false,
                createdAt = 102L,
                updatedAt = 202L,
                deletedAt = null,
            ),
        ),
        partners = listOf(
            PartnerEntity(
                id = "partner-self",
                bookId = "book-business",
                name = "User",
                shareBps = 5_000,
                isSelf = true,
                openingCapital = 567_900L,
                createdAt = 103L,
                updatedAt = 203L,
                deletedAt = null,
            ),
            PartnerEntity(
                id = "partner-other",
                bookId = "book-business",
                name = "Partner",
                shareBps = 5_000,
                isSelf = false,
                openingCapital = 567_900L,
                createdAt = 104L,
                updatedAt = 204L,
                deletedAt = null,
            ),
        ),
        categories = listOf(
            CategoryEntity(
                id = "cat-bahan",
                bookKind = "BUSINESS",
                name = "Bahan Baku",
                iconKey = "bag",
                colorKey = "coral",
                sortOrder = 1,
                isArchived = false,
                createdAt = 105L,
                updatedAt = 205L,
                deletedAt = null,
            ),
        ),
        transactions = listOf(
            TransactionEntity(
                id = "tx-modal",
                type = "TRANSFER",
                status = "CONFIRMED",
                source = "MANUAL",
                sourceRef = null,
                walletId = "wallet-bca",
                toWalletId = "wallet-bca",
                bookId = "book-business",
                amount = 877_000L,
                occurredAtMillis = 1_797_570_000_000L,
                merchant = "Setoran Modal",
                note = "Modal awal",
                categoryId = null,
                capitalEffect = "CAPITAL_IN",
                partnerId = "partner-self",
                orderId = null,
                isHistorical = false,
                aiConfidence = null,
                rawText = null,
                createdAt = 106L,
                updatedAt = 206L,
                deletedAt = null,
            ),
            TransactionEntity(
                id = "tx-deleted-tombstone",
                type = "EXPENSE",
                status = "DRAFT",
                source = "NOTIFICATION",
                sourceRef = "notif:123",
                walletId = "wallet-bca",
                toWalletId = null,
                bookId = "book-business",
                amount = 12_345L,
                occurredAtMillis = 1_797_571_000_000L,
                merchant = "Toko A",
                note = "Hapus",
                categoryId = "cat-bahan",
                capitalEffect = "NONE",
                partnerId = null,
                orderId = null,
                isHistorical = false,
                aiConfidence = 0.875f,
                rawText = "Debit Rp12.345",
                createdAt = 107L,
                updatedAt = 207L,
                deletedAt = 307L,
            ),
        ),
        purchaseItems = listOf(
            PurchaseItemEntity(
                id = "pi-1",
                transactionId = "tx-deleted-tombstone",
                materialId = "mat-butter",
                nameRaw = "Mentega 250g",
                qtyLabel = "2 pcs",
                contentQty = 500.0,
                contentUnit = "gram",
                price = 84_000L,
                createdAt = 108L,
                updatedAt = 208L,
                deletedAt = 307L,
            ),
        ),
        materials = listOf(
            MaterialEntity(
                id = "mat-butter",
                bookId = "book-business",
                name = "Mentega",
                kind = "INGREDIENT",
                baseUnit = "gram",
                aliasesJson = """["butter","wysman"]""",
                lowStockThreshold = 250.5,
                createdAt = 109L,
                updatedAt = 209L,
                deletedAt = null,
            ),
        ),
        products = listOf(
            ProductEntity(
                id = "prod-lapis",
                bookId = "book-business",
                name = "Produk Demo",
                createdAt = 110L,
                updatedAt = 210L,
                deletedAt = null,
            ),
        ),
        variants = listOf(
            SaleVariantEntity(
                id = "var-lapis-utuh",
                bookId = "book-business",
                productId = "prod-lapis",
                name = "Loyang Utuh",
                price = 185_000L,
                portionFactor = 1.0,
                createdAt = 111L,
                updatedAt = 211L,
                deletedAt = null,
            ),
        ),
        orders = listOf(
            OrderEntity(
                id = "order-1",
                bookId = "book-business",
                occurredAtMillis = 1_797_580_000_000L,
                buyer = "Ibu Sari",
                variantId = "var-lapis-utuh",
                qty = 2,
                unitPrice = 185_000L,
                isPaid = true,
                paidTransactionId = "tx-modal",
                note = "Kirim pagi",
                createdAt = 112L,
                updatedAt = 212L,
                deletedAt = null,
            ),
        ),
        syncStates = listOf(
            SyncStateEntity(
                tableName = "transactions",
                rowId = "tx-modal",
                baseHash = "sha256-xyz",
                baseJson = """{"id":"tx-modal"}""",
                lastSyncedAt = 1_797_590_000_000L,
            ),
        ),
        notificationLogs = listOf(
            NotificationLogEntity(
                id = "notif-1",
                packageName = "com.bca.mybca",
                postedAtMillis = 1_797_571_000_000L,
                title = "Transaksi Berhasil",
                text = "Rp12.345 di Toko A",
                parsedTxId = "tx-deleted-tombstone",
                ignoredReason = null,
            ),
        ),
    )

    private class FakeDatabaseState {
        val books = linkedMapOf<String, BookEntity>()
        val wallets = linkedMapOf<String, WalletEntity>()
        val partners = linkedMapOf<String, PartnerEntity>()
        val categories = linkedMapOf<String, CategoryEntity>()
        val transactions = linkedMapOf<String, TransactionEntity>()
        val purchaseItems = linkedMapOf<String, PurchaseItemEntity>()
        val materials = linkedMapOf<String, MaterialEntity>()
        val products = linkedMapOf<String, ProductEntity>()
        val variants = linkedMapOf<String, SaleVariantEntity>()
        val orders = linkedMapOf<String, OrderEntity>()
        val syncStates = linkedMapOf<Pair<String, String>, SyncStateEntity>()
        val notificationLogs = linkedMapOf<String, NotificationLogEntity>()

        fun clear() {
            books.clear()
            wallets.clear()
            partners.clear()
            categories.clear()
            transactions.clear()
            purchaseItems.clear()
            materials.clear()
            products.clear()
            variants.clear()
            orders.clear()
            syncStates.clear()
            notificationLogs.clear()
        }

        fun snapshotCopy(): SnapshotMaps = SnapshotMaps(
            books = books.toMap(),
            wallets = wallets.toMap(),
            partners = partners.toMap(),
            categories = categories.toMap(),
            transactions = transactions.toMap(),
            purchaseItems = purchaseItems.toMap(),
            materials = materials.toMap(),
            products = products.toMap(),
            variants = variants.toMap(),
            orders = orders.toMap(),
            syncStates = syncStates.toMap(),
            notificationLogs = notificationLogs.toMap(),
        )

        fun restoreCopy(copy: SnapshotMaps) {
            clear()
            books.putAll(copy.books)
            wallets.putAll(copy.wallets)
            partners.putAll(copy.partners)
            categories.putAll(copy.categories)
            transactions.putAll(copy.transactions)
            purchaseItems.putAll(copy.purchaseItems)
            materials.putAll(copy.materials)
            products.putAll(copy.products)
            variants.putAll(copy.variants)
            orders.putAll(copy.orders)
            syncStates.putAll(copy.syncStates)
            notificationLogs.putAll(copy.notificationLogs)
        }

        data class SnapshotMaps(
            val books: Map<String, BookEntity>,
            val wallets: Map<String, WalletEntity>,
            val partners: Map<String, PartnerEntity>,
            val categories: Map<String, CategoryEntity>,
            val transactions: Map<String, TransactionEntity>,
            val purchaseItems: Map<String, PurchaseItemEntity>,
            val materials: Map<String, MaterialEntity>,
            val products: Map<String, ProductEntity>,
            val variants: Map<String, SaleVariantEntity>,
            val orders: Map<String, OrderEntity>,
            val syncStates: Map<Pair<String, String>, SyncStateEntity>,
            val notificationLogs: Map<String, NotificationLogEntity>,
        )
    }

    private class FakeTransactionRunner(
        private val state: FakeDatabaseState,
    ) : BackupTransactionRunner {
        var inTransaction: Boolean = false
            private set
        var runCount: Int = 0
            private set
        var committedCount: Int = 0
            private set
        var rolledBackCount: Int = 0
            private set

        override suspend fun <T> runInTransaction(block: suspend () -> T): T {
            runCount++
            val before = state.snapshotCopy()
            inTransaction = true
            return try {
                val result = block()
                committedCount++
                result
            } catch (t: Throwable) {
                state.restoreCopy(before)
                rolledBackCount++
                throw t
            } finally {
                inTransaction = false
            }
        }
    }

    private class FakeBackupDatabaseHarness(
        fixedNowMillis: Long = 1_797_600_000_000L,
    ) {
        val state = FakeDatabaseState()
        val txRunner = FakeTransactionRunner(state)
        val codec: BackupCodec = JsonBackupCodec()
        val operationsOutsideTransaction = mutableListOf<String>()
        var deleteAllCallCount = 0
        var throwOnOrderUpsert: Throwable? = null

        private fun recordOp(op: String) {
            if (!txRunner.inTransaction) {
                operationsOutsideTransaction += op
            }
        }

        private fun recordDelete(table: String) {
            deleteAllCallCount++
            recordOp("delete:$table")
        }

        val bookDao = object : BookDao {
            override fun observeActive(): Flow<List<BookEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<BookEntity> {
                recordOp("read:books")
                return state.books.values.toList()
            }
            override suspend fun getById(id: String): BookEntity? = state.books[id]
            override suspend fun countAll(): Int = state.books.size
            override suspend fun upsert(entity: BookEntity) { state.books[entity.id] = entity }
            override suspend fun upsertAll(entities: List<BookEntity>) {
                recordOp("upsert:books")
                entities.forEach { state.books[it.id] = it }
            }
            override suspend fun deleteById(id: String) { state.books.remove(id) }
            override suspend fun deleteAll() {
                recordDelete("books")
                state.books.clear()
            }
        }

        val walletDao = object : WalletDao {
            override fun observeActive(): Flow<List<WalletEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<WalletEntity> {
                recordOp("read:wallets")
                return state.wallets.values.toList()
            }
            override suspend fun getById(id: String): WalletEntity? = state.wallets[id]
            override suspend fun upsert(entity: WalletEntity) { state.wallets[entity.id] = entity }
            override suspend fun upsertAll(entities: List<WalletEntity>) {
                recordOp("upsert:wallets")
                entities.forEach { state.wallets[it.id] = it }
            }
            override suspend fun deleteById(id: String) { state.wallets.remove(id) }
            override suspend fun deleteAll() {
                recordDelete("wallets")
                state.wallets.clear()
            }
        }

        val partnerDao = object : PartnerDao {
            override fun observeActive(): Flow<List<PartnerEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<PartnerEntity> {
                recordOp("read:partners")
                return state.partners.values.toList()
            }
            override suspend fun getById(id: String): PartnerEntity? = state.partners[id]
            override suspend fun upsert(entity: PartnerEntity) { state.partners[entity.id] = entity }
            override suspend fun upsertAll(entities: List<PartnerEntity>) {
                recordOp("upsert:partners")
                entities.forEach { state.partners[it.id] = it }
            }
            override suspend fun deleteById(id: String) { state.partners.remove(id) }
            override suspend fun deleteAll() {
                recordDelete("partners")
                state.partners.clear()
            }
        }

        val categoryDao = object : CategoryDao {
            override fun observeActive(): Flow<List<CategoryEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<CategoryEntity> {
                recordOp("read:categories")
                return state.categories.values.toList()
            }
            override suspend fun getById(id: String): CategoryEntity? = state.categories[id]
            override suspend fun upsert(entity: CategoryEntity) { state.categories[entity.id] = entity }
            override suspend fun upsertAll(entities: List<CategoryEntity>) {
                recordOp("upsert:categories")
                entities.forEach { state.categories[it.id] = it }
            }
            override suspend fun deleteById(id: String) { state.categories.remove(id) }
            override suspend fun deleteAll() {
                recordDelete("categories")
                state.categories.clear()
            }
        }

        val transactionDao = object : TransactionDao {
            override fun observeActive(): Flow<List<TransactionEntity>> = MutableStateFlow(emptyList())
            override fun observeAllIncludingDeleted(): Flow<List<TransactionEntity>> = MutableStateFlow(emptyList())
            override fun observeDraftCount(): Flow<Int> = MutableStateFlow(0)
            override suspend fun getAllOnce(): List<TransactionEntity> {
                recordOp("read:transactions")
                return state.transactions.values.toList()
            }
            override suspend fun getById(id: String): TransactionEntity? = state.transactions[id]
            override suspend fun existsBySourceRef(sourceRef: String): Boolean =
                state.transactions.values.any { it.sourceRef == sourceRef && it.deletedAt == null }
            override suspend fun upsert(entity: TransactionEntity) { state.transactions[entity.id] = entity }
            override suspend fun upsertAll(entities: List<TransactionEntity>) {
                recordOp("upsert:transactions")
                entities.forEach { state.transactions[it.id] = it }
            }
            override suspend fun softDelete(id: String, deletedAt: Long) {}
            override suspend fun deleteAll() {
                recordDelete("transactions")
                state.transactions.clear()
            }
        }

        val purchaseItemDao = object : PurchaseItemDao {
            override fun observeActive(): Flow<List<PurchaseItemEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<PurchaseItemEntity> {
                recordOp("read:purchase_items")
                return state.purchaseItems.values.toList()
            }
            override suspend fun getActiveByTransactionId(transactionId: String): List<PurchaseItemEntity> = emptyList()
            override suspend fun upsert(entity: PurchaseItemEntity) { state.purchaseItems[entity.id] = entity }
            override suspend fun upsertAll(entities: List<PurchaseItemEntity>) {
                recordOp("upsert:purchase_items")
                entities.forEach { state.purchaseItems[it.id] = it }
            }
            override suspend fun softDeleteByTransactionId(transactionId: String, deletedAt: Long) {}
            override suspend fun deleteByTransactionId(transactionId: String) {}
            override suspend fun deleteAll() {
                recordDelete("purchase_items")
                state.purchaseItems.clear()
            }
        }

        val materialDao = object : MaterialDao {
            override fun observeActive(): Flow<List<MaterialEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<MaterialEntity> {
                recordOp("read:materials")
                return state.materials.values.toList()
            }
            override suspend fun getById(id: String): MaterialEntity? = state.materials[id]
            override suspend fun upsert(entity: MaterialEntity) { state.materials[entity.id] = entity }
            override suspend fun upsertAll(entities: List<MaterialEntity>) {
                recordOp("upsert:materials")
                entities.forEach { state.materials[it.id] = it }
            }
            override suspend fun softDelete(id: String, deletedAt: Long) {
                state.materials[id]?.let { state.materials[id] = it.copy(deletedAt = deletedAt, updatedAt = deletedAt) }
            }
            override suspend fun deleteById(id: String) { state.materials.remove(id) }
            override suspend fun deleteAll() {
                recordDelete("materials")
                state.materials.clear()
            }
        }

        val productDao = object : ProductDao {
            override fun observeActive(): Flow<List<ProductEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<ProductEntity> {
                recordOp("read:products")
                return state.products.values.toList()
            }
            override suspend fun getById(id: String): ProductEntity? = state.products[id]
            override suspend fun upsert(entity: ProductEntity) { state.products[entity.id] = entity }
            override suspend fun upsertAll(entities: List<ProductEntity>) {
                recordOp("upsert:products")
                entities.forEach { state.products[it.id] = it }
            }
            override suspend fun softDelete(id: String, deletedAt: Long) {
                state.products[id]?.let { state.products[id] = it.copy(deletedAt = deletedAt, updatedAt = deletedAt) }
            }
            override suspend fun deleteById(id: String) { state.products.remove(id) }
            override suspend fun deleteAll() {
                recordDelete("products")
                state.products.clear()
            }
        }

        val saleVariantDao = object : SaleVariantDao {
            override fun observeActive(): Flow<List<SaleVariantEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<SaleVariantEntity> {
                recordOp("read:sale_variants")
                return state.variants.values.toList()
            }
            override suspend fun getById(id: String): SaleVariantEntity? = state.variants[id]
            override suspend fun upsert(entity: SaleVariantEntity) { state.variants[entity.id] = entity }
            override suspend fun upsertAll(entities: List<SaleVariantEntity>) {
                recordOp("upsert:sale_variants")
                entities.forEach { state.variants[it.id] = it }
            }
            override suspend fun deleteById(id: String) { state.variants.remove(id) }
            override suspend fun deleteAll() {
                recordDelete("sale_variants")
                state.variants.clear()
            }
        }

        val orderDao = object : OrderDao {
            override fun observeActive(): Flow<List<OrderEntity>> = MutableStateFlow(emptyList())
            override suspend fun getAllOnce(): List<OrderEntity> {
                recordOp("read:orders")
                return state.orders.values.toList()
            }
            override suspend fun getById(id: String): OrderEntity? = state.orders[id]
            override suspend fun upsert(entity: OrderEntity) { state.orders[entity.id] = entity }
            override suspend fun upsertAll(entities: List<OrderEntity>) {
                recordOp("upsert:orders")
                throwOnOrderUpsert?.let { throw it }
                entities.forEach { state.orders[it.id] = it }
            }
            override suspend fun softDelete(id: String, deletedAt: Long) {}
            override suspend fun deleteAll() {
                recordDelete("orders")
                state.orders.clear()
            }
        }

        val syncStateDao = object : SyncStateDao {
            override suspend fun getAllOnce(): List<SyncStateEntity> {
                recordOp("read:sync_state")
                return state.syncStates.values.toList()
            }
            override suspend fun upsert(entity: SyncStateEntity) {
                state.syncStates[entity.tableName to entity.rowId] = entity
            }
            override suspend fun upsertAll(entities: List<SyncStateEntity>) {
                recordOp("upsert:sync_state")
                entities.forEach { state.syncStates[it.tableName to it.rowId] = it }
            }
            override suspend fun deleteAll() {
                recordDelete("sync_state")
                state.syncStates.clear()
            }
        }

        val notificationLogDao = object : NotificationLogDao {
            override suspend fun getAllOnce(): List<NotificationLogEntity> {
                recordOp("read:notification_logs")
                return state.notificationLogs.values.toList()
            }
            override fun observeRecent(limit: Int): Flow<List<NotificationLogEntity>> =
                MutableStateFlow(state.notificationLogs.values.sortedByDescending { it.postedAtMillis }.take(limit))
            override suspend fun upsert(entity: NotificationLogEntity) {
                state.notificationLogs[entity.id] = entity
            }
            override suspend fun upsertAll(entities: List<NotificationLogEntity>) {
                recordOp("upsert:notification_logs")
                entities.forEach { state.notificationLogs[it.id] = it }
            }
            override suspend fun deleteOlderThan(cutoffMillis: Long) {
                state.notificationLogs.entries.removeIf { it.value.postedAtMillis < cutoffMillis }
            }
            override suspend fun deleteAll() {
                recordDelete("notification_logs")
                state.notificationLogs.clear()
            }
        }

        val service = BackupService(
            codec = codec,
            transactionRunner = txRunner,
            bookDao = bookDao,
            walletDao = walletDao,
            partnerDao = partnerDao,
            categoryDao = categoryDao,
            transactionDao = transactionDao,
            purchaseItemDao = purchaseItemDao,
            materialDao = materialDao,
            productDao = productDao,
            saleVariantDao = saleVariantDao,
            orderDao = orderDao,
            syncStateDao = syncStateDao,
            notificationLogDao = notificationLogDao,
            nowMillis = { fixedNowMillis },
        )

        fun loadSnapshot(snapshot: BackupSnapshot) {
            state.clear()
            snapshot.books.forEach { state.books[it.id] = it }
            snapshot.wallets.forEach { state.wallets[it.id] = it }
            snapshot.partners.forEach { state.partners[it.id] = it }
            snapshot.categories.forEach { state.categories[it.id] = it }
            snapshot.transactions.forEach { state.transactions[it.id] = it }
            snapshot.purchaseItems.forEach { state.purchaseItems[it.id] = it }
            snapshot.materials.forEach { state.materials[it.id] = it }
            snapshot.products.forEach { state.products[it.id] = it }
            snapshot.variants.forEach { state.variants[it.id] = it }
            snapshot.orders.forEach { state.orders[it.id] = it }
            snapshot.syncStates.forEach { state.syncStates[it.tableName to it.rowId] = it }
            snapshot.notificationLogs.forEach { state.notificationLogs[it.id] = it }
        }
    }
}
