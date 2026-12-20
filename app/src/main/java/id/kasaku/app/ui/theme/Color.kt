package id.kasaku.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class MemphisColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val ink: Color,
    val mutedInk: Color,
    val border: Color,
    val shadow: Color,
    val yellow: Color,
    val teal: Color,
    val coral: Color,
    val periwinkle: Color,
    val onMemphisAccent: Color,
    val isDark: Boolean,
) {
    /**
     * Maps category/data `colorKey` strings ("yellow", "teal", "coral", "periwinkle")
     * onto the active theme's Memphis accent palette.
     */
    fun resolveAccent(colorKey: String): Color = when (colorKey.lowercase()) {
        "teal" -> teal
        "coral" -> coral
        "periwinkle" -> periwinkle
        else -> yellow
    }
}

/**
 * Returns the accessible foreground ink for [containerColor] under [colors]:
 * always `#141414` (`onMemphisAccent`) on filled Memphis accent blocks in both Light and Dark modes,
 * and `colors.ink` on neutral backgrounds/surfaces.
 */
fun defaultMemphisContentColorFor(
    containerColor: Color,
    colors: MemphisColors,
): Color = when (containerColor) {
    colors.yellow,
    colors.teal,
    colors.coral,
    colors.periwinkle,
    LightMemphisColors.yellow,
    LightMemphisColors.teal,
    LightMemphisColors.coral,
    LightMemphisColors.periwinkle,
    DarkMemphisColors.yellow,
    DarkMemphisColors.teal,
    DarkMemphisColors.coral,
    DarkMemphisColors.periwinkle,
    -> colors.onMemphisAccent

    else -> colors.ink
}

val MemphisOnAccentInk = Color(0xFF141414)

val LightMemphisColors = MemphisColors(
    background = Color(0xFFFAF6EE),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF3EEE2),
    ink = Color(0xFF141414),
    mutedInk = Color(0xFF52505A),
    border = Color(0xFF141414),
    shadow = Color(0xFF141414),
    yellow = Color(0xFFFFD23F),
    teal = Color(0xFF2EC4B6),
    coral = Color(0xFFFF6B9D),
    periwinkle = Color(0xFF7B8CDE),
    onMemphisAccent = MemphisOnAccentInk,
    isDark = false,
)

val DarkMemphisColors = MemphisColors(
    background = Color(0xFF131219),
    surface = Color(0xFF1E1D28),
    surfaceElevated = Color(0xFF282636),
    ink = Color(0xFFFAF6EE),
    mutedInk = Color(0xFFA6A3B8),
    border = Color(0xFF3F3D52),
    shadow = Color(0xFF08070B),
    yellow = Color(0xFFFFD23F),
    teal = Color(0xFF3CD4C5),
    coral = Color(0xFFFF7AA8),
    periwinkle = Color(0xFF91A1EC),
    onMemphisAccent = MemphisOnAccentInk,
    isDark = true,
)
