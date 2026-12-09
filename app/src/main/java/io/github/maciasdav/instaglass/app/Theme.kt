package io.github.maciasdav.instaglass.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/** The style [Ui] components are drawn with. */
internal val LocalUiStyle = staticCompositionLocalOf { UiStyle.MIUIX }

/** Whether the app is dark right now (for things outside the theme, like the preview). */
internal val LocalDarkTheme = staticCompositionLocalOf { true }

/** Colors come from Monet or a chosen color (not from the fixed palette). */
internal val LocalDynamicColor = staticCompositionLocalOf { false }

@Composable
internal fun AppTheme(appearance: Appearance, content: @Composable () -> Unit) {
    val dark = when (appearance.colorMode) {
        ColorMode.SYSTEM -> isSystemInDarkTheme()
        ColorMode.LIGHT -> false
        ColorMode.DARK, ColorMode.AMOLED -> true
    }
    val amoled = appearance.colorMode == ColorMode.AMOLED
    val dynamic = appearance.monet || appearance.keyColor != 0
    CompositionLocalProvider(
        LocalUiStyle provides appearance.style,
        LocalDarkTheme provides dark,
        LocalDynamicColor provides dynamic,
    ) {
        when (appearance.style) {
            UiStyle.MIUIX -> MiuixAppTheme(appearance, dark, amoled, content)
            // Material 3 Expressive (like the Horizon launcher): bouncy animations.
            UiStyle.MATERIAL -> MaterialExpressiveTheme(
                colorScheme = materialScheme(appearance, dark, amoled),
                motionScheme = MotionScheme.expressive(),
                typography = CompactTypography,
                content = content,
            )
        }
    }
}

@Composable
private fun MiuixAppTheme(appearance: Appearance, dark: Boolean, amoled: Boolean, content: @Composable () -> Unit) {
    // Miuix only uses keyColor, palette and spec in the Monet modes: with a
    // chosen color Monet is used too, seeded with that color instead of the wallpaper.
    val monetMode = appearance.keyColor != 0 || appearance.monet
    val mode = when {
        monetMode -> if (dark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight
        else -> if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light
    }
    val controller = remember(appearance, dark) {
        ThemeController(
            colorSchemeMode = mode,
            // With a chosen color, Miuix builds the palette from it.
            keyColor = if (appearance.keyColor != 0) Color(appearance.keyColor) else null,
            colorSpec = if (appearance.spec2025) ThemeColorSpec.Spec2025 else ThemeColorSpec.Spec2021,
            paletteStyle = ThemePaletteStyle.valueOf(appearance.palette.name),
            isDark = dark,
        )
    }
    MiuixTheme(controller = controller) {
        if (!amoled) {
            content()
        } else {
            // Pure black backgrounds and surfaces; the rest of the palette stays.
            val c = MiuixTheme.colorScheme
            MiuixTheme(colors = c.copy(background = Color.Black, surface = Color.Black), content = content)
        }
    }
}

@Composable
private fun materialScheme(appearance: Appearance, dark: Boolean, amoled: Boolean): ColorScheme {
    val context = LocalContext.current
    val base = when {
        appearance.keyColor == 0 && appearance.monet ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> remember(appearance, dark) {
            schemeFromSeed(
                seed = if (appearance.keyColor != 0) appearance.keyColor else Appearance.DEFAULT_KEY_COLOR,
                style = appearance.palette,
                dark = dark,
                spec2025 = appearance.spec2025,
            )
        }
    }
    return if (!amoled) base else base.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0A),
        surfaceContainer = Color(0xFF111111),
        surfaceContainerHigh = Color(0xFF181818),
        surfaceContainerHighest = Color(0xFF202020),
    )
}

/**
 * Material's type scale is meant for large screens; like in the Horizon
 * launcher, the large styles shrink more than body text.
 */
