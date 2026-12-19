package id.kasaku.app.sync

import id.kasaku.app.data.local.SeedData
import id.kasaku.app.data.local.toEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacySheetParserTest {

    @Test
    fun parseSheetNumber_handlesIndonesianAndUsFormatsWithoutBreakingDecimals() {
        assertEquals(263000.0, LegacySheetParser.parseSheetNumber("263000"), 0.001)
        assertEquals(26.4, LegacySheetParser.parseSheetNumber("26.4"), 0.001)
        assertEquals(0.125, LegacySheetParser.parseSheetNumber("0.125"), 0.0001)
        assertEquals(0.25, LegacySheetParser.parseSheetNumber("0.25"), 0.0001)
        assertEquals(0.25, LegacySheetParser.parseSheetNumber("0,25"), 0.0001)
        assertEquals(351.82, LegacySheetParser.parseSheetNumber("Rp351.82"), 0.001)
        assertEquals(1750.0, LegacySheetParser.parseSheetNumber("Rp1,750.00"), 0.001)
        assertEquals(85200.0, LegacySheetParser.parseSheetNumber("Rp 85.200"), 0.001)
        assertEquals(3516344.0, LegacySheetParser.parseSheetNumber("Rp 3.516.344"), 0.001)
        assertEquals(0.0, LegacySheetParser.parseSheetNumber(""), 0.001)
        assertEquals(0.0, LegacySheetParser.parseSheetNumber("   "), 0.001)
        assertEquals(1000.0, LegacySheetParser.parseSheetNumber("1,000"), 0.001)
        assertEquals(351.82, LegacySheetParser.parseSheetNumber("351,82"), 0.001)
        assertEquals(1234567.89, LegacySheetParser.parseSheetNumber("1.234.567,89"), 0.001)
    }

    @Test
    fun parseAllLegacy_parsesPembelianSectionsAndFiltersEquipmentAndNoise() {
        val rawTabs = mapOf(
            "Pembelian Awal" to listOf(
                listOf("A. TOTAL BELI SEMUA BAHAN BAKU"),
                listOf("No", "Tanggal Beli", "Status / Kategori", "Nama Bahan", "Qty Beli", "Total Isi", "Satuan", "Harga Beli (Rp)", "Harga / Satuan", "Catatan"),
                listOf("1", "2026-11-25", "Bahan Baku", "Telur", "10", "10000", "gr", "Rp 263,000", "26.30", "Pasar"),
                listOf("2", "2026-11-26", "Bahan Baku", "Telur", "5", "5000", "gr", "Rp 132,000", "26.40", "Agen"),
                listOf("3", "2026-11-27", "Percobaan (Gagal)", "Procheese", "1", "160", "gr", "Rp 15,000", "93.75", "Test gagal"),
                listOf("Subtotal Bahan Baku", "", "", "", "", "", "", "Rp 410,000"),
                listOf("B. PEMBELIAN KEMASAN & BAHAN HABIS PAKAI"),
                listOf("1", "2026-11-28", "Kemasan", "Pisau", "10", "100", "pcs", "Rp 22,000", "220", "Pisau plastik kue"),
                listOf("2", "2026-11-28", "Kemasan", "Baking Paper", "1", "4", "pcs", "Rp 20,000", "5000", ""),
                listOf("C. PEMBELIAN PERALATAN / INVENTARIS DAPUR"),
                listOf("1", "2026-11-29", "Peralatan", "Loyang 22", "1", "1", "pcs", "Rp 35,000", "35000", ""),
                listOf("D. RINGKASAN MODAL AWAL"),
                listOf("1", "2026-12-01", "Modal", "Modal Pemilik", "1", "1", "pcs", "Rp 1,916,800", "1916800", ""),
            ),
            "Penjualan Produk Demo" to listOf(
                listOf("RINGKASAN PENJUALAN"),
                listOf("No", "Tanggal", "Pembeli / Catatan", "Segmen / Ukuran Jual", "Qty", "Setara 20x10", "Harga Satuan", "Total Harga (Rp)", "Laba Kotor (Rp)", "Bayar?", "Status"),
                listOf("1", "2026-12-05", "1 potong", "Full (20x10x8)", "1", "1", "Rp 150,000", "Rp 150,000", "Rp 64,800", "TRUE", "Sudah Bayar"),
                listOf("2", "2026-12-05", "1 potong", "Full (20x10x8)", "1", "1", "Rp 150,000", "Rp 150,000", "Rp 64,800", "FALSE", "Baru Pesen"),
                listOf("", "", "Total Penjualan", "", "2", "2", "", "Rp 300,000"),
            ),
            "HPP Produk Demo" to listOf(
                listOf("1. KOMPONEN BAHAN BAKU"),
                listOf("No", "Nama Bahan", "1 Resep 20x20 (gr)", "1/2 Resep 20x10 (gr)"),
                listOf("1", "Telur", "600", "300"),
                listOf("Subtotal Bahan", "", "", "71035"),
                listOf("2. KOMPONEN KEMASAN & UTILITAS"),
                listOf("No", "Item", "Qty Pakai", "Satuan"),
                listOf("1", "Baking Paper", "0.25", "pcs"),
                listOf("2", "Box 10x10", "0", "pcs"),
                listOf("3", "Listrik & Air", "1", "paket"),
                listOf("3. HASIL PERHITUNGAN"),
                listOf("1", "Mama-Mama - Full (20x10x8)", "1", "pcs"),
                listOf("4. ANALISA HARGA JUAL"),
                listOf("1", "Setengah Potong (1/2)", "1", "pcs"),
            ),
            "HPP Nastar & Kastengels" to listOf(
                listOf("1. HPP NASTAR"),
                listOf("No", "Nama Bahan", "Takaran", "Satuan"),
                listOf("1", "Tepung Terigu", "350", "gr"),
                listOf("2. HPP KASTENGELS"),
                listOf("No", "Nama Bahan", "Takaran", "Satuan"),
                listOf("1", "Keju Tua / Edamer", "200", "gr"),
                listOf("3. ANALISA HARGA JUAL"),
                listOf("1", "Nastar (1 Toples)", "1", "toples"),
                listOf("2", "Kastengels (1 Toples)", "1", "toples"),
            ),
        )

        val bundle = LegacySheetParser.parseAllLegacy(rawTabs)

        // Materials: Telur (max 26.40), Pisau (PACKAGING, 220.0), Baking Paper (PACKAGING, 5000.0)
        // Excluded: Procheese (Percobaan Gagal), Loyang 22 (Peralatan), Modal Pemilik (Section D)
        val matNames = bundle.materials.map { it.name }
        assertEquals(listOf("Telur", "Pisau", "Baking Paper"), matNames)
        val telur = bundle.materials.first { it.name == "Telur" }
        assertEquals("INGREDIENT", telur.kind)
        assertEquals(26.4, telur.highestUnitPrice, 0.001)
        val pisau = bundle.materials.first { it.name == "Pisau" }
        assertEquals("PACKAGING", pisau.kind)
        assertEquals(220.0, pisau.highestUnitPrice, 0.001)

        // Purchases keep Telur x2, Procheese, Pisau, Baking Paper, Loyang 22 — stops before Section D
        assertEquals(6, bundle.purchases.size)
        assertEquals(263000L, bundle.purchases.first { it.materialName == "Telur" }.totalPrice)
        assertFalse(bundle.purchases.any { it.materialName == "Modal Pemilik" })

        // Orders: both identical buyer/date rows stay distinct via rowKey
        assertEquals(2, bundle.orders.size)
        assertEquals("no-1", bundle.orders[0].rowKey)
        assertEquals("no-2", bundle.orders[1].rowKey)
        assertTrue(bundle.orders[0].isPaid)
        assertFalse(bundle.orders[1].isPaid)
        assertNotEquals(legacyOrderId(bundle.orders[0]), legacyOrderId(bundle.orders[1]))

        // Recipes: Produk Demo (Telur 300gr + Baking Paper 0.25pcs), Nastar (Tepung Terigu 350gr), Kastengels (Keju 200gr)
        assertEquals(4, bundle.recipes.size)
        val bakingPaperRecipe = bundle.recipes.first { it.materialName == "Baking Paper" }
        assertEquals(0.25, bakingPaperRecipe.qtyPerBasePortion, 0.001)
        assertFalse(bundle.recipes.any { it.materialName.contains("Box 10x10") })
        assertFalse(bundle.recipes.any { it.materialName.contains("Listrik") })
        assertFalse(bundle.recipes.any { it.materialName.contains("Mama-Mama") })
        assertFalse(bundle.recipes.any { it.materialName.contains("Nastar (1 Toples)") })
        assertTrue(bundle.diagnosticNote.contains("Pembelian Awal"))
        assertTrue(bundle.diagnosticNote.contains("Penjualan Produk Demo"))
    }

    @Test
    fun parseManualPenjualanOrders_readsPartnerRows() {
        val rawTabs = mapOf(
            "Penjualan" to listOf(
                listOf("Tanggal", "Pembeli", "Varian", "Qty", "Harga Satuan", "Total", "Lunas?", "Catatan"),
                listOf("2026-12-19", "Bu Sari", "Full (20x10x8)", "2", "150000", "300000", "YA", "WA partner"),
                listOf("2026-12-19", "Pak Budi", "Setengah Potong (1/2)", "1", "80000", "80000", "BELUM", ""),
                listOf("2026-12-19", "", "Full", "1", "150000", "150000", "YA", "baris kosong"),
            ),
        )

        val orders = LegacySheetParser.parseManualPenjualanOrders(rawTabs)
        assertEquals(2, orders.size)
        assertEquals("Bu Sari", orders[0].buyer)
        assertEquals(2, orders[0].qty)
        assertEquals(150000L, orders[0].unitPrice)
        assertTrue(orders[0].isPaid)
        assertEquals("WA partner", orders[0].note)
        assertEquals("sheet-1", orders[0].rowKey)
        assertEquals("Pak Budi", orders[1].buyer)
        assertFalse(orders[1].isPaid)
        assertEquals("sheet-2", orders[1].rowKey)
    }

    @Test
    fun inferLegacyCategoryKey_andResolveBusinessCategoryId_mapCorrectly() {
        assertEquals("bahan", LegacySheetParser.inferLegacyCategoryKey("INGREDIENT", "Telur"))
        assertEquals("kemasan", LegacySheetParser.inferLegacyCategoryKey("PACKAGING", "Pisau"))
        assertEquals("kemasan", LegacySheetParser.inferLegacyCategoryKey("PACKAGING", "Box 20x10"))
        assertEquals("peralatan", LegacySheetParser.inferLegacyCategoryKey("UTILITY", "Loyang 22"))
        // Name-based fallback when kind is blank
        assertEquals("peralatan", LegacySheetParser.inferLegacyCategoryKey("", "Loyang 30"))
        assertEquals("kemasan", LegacySheetParser.inferLegacyCategoryKey("", "Baking Paper"))
        assertEquals("bahan", LegacySheetParser.inferLegacyCategoryKey("", "Wijsman"))

        val bizCats = SeedData.defaultBusinessCategories(0L).map { it.toEntity() }
        assertEquals("cat-biz-bahan", resolveBusinessCategoryId("INGREDIENT", "Telur", bizCats))
        assertEquals("cat-biz-kemasan", resolveBusinessCategoryId("PACKAGING", "Pisau", bizCats))
        assertEquals("cat-biz-peralatan", resolveBusinessCategoryId("UTILITY", "Loyang 22", bizCats))
        assertEquals("cat-biz-kemasan", resolveBusinessCategoryId("", "Box 20x10", bizCats))
    }

    @Test
    fun parseAllLegacy_doesNotMultiplyThreeDecimalUnitPricesBy1000() {
        val rawTabs = mapOf(
            "Pembelian Awal" to listOf(
                listOf("No", "Tanggal Beli", "Status / Kategori", "Nama Bahan", "Qty Beli", "Total Isi", "Satuan", "Harga Beli (Rp)", "Harga / Satuan", "Catatan"),
                listOf("1", "2026-11-28", "Bahan Baku", "Blueband", "1", "200", "gr", "Rp 8,905", "44.525", "Alfamart"),
                listOf("2", "2026-11-28", "Bahan Baku", "Dancow", "1", "125", "gr", "Rp 18,169", "145.352", "Toko Kue"),
                listOf("3", "2026-11-28", "Bahan Baku", "Gula Pasir", "2", "2000", "gr", "Rp 35,790", "17.895", "Pasar"),
                listOf("4", "2026-11-28", "Bahan Baku", "Tepung Kunci Biru", "1", "1000", "gr", "Rp 12,897", "12.897", "Pasar"),
                // Fallback when Harga Beli is empty: allowThousandsDot = false keeps decimal intact
                listOf("5", "2026-11-29", "Bahan Baku", "Garam", "0", "0", "gr", "", "12.345", "Fallback"),
            ),
        )

        val bundle = LegacySheetParser.parseAllLegacy(rawTabs)
        val byName = bundle.materials.associateBy { it.name }

        assertEquals(44.53, byName.getValue("Blueband").highestUnitPrice, 0.01)
        assertEquals(145.35, byName.getValue("Dancow").highestUnitPrice, 0.01)
        assertEquals(17.90, byName.getValue("Gula Pasir").highestUnitPrice, 0.01)
        assertEquals(12.90, byName.getValue("Tepung Kunci Biru").highestUnitPrice, 0.01)
        assertEquals(12.35, byName.getValue("Garam").highestUnitPrice, 0.01)
    }
}
