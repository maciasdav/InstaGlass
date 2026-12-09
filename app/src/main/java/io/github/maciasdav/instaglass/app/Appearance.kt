package io.github.maciasdav.instaglass.app

import android.content.SharedPreferences

/** Which library draws the app (like the KernelSU manager). */
internal enum class UiStyle(val title: String) {
    MIUIX("HyperOS (Miuix)"),
    MATERIAL("Material 3"),
}

internal enum class ColorMode(val title: String) {
    SYSTEM("Follow system"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED black"),
}

/** Material You palette styles (same names in Miuix and material-color-utilities). */
internal enum class PaletteStyle(val title: String) {
    TonalSpot("Tonal spot"),
    Neutral("Neutral"),
    Vibrant("Vibrant"),
    Expressive("Expressive"),
    Rainbow("Rainbow"),
    FruitSalad("Fruit salad"),
    Monochrome("Monochrome"),
    Fidelity("Fidelity"),
    Content("Content"),
}

/**
 * The settings app's appearance. Stored in the same file as the module
 * settings with a `ui_` prefix; the module doesn't read those keys.
 */
internal data class Appearance(
    val style: UiStyle = UiStyle.MIUIX,
    val colorMode: ColorMode = ColorMode.SYSTEM,
    /** Wallpaper colors (Material You). Ignored if there is a [keyColor]. */
    val monet: Boolean = true,
    /** Chosen main color; 0 = none (Monet or the default). */
    val keyColor: Int = 0,
    val palette: PaletteStyle = PaletteStyle.TonalSpot,
    /** 2025 color spec (Material 3 Expressive) instead of the 2021 one. */
    val spec2025: Boolean = false,
) {
    fun save(prefs: SharedPreferences) {
        prefs.edit()
            .putString(K_STYLE, style.name)
            .putString(K_MODE, colorMode.name)
            .putBoolean(K_MONET, monet)
            .putInt(K_KEY, keyColor)
            .putString(K_PALETTE, palette.name)
            .putBoolean(K_SPEC, spec2025)
            .apply()
    }

    companion object {
        private const val K_STYLE = "ui_style"
        private const val K_MODE = "ui_color_mode"
        private const val K_MONET = "ui_monet"
        private const val K_KEY = "ui_key_color"
        private const val K_PALETTE = "ui_palette"
        private const val K_SPEC = "ui_spec_2025"

        /** Instagram pink: the default main color when there's no Monet and none chosen. */
        const val DEFAULT_KEY_COLOR = 0xFFE1306C.toInt()

        /** Suggested colors for the picker. */
        val SWATCHES = listOf(
            0xFFE1306C, 0xFFF77737, 0xFFFCAF45, 0xFF833AB4, 0xFF405DE6,
            0xFF1E88E5, 0xFF00ACC1, 0xFF43A047, 0xFF7CB342, 0xFF8D6E63,
            0xFF757575, 0xFFE53935,
        ).map { it.toInt() }

        fun load(prefs: SharedPreferences): Appearance {
            fun <T : Enum<T>> enum(key: String, values: Array<T>, default: T): T =
                values.firstOrNull { it.name == prefs.getString(key, null) } ?: default
            return Appearance(
                style = enum(K_STYLE, UiStyle.entries.toTypedArray(), UiStyle.MIUIX),
                colorMode = enum(K_MODE, ColorMode.entries.toTypedArray(), ColorMode.SYSTEM),
                monet = prefs.getBoolean(K_MONET, true),
                keyColor = prefs.getInt(K_KEY, 0),
                palette = enum(K_PALETTE, PaletteStyle.entries.toTypedArray(), PaletteStyle.TonalSpot),
                spec2025 = prefs.getBoolean(K_SPEC, false),
            )
        }
    }
}
