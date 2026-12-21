package id.kasaku.app.ui.i18n

import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.ui.components.IndonesianFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class KasakuStringsTest {

    private fun extractAllStringProperties(
        target: Any,
        prefix: String = "",
        out: MutableMap<String, String> = linkedMapOf(),
    ): Map<String, String> {
        for (field in target::class.java.declaredFields) {
            field.isAccessible = true
            val value = field.get(target) ?: continue
            val key = if (prefix.isEmpty()) field.name else "$prefix.${field.name}"
            when {
                field.type == String::class.java -> out[key] = value as String
                field.type.name.startsWith("id.kasaku.app.ui.i18n.") && !field.type.isEnum -> {
                    extractAllStringProperties(value, key, out)
                }
            }
        }
        return out
    }

    @Test
    fun allStringProperties_inIndonesianAndEnglish_areNonBlankAndContainNoEmojis() {
        val idProps = extractAllStringProperties(IndonesianStrings)
        val enProps = extractAllStringProperties(EnglishStrings)

        assertTrue("Expected KasakuStrings to define String fields", idProps.size >= 150)
        assertEquals(idProps.keys, enProps.keys)

        for ((name, value) in idProps) {
            assertTrue("IndonesianStrings.$name must not be blank", value.isNotBlank())
            assertFalse("IndonesianStrings.$name must not contain emoji", containsSurrogatePair(value))
        }
        for ((name, value) in enProps) {
            assertTrue("EnglishStrings.$name must not be blank", value.isNotBlank())
            assertFalse("EnglishStrings.$name must not contain emoji", containsSurrogatePair(value))
        }
    }

    @Test
    fun stringsFor_switchesCleanlyBetweenIndonesianAndEnglish() {
        val id = stringsFor(AppLanguage.ID)
        val en = stringsFor(AppLanguage.EN)

        assertEquals(IndonesianStrings, id)
        assertEquals(EnglishStrings, en)

        assertEquals("Jualan", id.navSales)
        assertEquals("Sales", en.navSales)
        assertEquals("Setelan", id.navSettings)
        assertEquals("Settings", en.navSettings)

        assertEquals("Pribadi", id.bookPersonal)
        assertEquals("Personal", en.bookPersonal)
        assertEquals("Usaha", id.bookBusiness)
        assertEquals("Business", en.bookBusiness)

        assertNotEquals(id.home.thisMonthExpense, en.home.thisMonthExpense)
        assertNotEquals(id.txForm.addTitle, en.txForm.addTitle)
        assertNotEquals(id.history.title, en.history.title)
        assertNotEquals(id.sales.title, en.sales.title)
        assertNotEquals(id.draft.title, en.draft.title)
        assertNotEquals(id.settings.themeTitle, en.settings.themeTitle)
        assertNotEquals(id.settings.backupTitle, en.settings.backupTitle)
    }

    @Test
    fun indonesianFormatters_formatsMonthYearDateAndCompactRupiahByLanguage() {
        val dec2026 = YearMonth.of(2026, 12)
        assertEquals("Desember 2026", IndonesianFormatters.formatMonthYear(dec2026))
        assertEquals("Desember 2026", IndonesianFormatters.formatMonthYear(dec2026, AppLanguage.ID))
        assertEquals("December 2026", IndonesianFormatters.formatMonthYear(dec2026, AppLanguage.EN))

        assertEquals("Des 2026", IndonesianFormatters.formatShortMonthYear(dec2026, AppLanguage.ID))
        assertEquals("Dec 2026", IndonesianFormatters.formatShortMonthYear(dec2026, AppLanguage.EN))

        val date = LocalDate.of(2026, 12, 18)
        assertEquals("18 Desember 2026", IndonesianFormatters.formatDate(date, AppLanguage.ID))
        assertEquals("18 December 2026", IndonesianFormatters.formatDate(date, AppLanguage.EN))

        assertEquals("Sen", IndonesianFormatters.shortDayName(DayOfWeek.MONDAY, AppLanguage.ID))
        assertEquals("Mon", IndonesianFormatters.shortDayName(DayOfWeek.MONDAY, AppLanguage.EN))

        assertEquals("1.5jt", IndonesianFormatters.formatCompactRupiah(1_500_000L, AppLanguage.ID))
        assertEquals("1.5M", IndonesianFormatters.formatCompactRupiah(1_500_000L, AppLanguage.EN))
        assertEquals("50rb", IndonesianFormatters.formatCompactRupiah(50_000L, AppLanguage.ID))
        assertEquals("50K", IndonesianFormatters.formatCompactRupiah(50_000L, AppLanguage.EN))
    }

    @Test
    fun appPreferenceDefaults_matchSpecification() {
        assertEquals(listOf(AppLanguage.ID, AppLanguage.EN), AppLanguage.entries)
        assertEquals("gemini-2.5-flash", AppPreferenceStore.DEFAULT_GEMINI_MODEL)
        assertEquals(
            setOf(
                "com.bca.mybca.omni.android",
                "com.bca",
                "com.gojek.app",
                "id.dana",
                "ovo.id",
                "com.shopee.id",
                "com.shopeepay.id",
            ),
            AppPreferenceStore.DEFAULT_NOTIF_PACKAGES,
        )
    }

    private fun containsSurrogatePair(text: String): Boolean =
        text.any { Character.isHighSurrogate(it) || Character.isLowSurrogate(it) }
}
