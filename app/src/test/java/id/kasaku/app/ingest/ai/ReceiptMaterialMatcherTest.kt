package id.kasaku.app.ingest.ai

import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptMaterialMatcherTest {

    private val materials = listOf(
        Material("m-gula", "biz", "Gula Pasir", MaterialKind.INGREDIENT, "gr"),
        Material("m-kunci", "biz", "Tepung Kunci Biru", MaterialKind.INGREDIENT, "gr"),
        Material("m-palmia", "biz", "Royal Palmia", MaterialKind.INGREDIENT, "pcs"),
        Material("m-dancow", "biz", "Dancow", MaterialKind.INGREDIENT, "pcs"),
        Material("m-telur", "biz", "Telur", MaterialKind.INGREDIENT, "gr"),
    )

    @Test
    fun `matches MK Gula Pasir to Gula Pasir`() {
        val res = ReceiptMaterialMatcher.matchBest(
            nameRaw = "MK Gula Pasir 1kg",
            qtyLabel = "2",
            contentQty = 2.0,
            contentUnit = "kg",
            materials = materials,
        )
        assertNotNull(res)
        assertEquals("m-gula", res!!.material.id)
        assertEquals(2000.0, res.adjustedQty, 0.01)
        assertEquals("gr", res.adjustedUnit)
    }

    @Test
    fun `matches SIMAS-RYL Palmia 200gr to Royal Palmia in pcs`() {
        val res = ReceiptMaterialMatcher.matchBest(
            nameRaw = "SIMAS-RYL Palmia 200gr",
            qtyLabel = "1",
            contentQty = 200.0,
            contentUnit = "gr",
            materials = materials,
        )
        assertNotNull(res)
        assertEquals("m-palmia", res!!.material.id)
        assertEquals(1.0, res.adjustedQty, 0.01)
        assertEquals("pcs", res.adjustedUnit)
    }

    @Test
    fun `matches DANCOW SB SCH 26gx2s qty 5 to 10 pcs Dancow`() {
        val res = ReceiptMaterialMatcher.matchBest(
            nameRaw = "DANCOW SB SCH 26gx2s",
            qtyLabel = "5.00 x Rp7246",
            contentQty = 5.0,
            contentUnit = "pcs",
            materials = materials,
        )
        assertNotNull(res)
        assertEquals("m-dancow", res!!.material.id)
        assertEquals(10.0, res.adjustedQty, 0.01)
        assertEquals("pcs", res.adjustedUnit)
        assertEquals(2, res.innerCount)
    }

    @Test
    fun `handles uppercase 26GX2S INSTANT with Indonesian comma qty and stays idempotent`() {
        val candidate = CandidateTx(
            type = id.kasaku.app.domain.model.TxType.EXPENSE,
            amount = 36_230L,
            items = listOf(
                CandidateItem(
                    nameRaw = "DANCOW SB SCH 26GX2S INSTANT",
                    qtyLabel = "5,00 X Rp.7.246",
                    contentQty = 5.0,
                    contentUnit = "pcs",
                    price = 36_230L,
                ),
            ),
        )
        val once = ReceiptMaterialMatcher.enrichCandidate(candidate, materials)
        val twice = ReceiptMaterialMatcher.enrichCandidate(once, materials)
        assertEquals(10.0, once.items[0].contentQty, 0.01)
        assertEquals(10.0, twice.items[0].contentQty, 0.01)
        assertEquals("m-dancow", twice.items[0].matchedMaterialId)
    }

    @Test
    fun `treats weight qtyLabel as single pack not pack count`() {
        val res = ReceiptMaterialMatcher.matchBest(
            nameRaw = "Gula Pasir 1kg",
            qtyLabel = "500 gr",
            contentQty = 500.0,
            contentUnit = "gr",
            materials = materials,
        )
        assertNotNull(res)
        assertEquals("m-gula", res!!.material.id)
        assertEquals(1000.0, res.adjustedQty, 0.01)
        assertEquals("gr", res.adjustedUnit)
    }

    @Test
    fun `matches KUNCI BIRU-1 KG to Tepung Kunci Biru without generic tepung noun`() {
        val res = ReceiptMaterialMatcher.matchBest(
            nameRaw = "KUNCI BIRU-1 KG",
            qtyLabel = "1,00 X Rp.12.897",
            contentQty = 1.0,
            contentUnit = "kg",
            materials = materials,
        )
        assertNotNull(res)
        assertEquals("m-kunci", res!!.material.id)
        assertEquals(1000.0, res.adjustedQty, 0.01)
        assertEquals("gr", res.adjustedUnit)
    }

    @Test
    fun `does not match Gula Aren to Gula Pasir`() {
        val res = ReceiptMaterialMatcher.matchBest(
            nameRaw = "Gula Aren 500gr",
            qtyLabel = "1",
            contentQty = 500.0,
            contentUnit = "gr",
            materials = materials,
        )
        assertNull(res)
    }

    @Test
    fun `leaves unrelated personal item unmatched`() {
        val res = ReceiptMaterialMatcher.matchBest(
            nameRaw = "Shampoo Clear 170ml",
            qtyLabel = "1 pcs",
            contentQty = 170.0,
            contentUnit = "ml",
            materials = materials,
        )
        assertNull(res)
    }
}