private val CompactTypography = Typography().run {
    fun TextStyle.scaled(f: Float) = copy(fontSize = fontSize * f, lineHeight = lineHeight * f)
    Typography(
        displayLarge = displayLarge.scaled(0.75f),
        displayMedium = displayMedium.scaled(0.75f),
        displaySmall = displaySmall.scaled(0.75f),
        headlineLarge = headlineLarge.scaled(0.8f),
        headlineMedium = headlineMedium.scaled(0.8f),
        headlineSmall = headlineSmall.scaled(0.85f),
        titleLarge = titleLarge.scaled(0.85f),
        titleMedium = titleMedium.scaled(0.9f),
        titleSmall = titleSmall.scaled(0.92f),
        bodyLarge = bodyLarge.scaled(0.9f),
        bodyMedium = bodyMedium.scaled(0.92f),
        bodySmall = bodySmall,
        labelLarge = labelLarge.scaled(0.92f),
        labelMedium = labelMedium,
        labelSmall = labelSmall,
    )
}

/** A full Material 3 scheme from one color, using the Material You algorithm. */
private fun schemeFromSeed(seed: Int, style: PaletteStyle, dark: Boolean, spec2025: Boolean): ColorScheme {
    val hct = Hct.fromInt(seed)
    val spec = if (spec2025) ColorSpec.SpecVersion.SPEC_2025 else ColorSpec.SpecVersion.SPEC_2021
    val s: DynamicScheme = when (style) {
        PaletteStyle.TonalSpot -> SchemeTonalSpot(hct, dark, 0.0, spec)
        PaletteStyle.Neutral -> SchemeNeutral(hct, dark, 0.0, spec)
        PaletteStyle.Vibrant -> SchemeVibrant(hct, dark, 0.0, spec)
        PaletteStyle.Expressive -> SchemeExpressive(hct, dark, 0.0, spec)
        PaletteStyle.Rainbow -> SchemeRainbow(hct, dark, 0.0)
        PaletteStyle.FruitSalad -> SchemeFruitSalad(hct, dark, 0.0)
        PaletteStyle.Monochrome -> SchemeMonochrome(hct, dark, 0.0)
        PaletteStyle.Fidelity -> SchemeFidelity(hct, dark, 0.0)
        PaletteStyle.Content -> SchemeContent(hct, dark, 0.0)
    }
    val m = MaterialDynamicColors()
    fun c(d: DynamicColor) = Color(d.getArgb(s))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c(m.primary()), onPrimary = c(m.onPrimary()),
        primaryContainer = c(m.primaryContainer()), onPrimaryContainer = c(m.onPrimaryContainer()),
        inversePrimary = c(m.inversePrimary()),
        secondary = c(m.secondary()), onSecondary = c(m.onSecondary()),
        secondaryContainer = c(m.secondaryContainer()), onSecondaryContainer = c(m.onSecondaryContainer()),
        tertiary = c(m.tertiary()), onTertiary = c(m.onTertiary()),
        tertiaryContainer = c(m.tertiaryContainer()), onTertiaryContainer = c(m.onTertiaryContainer()),
        background = c(m.background()), onBackground = c(m.onBackground()),
        surface = c(m.surface()), onSurface = c(m.onSurface()),
        surfaceVariant = c(m.surfaceVariant()), onSurfaceVariant = c(m.onSurfaceVariant()),
        surfaceTint = c(m.surfaceTint()),
        inverseSurface = c(m.inverseSurface()), inverseOnSurface = c(m.inverseOnSurface()),
        error = c(m.error()), onError = c(m.onError()),
        errorContainer = c(m.errorContainer()), onErrorContainer = c(m.onErrorContainer()),
        outline = c(m.outline()), outlineVariant = c(m.outlineVariant()),
        scrim = c(m.scrim()),
        surfaceBright = c(m.surfaceBright()), surfaceDim = c(m.surfaceDim()),
        surfaceContainerLowest = c(m.surfaceContainerLowest()),
        surfaceContainerLow = c(m.surfaceContainerLow()),
        surfaceContainer = c(m.surfaceContainer()),
        surfaceContainerHigh = c(m.surfaceContainerHigh()),
        surfaceContainerHighest = c(m.surfaceContainerHighest()),
    )
}
