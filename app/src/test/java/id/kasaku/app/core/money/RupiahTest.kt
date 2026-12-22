package id.kasaku.app.core.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RupiahTest {

    @Test
    fun format_positiveNumbers_usesIndonesianDotThousandsSeparator() {
        assertEquals("Rp 0", Rupiah.format(0L))
        assertEquals("Rp 500", Rupiah.format(500L))
        assertEquals("Rp 45.000", Rupiah.format(45_000L))
        assertEquals("Rp 1.559.421", Rupiah.format(0L))
    }

    @Test
    fun format_negativeNumbers_placesMinusBeforePrefix() {
        assertEquals("-Rp 45.000", Rupiah.format(-45_000L))
        assertEquals("-Rp 1.234.567", Rupiah.format(-1_234_567L))
    }

    @Test
    fun format_withShowSignTrue_addsPlusForPositiveAndKeepsZeroUnsigned() {
        assertEquals("Rp 0", Rupiah.format(0L, showSign = true))
        assertEquals("+Rp 45.000", Rupiah.format(45_000L, showSign = true))
        assertEquals("-Rp 45.000", Rupiah.format(-45_000L, showSign = true))
    }

    @Test
    fun format_longMinValue_doesNotOverflow() {
        assertEquals("-Rp 9.223.372.036.854.775.808", Rupiah.format(Long.MIN_VALUE))
    }

    @Test
    fun parse_validFormats_returnsWholeRupiahLong() {
        assertEquals(45_000L, Rupiah.parse("Rp 45.000,00"))
        assertEquals(45_000L, Rupiah.parse("IDR45,000"))
        assertEquals(0L, Rupiah.parse("Rp1.559.421"))
        assertEquals(877_000L, Rupiah.parse("877000"))
        assertEquals(45_000L, Rupiah.parse("  idr 45,000.00  "))
        assertEquals(0L, Rupiah.parse("0"))
        assertEquals(1_234_567L, Rupiah.parse("Rp. 1.234.567"))
    }

    @Test
    fun parse_invalidNegativeOrOverflow_returnsNull() {
        assertNull(Rupiah.parse(""))
        assertNull(Rupiah.parse("   "))
        assertNull(Rupiah.parse("Rp"))
        assertNull(Rupiah.parse("abc"))
        assertNull(Rupiah.parse("-45000"))
        assertNull(Rupiah.parse("Rp -45.000"))
        assertNull(Rupiah.parse("-Rp 45.000"))
        assertNull(Rupiah.parse("12.34.56"))
        assertNull(Rupiah.parse("45,0000"))
        assertNull(Rupiah.parse("99999999999999999999999"))
    }
}
