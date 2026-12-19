package id.kasaku.app.ui

import androidx.compose.ui.graphics.Color
import id.kasaku.app.ui.components.CategoryBadgeShape
import id.kasaku.app.ui.components.DefaultKasakuNavTabs
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.categoryIconForKey
import id.kasaku.app.ui.components.shapeForCategoryKey
import id.kasaku.app.ui.theme.DarkMemphisColors
import id.kasaku.app.ui.theme.KasakuNumericTypography
import id.kasaku.app.ui.theme.LightMemphisColors
import id.kasaku.app.ui.theme.defaultMemphisContentColorFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemphisDesignSystemTest {

    @Test
    fun lightTokens_matchMemphisPaletteSpecification() {
        assertEquals(Color(0xFFFAF6EE), LightMemphisColors.background)
        assertEquals(Color(0xFFFFFFFF), LightMemphisColors.surface)
        assertEquals(Color(0xFFF3EEE2), LightMemphisColors.surfaceElevated)
        assertEquals(Color(0xFF141414), LightMemphisColors.ink)
        assertEquals(Color(0xFF52505A), LightMemphisColors.mutedInk)
        assertEquals(Color(0xFF141414), LightMemphisColors.border)
        assertEquals(Color(0xFF141414), LightMemphisColors.shadow)
        assertEquals(Color(0xFFFFD23F), LightMemphisColors.yellow)
        assertEquals(Color(0xFF2EC4B6), LightMemphisColors.teal)
        assertEquals(Color(0xFFFF6B9D), LightMemphisColors.coral)
        assertEquals(Color(0xFF7B8CDE), LightMemphisColors.periwinkle)
        assertEquals(Color(0xFF141414), LightMemphisColors.onMemphisAccent)
        assertFalse(LightMemphisColors.isDark)
    }

    @Test
    fun darkTokens_matchMemphisPaletteSpecification() {
        assertEquals(Color(0xFF131219), DarkMemphisColors.background)
        assertEquals(Color(0xFF1E1D28), DarkMemphisColors.surface)
        assertEquals(Color(0xFF282636), DarkMemphisColors.surfaceElevated)
        assertEquals(Color(0xFFFAF6EE), DarkMemphisColors.ink)
        assertEquals(Color(0xFFA6A3B8), DarkMemphisColors.mutedInk)
        assertEquals(Color(0xFF3F3D52), DarkMemphisColors.border)
        assertEquals(Color(0xFF08070B), DarkMemphisColors.shadow)
        assertEquals(Color(0xFFFFD23F), DarkMemphisColors.yellow)
        assertEquals(Color(0xFF3CD4C5), DarkMemphisColors.teal)
        assertEquals(Color(0xFFFF7AA8), DarkMemphisColors.coral)
        assertEquals(Color(0xFF91A1EC), DarkMemphisColors.periwinkle)
        assertEquals(Color(0xFF141414), DarkMemphisColors.onMemphisAccent)
        assertTrue(DarkMemphisColors.isDark)
    }

    @Test
    fun defaultMemphisContentColorFor_avoidsDarkInkContrastTrap() {
        listOf(LightMemphisColors, DarkMemphisColors).forEach { palette ->
            assertEquals(palette.onMemphisAccent, defaultMemphisContentColorFor(palette.yellow, palette))
            assertEquals(palette.onMemphisAccent, defaultMemphisContentColorFor(palette.teal, palette))
            assertEquals(palette.onMemphisAccent, defaultMemphisContentColorFor(palette.coral, palette))
            assertEquals(palette.onMemphisAccent, defaultMemphisContentColorFor(palette.periwinkle, palette))

            assertEquals(palette.ink, defaultMemphisContentColorFor(palette.surface, palette))
            assertEquals(palette.ink, defaultMemphisContentColorFor(palette.surfaceElevated, palette))
            assertEquals(palette.ink, defaultMemphisContentColorFor(palette.background, palette))
        }
    }

    @Test
    fun resolveAccent_mapsAllColorKeysDeterministically() {
        assertEquals(LightMemphisColors.yellow, LightMemphisColors.resolveAccent("yellow"))
        assertEquals(LightMemphisColors.teal, LightMemphisColors.resolveAccent("teal"))
        assertEquals(LightMemphisColors.coral, LightMemphisColors.resolveAccent("coral"))
        assertEquals(LightMemphisColors.periwinkle, LightMemphisColors.resolveAccent("periwinkle"))
        assertEquals(DarkMemphisColors.teal, DarkMemphisColors.resolveAccent("TEAL"))
        assertEquals(DarkMemphisColors.yellow, DarkMemphisColors.resolveAccent("unknown"))
    }

    @Test
    fun numericTypography_enablesTabularFigures() {
        assertEquals("tnum", KasakuNumericTypography.amountHero.fontFeatureSettings)
        assertEquals("tnum", KasakuNumericTypography.amountCard.fontFeatureSettings)
        assertEquals("tnum", KasakuNumericTypography.amountRow.fontFeatureSettings)
        assertEquals("tnum", KasakuNumericTypography.amountCaption.fontFeatureSettings)
    }

    @Test
    fun categoryIconAndShapeMapping_coversPromptAndSeedKeys() {
        assertEquals(MemphisIcon.Food, categoryIconForKey("food"))
        assertEquals(MemphisIcon.Food, categoryIconForKey("utensils"))
        assertEquals(MemphisIcon.Shopping, categoryIconForKey("shopping"))
        assertEquals(MemphisIcon.Shopping, categoryIconForKey("bag"))
        assertEquals(MemphisIcon.Transport, categoryIconForKey("transport"))
        assertEquals(MemphisIcon.Transport, categoryIconForKey("route"))
        assertEquals(MemphisIcon.Bills, categoryIconForKey("bills"))
        assertEquals(MemphisIcon.Bills, categoryIconForKey("bolt"))
        assertEquals(MemphisIcon.Health, categoryIconForKey("health"))
        assertEquals(MemphisIcon.Health, categoryIconForKey("heart"))
        assertEquals(MemphisIcon.Spark, categoryIconForKey("fun"))
        assertEquals(MemphisIcon.Ingredient, categoryIconForKey("ingredient"))
        assertEquals(MemphisIcon.Ingredient, categoryIconForKey("basket"))
        assertEquals(MemphisIcon.Packaging, categoryIconForKey("packaging"))
        assertEquals(MemphisIcon.Packaging, categoryIconForKey("box"))
        assertEquals(MemphisIcon.Equipment, categoryIconForKey("equipment"))
        assertEquals(MemphisIcon.Equipment, categoryIconForKey("tool"))
        assertEquals(MemphisIcon.Ops, categoryIconForKey("ops"))
        assertEquals(MemphisIcon.Ops, categoryIconForKey("coin"))
        assertEquals(MemphisIcon.Wallet, categoryIconForKey("wallet"))
        assertEquals(MemphisIcon.Other, categoryIconForKey("other"))
        assertEquals(MemphisIcon.Other, categoryIconForKey("tag"))

        assertEquals(CategoryBadgeShape.CIRCLE, shapeForCategoryKey("food"))
        assertEquals(CategoryBadgeShape.SQUARE, shapeForCategoryKey("shopping"))
        assertEquals(CategoryBadgeShape.TRIANGLE, shapeForCategoryKey("transport"))
        assertEquals(CategoryBadgeShape.DIAMOND, shapeForCategoryKey("fun"))
    }

    @Test
    fun defaultNavTabs_matchExpectedFourDestinations() {
        assertEquals(
            listOf("Home", "History", "Jualan", "Setelan"),
            DefaultKasakuNavTabs.map { it.label },
        )
    }
}
