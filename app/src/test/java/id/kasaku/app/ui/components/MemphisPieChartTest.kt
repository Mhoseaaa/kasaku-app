package id.kasaku.app.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MemphisPieChartTest {

    @Test
    fun computePieSlices_emptyAndSingleSlice() {
        assertTrue(computePieSlices(emptyList(), "Lainnya", Color.Gray).isEmpty())

        val single = computePieSlices(
            slices = listOf(
                MemphisPieSlice("a", "Makanan", 150_000L, Color.Yellow),
                MemphisPieSlice("z", "Kosong", 0L, Color.Cyan),
            ),
            otherLabel = "Lainnya",
            otherColor = Color.Gray,
        )
        assertEquals(1, single.size)
        assertEquals(100, single.first().percent)
        assertEquals(360f, single.first().sweepAngle, 0.01f)
    }

    @Test
    fun computePieSlices_groupsBeyondMaxIntoOther_andSumsTo360And100Percent() {
        val slices = listOf(
            MemphisPieSlice("1", "Makanan", 420_000L, Color.Yellow),
            MemphisPieSlice("2", "Transport", 260_000L, Color.Cyan),
            MemphisPieSlice("3", "Belanja", 180_000L, Color.Magenta),
            MemphisPieSlice("4", "Tagihan", 90_000L, Color.Blue),
            MemphisPieSlice("5", "Hiburan", 50_000L, Color.Green),
        )

        val result = computePieSlices(slices, otherLabel = "Lainnya", otherColor = Color.Gray, maxVisibleSlices = 4)
        assertEquals(4, result.size)
        assertEquals("Lainnya", result.last().label)
        assertEquals(140_000L, result.last().amount)
        assertEquals(100, result.sumOf { it.percent })
        val totalSweep = result.sumOf { it.sweepAngle.toDouble() }.toFloat()
        assertTrue(abs(totalSweep - 360f) < 0.05f)
    }
}
