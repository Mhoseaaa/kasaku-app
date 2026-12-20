package id.kasaku.app.ui.production

import org.junit.Assert.assertEquals
import org.junit.Test

class ProductionFormattersTest {

    @Test
    fun formatQtyWithUnit_converts1000grOrMoreToKgWithMaxTwoDecimals() {
        assertEquals("700 gr", formatQtyWithUnit(700.0, "gr"))
        assertEquals("999 gr", formatQtyWithUnit(999.0, "gr"))
        assertEquals("1 kg", formatQtyWithUnit(1000.0, "gr"))
        assertEquals("1.04 kg", formatQtyWithUnit(1040.0, "gr"))
        assertEquals("1.6 kg", formatQtyWithUnit(1600.0, "gram"))
        assertEquals("10 kg", formatQtyWithUnit(10000.0, "g"))
        assertEquals("52 kg", formatQtyWithUnit(52000.0, "gr"))
        assertEquals("-1.25 kg", formatQtyWithUnit(-1250.0, "gr"))
        assertEquals("1.01 kg", formatQtyWithUnit(1006.0, "gr"))
    }

    @Test
    fun formatQtyWithUnit_keepsNonGramUnitsUnchanged() {
        assertEquals("1 pcs", formatQtyWithUnit(1.0, "pcs"))
        assertEquals("0.5 pcs", formatQtyWithUnit(0.5, "pcs"))
        assertEquals("4.25 pcs", formatQtyWithUnit(4.25, "pcs"))
        assertEquals("20 pcs", formatQtyWithUnit(20.0, "pcs"))
        assertEquals("0 gr", formatQtyWithUnit(-0.001, "gr"))
    }

    @Test
    fun formatSignedQtyWithUnit_formatsPositiveNegativeAndZeroAdjustments() {
        assertEquals("+750 gr", formatSignedQtyWithUnit(750.0, "gr"))
        assertEquals("+1.04 kg", formatSignedQtyWithUnit(1040.0, "gr"))
        assertEquals("-400 gr", formatSignedQtyWithUnit(-400.0, "gr"))
        assertEquals("-1.5 kg", formatSignedQtyWithUnit(-1500.0, "gr"))
        assertEquals("+4.75 pcs", formatSignedQtyWithUnit(4.75, "pcs"))
        assertEquals("0 gr", formatSignedQtyWithUnit(0.0, "gr"))
    }
}
