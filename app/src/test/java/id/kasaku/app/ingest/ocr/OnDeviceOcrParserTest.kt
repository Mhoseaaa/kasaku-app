package id.kasaku.app.ingest.ocr

import id.kasaku.app.domain.model.TxType
import id.kasaku.app.ingest.ai.ImageHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class OnDeviceOcrParserTest {

    private val now = Instant.parse("2026-12-18T10:00:00Z")

    @Test
    fun parseReceipt_extractsMerchantTotalAndDate() {
        val ocrText = """
            TOKO BAHAN KUE MAKMUR
            18/12/2026 14:22
            WIJSMAN 1 KG      331.200
            GULA PASIR 2 KG    35.000
            TOTAL             366.200
            TUNAI             400.000
            KEMBALI            33.800
        """.trimIndent()

        val candidates = OnDeviceOcrParser.parse(ocrText, ImageHint.RECEIPT, now)

        assertEquals(1, candidates.size)
        assertEquals(TxType.EXPENSE, candidates[0].type)
        assertEquals(366_200L, candidates[0].amount)
        assertTrue(candidates[0].merchant?.contains("MAKMUR", ignoreCase = true) == true)
    }

    @Test
    fun parseBankMutation_extractsMultipleExpenseAndIncomeRows() {
        val ocrText = """
            Mutasi Rekening BCA 5661
            16/12 QRIS BAKSO KOTA          61.000 DB
            17/12 TRSF E-BANKING CR        250.000 CR
            18/12 BI-FAST KE DONY          140.000 DB
            18/12 TRANSFER MASUK LISA      150.000 CR
        """.trimIndent()

        val candidates = OnDeviceOcrParser.parse(ocrText, ImageHint.BANK_MUTATION, now)

        assertEquals(4, candidates.size)
        assertEquals(TxType.EXPENSE, candidates[0].type)
        assertEquals(61_000L, candidates[0].amount)
        assertEquals("5661", candidates[0].walletHint)

        assertEquals(TxType.INCOME, candidates[1].type)
        assertEquals(250_000L, candidates[1].amount)

        assertEquals(TxType.EXPENSE, candidates[2].type)
        assertEquals(140_000L, candidates[2].amount)

        assertEquals(TxType.INCOME, candidates[3].type)
        assertEquals(150_000L, candidates[3].amount)
    }

    @Test
    fun parseReceipt_handlesTotalAmountOnNextLineAndSkipsNoiseHeader() {
        val ocrText = """
            STRUK PEMBELIAN
            JL. SUDIRMAN NO. 12
            TELP 081234567890
            INDOMARET POINT
            19/12/2026
            GRAND TOTAL
            Rp 85.000
            TUNAI
            Rp 100.000
            KEMBALI
            Rp 15.000
        """.trimIndent()

        val candidates = OnDeviceOcrParser.parse(ocrText, ImageHint.RECEIPT, now)

        assertEquals(1, candidates.size)
        assertEquals(85_000L, candidates[0].amount)
        assertTrue(candidates[0].merchant?.contains("INDOMARET", ignoreCase = true) == true)
    }

    @Test
    fun parseReceipt_ignoresPhoneWaAndSerialNumbers_usesCardQrisOrSubtotal() {
        val ocrText = """
            MK5
            SWALAYAN CONTOH
            TELP(0274)555111-WA 087800001111
            21-12-2026/10:01/KASIR/A009N007
            KUNCI BIRU-1 KG
            005319  1,00 X Rp.12.897   12.897
            MK GULA PASIR MK 1KG
            030040  1,00 X Rp.18.000   18.000
            DANCOW SB SCH 26GX2S INSTANT
            003155  5,00 X Rp.7.246    36.230
            SIMAS-RYL PALMIA 200G
            007347  5,00 X Rp.8.892    44.460
            SUBTOTAL = 7 Item          159.569
            CARD = 159.569 QRIS
            NOMER = 0740-3680-9878-
            PELANGGAN = CUSTOMER DEMO
            NO SERI: 500809EV7619 s/d 500809EV7633
        """.trimIndent()

        val candidates = OnDeviceOcrParser.parse(ocrText, ImageHint.RECEIPT, now)

        assertEquals(1, candidates.size)
        assertEquals(159_569L, candidates[0].amount)
        assertEquals(TxType.EXPENSE, candidates[0].type)
        assertTrue(candidates[0].occurredAt != null)
    }
}
