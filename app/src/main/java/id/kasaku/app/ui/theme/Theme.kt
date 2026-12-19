package id.kasaku.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.ThemeMode
import id.kasaku.app.ui.i18n.KasakuStrings
import id.kasaku.app.ui.i18n.LocalKasakuStrings
import id.kasaku.app.ui.i18n.stringsFor

val LocalMemphisColors = staticCompositionLocalOf { LightMemphisColors }
val LocalMemphisNumericTypography = staticCompositionLocalOf { KasakuNumericTypography }

object MemphisTheme {
    val colors: MemphisColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMemphisColors.current

    val numericTypography: MemphisNumericTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalMemphisNumericTypography.current

    val strings: KasakuStrings
        @Composable
        @ReadOnlyComposable
        get() = LocalKasakuStrings.current
}

private fun MemphisColors.toMaterialColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = yellow,
        onPrimary = onMemphisAccent,
        primaryContainer = yellow,
        onPrimaryContainer = onMemphisAccent,
        secondary = teal,
        onSecondary = onMemphisAccent,
        secondaryContainer = teal,
        onSecondaryContainer = onMemphisAccent,
        tertiary = coral,
        onTertiary = onMemphisAccent,
        tertiaryContainer = periwinkle,
        onTertiaryContainer = onMemphisAccent,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = mutedInk,
        outline = border,
        outlineVariant = border.copy(alpha = 0.6f),
        error = coral,
        onError = onMemphisAccent,
    )
} else {
    lightColorScheme(
        primary = yellow,
        onPrimary = onMemphisAccent,
        primaryContainer = yellow,
        onPrimaryContainer = onMemphisAccent,
        secondary = teal,
        onSecondary = onMemphisAccent,
        secondaryContainer = teal,
        onSecondaryContainer = onMemphisAccent,
        tertiary = coral,
        onTertiary = onMemphisAccent,
        tertiaryContainer = periwinkle,
        onTertiaryContainer = onMemphisAccent,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = mutedInk,
        outline = border,
        outlineVariant = border.copy(alpha = 0.4f),
        error = coral,
        onError = onMemphisAccent,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun KasakuTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.ID,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val memphisColors = if (darkTheme) DarkMemphisColors else LightMemphisColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalMemphisColors provides memphisColors,
        LocalMemphisNumericTypography provides KasakuNumericTypography,
        LocalKasakuStrings provides stringsFor(language),
    ) {
        MaterialTheme(
            colorScheme = memphisColors.toMaterialColorScheme(),
            typography = KasakuTypography,
            content = content,
        )
    }
}
