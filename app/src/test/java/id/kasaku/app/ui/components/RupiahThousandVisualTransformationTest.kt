package id.kasaku.app.ui.components

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class RupiahThousandVisualTransformationTest {

    @Test
    fun formatDigitsWithDots_formatsPositiveNegativeAndEmptySafely() {
        assertEquals("", formatDigitsWithDots(""))
        assertEquals("0", formatDigitsWithDots("0"))
        assertEquals("100", formatDigitsWithDots("100"))
        assertEquals("1.000", formatDigitsWithDots("1000"))
        assertEquals("100.000", formatDigitsWithDots("100000"))
        assertEquals("2.436.421", formatDigitsWithDots("100000"))
        assertEquals("-2.012.800", formatDigitsWithDots("-100000"))
    }

    @Test
    fun visualTransformation_mapsOffsetsWithinBounds() {
        val tx = RupiahThousandVisualTransformation()
        val input = "100000"
        val transformed = tx.filter(AnnotatedString(input))
        assertEquals("100.000", transformed.text.text)

        for (i in 0..input.length) {
            val t = transformed.offsetMapping.originalToTransformed(i)
            assert(t in 0..transformed.text.text.length)
        }
        for (j in 0..transformed.text.text.length) {
            val o = transformed.offsetMapping.transformedToOriginal(j)
            assert(o in 0..input.length)
        }
    }
}
