package id.kasaku.app.sync

import id.kasaku.app.data.local.BookEntity
import id.kasaku.app.data.local.MaterialEntity
import id.kasaku.app.data.local.OrderEntity
import id.kasaku.app.data.local.PartnerEntity
import id.kasaku.app.data.local.ProductEntity
import id.kasaku.app.data.local.PurchaseItemEntity
import id.kasaku.app.data.local.RecipeItemEntity
import id.kasaku.app.data.local.SaleVariantEntity
import id.kasaku.app.data.local.SyncStateEntity
import id.kasaku.app.data.local.TransactionEntity
import id.kasaku.app.data.local.WalletEntity
import id.kasaku.app.domain.model.MaterialKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreeWaySyncMergerTest {

    @Test
    fun merge_handlesPushPullConvergedAndLwwConflict() {
        val unchanged = SyncTableRow("orders", "o-same", updatedAt = 100L, payloadJson = """{"qty":1}""")
        val unchangedBase = SyncStateEntity(
            tableName = "orders",
            rowId = "o-same",
            baseHash = ThreeWaySyncMerger.canonicalHash(unchanged),
            baseJson = unchanged.payloadJson,
            lastSyncedAt = 90L,
        )

        val localOnly = SyncTableRow("orders", "o-local-new", updatedAt = 200L, payloadJson = """{"qty":2}""")
        val remoteOnly = SyncTableRow("orders", "o-remote-new", updatedAt = 210L, payloadJson = """{"qty":3}""")

        val baseMod = SyncTableRow("orders", "o-conflict", updatedAt = 100L, payloadJson = """{"qty":1}""")
        val conflictBase = SyncStateEntity(
            tableName = "orders",
            rowId = "o-conflict",
            baseHash = ThreeWaySyncMerger.canonicalHash(baseMod),
            baseJson = baseMod.payloadJson,
            lastSyncedAt = 90L,
        )
        val localConflict = baseMod.copy(updatedAt = 250L, payloadJson = """{"qty":5}""")
        val remoteConflict = baseMod.copy(updatedAt = 300L, payloadJson = """{"qty":9}""")

        val plan = ThreeWaySyncMerger.merge(
            baseStates = mapOf(
                ("orders" to "o-same") to unchangedBase,
                ("orders" to "o-conflict") to conflictBase,
            ),
            localRows = listOf(unchanged, localOnly, localConflict),
            remoteRows = listOf(unchanged, remoteOnly, remoteConflict),
            nowMillis = 500L,
        )

        assertEquals(listOf("o-local-new"), plan.toPush.map { it.rowId })
        assertEquals(listOf("o-conflict", "o-remote-new"), plan.toPull.map { it.rowId }.sorted())
        assertEquals(1, plan.conflicts.size)
        assertEquals("REMOTE", plan.conflicts.first().winner)
        assertEquals(4, plan.nextSyncStates.size)
    }

    @Test
    fun merge_propagatesSoftDeleteFromRemote() {
        val original = SyncTableRow("orders", "o-del", updatedAt = 100L, deletedAt = null, payloadJson = """{"qty":1}""")
        val base = SyncStateEntity(
            tableName = "orders",
            rowId = "o-del",
            baseHash = ThreeWaySyncMerger.canonicalHash(original),
            baseJson = original.payloadJson,
            lastSyncedAt = 100L,
        )
        val remoteDeleted = original.copy(updatedAt = 200L, deletedAt = 200L)

        val plan = ThreeWaySyncMerger.merge(
            baseStates = mapOf(("orders" to "o-del") to base),
            localRows = listOf(original),
            remoteRows = listOf(remoteDeleted),
            nowMillis = 300L,
        )

        assertTrue(plan.toPush.isEmpty())
        assertEquals(1, plan.toPull.size)
        assertEquals(200L, plan.toPull.first().deletedAt)
    }

    @Test
    fun personalBookDataNeverLeavesToBusinessSheet() {
        val input = BusinessSyncFilterInput(
            books = listOf(
                BookEntity("b-pers", "Pribadi", "PERSONAL", null, "LATEST"),
                BookEntity("b-biz", "Produk Demo", "BUSINESS", null, "HIGHEST"),
            ),
            wallets = listOf(
                WalletEntity("w-pers", "b-pers", "Xpresi", openingDateEpochDay = 20000L),
                WalletEntity("w-biz", "b-biz", "Tahapan", openingDateEpochDay = 20000L),
            ),
            partners = listOf(
                PartnerEntity("p-biz", "b-biz", "Pemilik", 5000, isSelf = true),
            ),
            transactions = listOf(
                TransactionEntity("tx-pers", "EXPENSE", "CONFIRMED", "MANUAL", null, "w-pers", null, "b-pers", 50_000L, 1000L, "Kopi", "", null, "NONE"),
                TransactionEntity("tx-biz", "EXPENSE", "CONFIRMED", "MANUAL", null, "w-biz", null, "b-biz", 120_000L, 2000L, "Toko Kue", "", null, "NONE"),
            ),
            purchaseItems = listOf(
                PurchaseItemEntity("pi-pers", "tx-pers", nameRaw = "Es Kopi"),
                PurchaseItemEntity("pi-biz", "tx-biz", nameRaw = "Butter"),
            ),
            materials = listOf(
                MaterialEntity("m-biz", "b-biz", "Butter", "INGREDIENT"),
            ),
            products = listOf(
                ProductEntity("pr-biz", "b-biz", "Lapis"),
            ),
            variants = listOf(
                SaleVariantEntity("v-biz", "b-biz", "pr-biz", "Half", 175_000L, 0.5),
            ),
            orders = listOf(
                OrderEntity("o-biz", "b-biz", 2000L, "Buyer", "v-biz", 1, 175_000L),
            ),
            recipeItems = listOf(
                RecipeItemEntity("r-biz", "b-biz", "pr-biz", null, "m-biz", 400.0, "gram"),
            ),
        )

        val rows = buildBusinessSyncRows("b-biz", input)
        val ids = rows.map { it.rowId }.toSet()

        assertTrue("b-biz" in ids)
        assertTrue("w-biz" in ids)
        assertTrue("tx-biz" in ids)
        assertTrue("pi-biz" in ids)
        assertTrue("r-biz" in ids)
        // Strictly excluded personal records:
        assertTrue("b-pers" !in ids)
        assertTrue("w-pers" !in ids)
        assertTrue("tx-pers" !in ids)
        assertTrue("pi-pers" !in ids)
    }

    @Test
    fun legacyImportHelpers_areDeterministicAndPreserveMaxPrice() {
        val id1 = legacyMaterialId("Butter Wisman")
        val id2 = legacyMaterialId("  butter wisman  ")
        assertEquals(id1, id2)

        val o1 = legacyOrderId(LegacyOrderDto("Budi", "20x10x8", 2, 175_000L, true, "2026-12-18"))
        val o2 = legacyOrderId(LegacyOrderDto(" budi ", "20X10X8", 2, 175_000L, false, "2026-12-18"))
        assertEquals(o1, o2)

        assertEquals(150.0, mergeLegacyMaxPrice(120.0, 150.0)!!, 0.001)
        assertEquals(150.0, mergeLegacyMaxPrice(150.0, 120.0)!!, 0.001)
        assertEquals(120.0, mergeLegacyMaxPrice(null, 120.0)!!, 0.001)

        val p1 = legacyPurchaseTxId(LegacyPurchaseDto("Butter", "INGREDIENT", 500.0, "gram", 150_000L, "2026-12-01"))
        val p2 = legacyPurchaseTxId(LegacyPurchaseDto(" butter ", "INGREDIENT", 500.0, "GRAM", 150_000L, "2026-12-01"))
        assertEquals(p1, p2)

        val r1 = legacyRecipeId("Produk Demo", "Butter", null)
        val r2 = legacyRecipeId(" kue lapis ", " BUTTER ", "")
        assertEquals(r1, r2)
    }

    @Test
    fun isLegacyConsumableMaterial_keepsIngredientsAndPackagingAndRejectsToolsAndNoise() {
        assertTrue(isLegacyConsumableMaterial("Wijsman", MaterialKind.INGREDIENT))
        assertTrue(isLegacyConsumableMaterial("Tepung Terigu (Acuan: Kunci Biru)", MaterialKind.INGREDIENT))
        assertTrue(isLegacyConsumableMaterial("Keju Tua / Edamer", MaterialKind.INGREDIENT))
        assertTrue(isLegacyConsumableMaterial("Gula Halus (Acuan: Gula Pasir)", MaterialKind.INGREDIENT))
        assertTrue(isLegacyConsumableMaterial("Box 10x10", MaterialKind.PACKAGING))
        assertTrue(isLegacyConsumableMaterial("Toples Nastar", MaterialKind.PACKAGING))
        assertTrue(isLegacyConsumableMaterial("Pisau", MaterialKind.PACKAGING))

        assertFalse(isLegacyConsumableMaterial("Spatula", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Saringan", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Loyang 22", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Loyang 30", MaterialKind.UTILITY))
        assertFalse(isLegacyConsumableMaterial("Orang-orang Gym dan Orang SBM - Full (20x10x8)", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Mama-Mama - Full (20x10x8)", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Seperempat Potong (1/4)", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Setengah Potong (1/2)", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Nastar (1 Toples)", MaterialKind.INGREDIENT))
        assertFalse(isLegacyConsumableMaterial("Kastengels (1 Toples)", MaterialKind.INGREDIENT))

        val r1 = legacyOrderId(LegacyOrderDto("1 potong", "Mama-Mama", 1, 125_000L, true, "2026-12-08", rowKey = "no-11"))
        val r2 = legacyOrderId(LegacyOrderDto("1 potong", "Mama-Mama", 1, 125_000L, true, "2026-12-08", rowKey = "no-12"))
        assertTrue(r1 != r2)
    }

    @Test
    fun isDuplicateOfExistingOrder_preventsReimportingSyncedSheetRows() {
        val variant = SaleVariantEntity("v-half", "b-biz", "p-1", "20x10x8", 175_000L, 0.5)
        val existing = OrderEntity(
            id = "o-1",
            bookId = "b-biz",
            occurredAtMillis = java.time.LocalDate.of(2026, 12, 19)
                .atStartOfDay(id.kasaku.app.domain.ledger.DefaultLedgerCalculator.JAKARTA_ZONE)
                .toInstant()
                .toEpochMilli(),
            buyer = "Sinta",
            variantId = "v-half",
            qty = 2,
            unitPrice = 175_000L,
            isPaid = false,
        )
        val sameDto = LegacyOrderDto(" sinta ", "20X10X8", 2, 175_000L, false, "2026-12-19")
        val newDto = LegacyOrderDto("Rina", "20x10x8", 1, 175_000L, false, "2026-12-19")
        val day = java.time.LocalDate.of(2026, 12, 19).toEpochDay()

        assertTrue(isDuplicateOfExistingOrder(sameDto, listOf(existing), mapOf("v-half" to variant), day))
        assertFalse(isDuplicateOfExistingOrder(newDto, listOf(existing), mapOf("v-half" to variant), day))
    }
}
