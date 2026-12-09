package io.github.maciasdav.instaglass.settings

import android.content.SharedPreferences
import kotlin.reflect.KMutableProperty0

/**
 * The settings catalog: the single source used by the app (to draw its
 * controls) and by the module (to read the values inside Instagram).
 *
 * Each setting points to a [GlassParams] field: its default is whatever
 * that field holds when the class loads.
 *
 * Storage: the app's [PREFS_NAME] SharedPreferences, in LSPosed/Vector's
 * "new XSharedPreferences" mode (xposedsharedprefs meta-data): the app writes
 * with MODE_WORLD_READABLE and the module reads it with XSharedPreferences
 * from Instagram's process.
 */
internal object Settings {

    const val PREFS_NAME = "settings"

    enum class Section(val title: String) {
        FEATURES("Features"),
        CAPSULE("Capsule"),
        PILL("Pill"),
        TOUCH("Touch"),
        SCROLL("Scrolling"),
        TABLET("Tablet"),
    }

    sealed class Setting(
        val key: String,
        val title: String,
        val section: Section,
        val summary: String?,
        /** The change shows after restarting Instagram, not when coming back to it. */
        val needsRestart: Boolean,
    )

    class Bool(
        key: String, title: String, section: Section, summary: String? = null,
        needsRestart: Boolean = false,
        val field: KMutableProperty0<Boolean>,
    ) : Setting(key, title, section, summary, needsRestart) {
        val default = field.get()
    }

    class Number(
        key: String, title: String, section: Section, summary: String? = null,
        needsRestart: Boolean = false,
        val field: KMutableProperty0<Float>,
        val min: Float,
        val max: Float,
        /** How to show the value: "dp", "%" (0..1 → 0..100 %), "×" or "". */
        val unit: String = "",
    ) : Setting(key, title, section, summary, needsRestart) {
        val default = field.get()
    }

    private val P = GlassParams

    val all: List<Setting> = listOf(
        // ---- Features ----
        Bool("floating_bar", "Floating bar", Section.FEATURES,
            "Content scrolls underneath a glass capsule.", needsRestart = true, field = P::FLOATING_BAR),
        Bool("pill_drag", "Drag the pill", Section.FEATURES,
            "Slide your finger along the bar to switch tabs.", needsRestart = true, field = P::PILL_DRAG),
        Bool("compact_on_scroll", "Shrink on scroll", Section.FEATURES,
            "The bar shrinks when scrolling down and comes back when scrolling up.", needsRestart = true, field = P::COMPACT_ON_SCROLL),
        Bool("reels_lift_ui", "Reels: buttons above the capsule", Section.FEATURES,
            field = P::REELS_LIFT_UI),
        Bool("reels_fill_video", "Full-screen Reels", Section.FEATURES,
            field = P::REELS_FILL_VIDEO),
        Bool("render_thread", "Animate on the RenderThread", Section.FEATURES,
            "The pill and the bar keep moving while Instagram is busy opening a tab.", needsRestart = true,
            field = P::RENDER_THREAD),
        Bool("chromatic_aberration", "Chromatic aberration", Section.CAPSULE,
            "Splits colors slightly at the edge of the lens.", field = P::CHROMATIC_ABERRATION),
        Bool("rail_glass", "Glass side rail", Section.FEATURES,
            "Tablets and wide windows.", needsRestart = true, field = P::RAIL_GLASS),

        // ---- Capsule ----
        Number("capsule_height", "Height", Section.CAPSULE, needsRestart = true,
            field = P::CAPSULE_HEIGHT_DP, min = 40f, max = 72f, unit = "dp"),
        Number("capsule_margin", "Side margin", Section.CAPSULE,
            field = P::CAPSULE_MARGIN_H_DP, min = 0f, max = 48f, unit = "dp"),
        Number("capsule_margin_bottom", "Bottom margin", Section.CAPSULE,
            "Extra space below the capsule. 0 puts it where Instagram puts its own bar.",
            field = P::CAPSULE_MARGIN_BOTTOM_DP, min = -InstagramVersion.FLOATING_BAR_OFFSET_DP, max = 48f, unit = "dp"),
        Number("capsule_blur", "Blur", Section.CAPSULE,
            field = P::CAPSULE_BLUR_DP, min = 0f, max = 24f, unit = "dp"),
        Number("capsule_saturation", "Saturation", Section.CAPSULE,
            field = P::CAPSULE_SATURATION, min = 0f, max = 2.5f, unit = "×"),
        Number("capsule_lens_height", "Lens width", Section.CAPSULE,
            "How much of the edge bends light.", field = P::CAPSULE_LENS_HEIGHT_DP, min = 0f, max = 48f, unit = "dp"),
        Number("capsule_lens_amount", "Lens strength", Section.CAPSULE,
            field = P::CAPSULE_LENS_AMOUNT_DP, min = 0f, max = 48f, unit = "dp"),
        Number("capsule_tint", "Tint (dark theme)", Section.CAPSULE,
            field = P::CAPSULE_TINT_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("capsule_tint_light", "Tint (light theme)", Section.CAPSULE,
            field = P::CAPSULE_TINT_ALPHA_LIGHT, min = 0f, max = 1f, unit = "%"),
        Number("capsule_edge", "Outline", Section.CAPSULE,
            field = P::CAPSULE_EDGE_ALPHA, min = 0f, max = 0.5f, unit = "%"),
        Number("rim_alpha", "Rim highlight", Section.CAPSULE,
            field = P::RIM_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("video_blur", "Blur over videos", Section.CAPSULE,
            "0 = off.", field = P::VIDEO_BLUR_RADIUS_DP, min = 0f, max = 40f, unit = "dp"),

        // ---- Pill ----
        Number("pill_tint", "Fill (dark theme)", Section.PILL,
            field = P::TINT_ALPHA, min = 0f, max = 0.5f, unit = "%"),
        Number("pill_tint_light", "Fill (light theme)", Section.PILL,
            field = P::TINT_ALPHA_LIGHT, min = 0f, max = 0.5f, unit = "%"),
        Number("pill_inset_h", "Side inset", Section.PILL,
            field = P::PILL_INSET_H_DP, min = 0f, max = 16f, unit = "dp"),
        Number("pill_inset_v", "Top and bottom inset", Section.PILL,
            field = P::PILL_INSET_V_DP, min = 0f, max = 16f, unit = "dp"),
        Number("pill_lift", "Growth while moving", Section.PILL,
            field = P::PILL_LIFT_DP, min = 0f, max = 16f, unit = "dp"),
        Number("pill_squash", "Flatten while moving", Section.PILL,
            "How much the pill flattens when it moves fast.",
            field = P::PILL_SQUASH, min = 0f, max = 1f, unit = "%"),

        // ---- Touch ----
        Number("press_scale", "Grow on press", Section.TOUCH,
            field = P::PRESS_SCALE, min = 0f, max = 0.08f, unit = "%"),
        Number("press_glow", "Glow under finger", Section.TOUCH,
            field = P::PRESS_GLOW_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("press_glow_radius", "Glow size", Section.TOUCH,
            field = P::PRESS_GLOW_RADIUS_DP, min = 16f, max = 160f, unit = "dp"),
        Number("press_stretch", "Stretch while dragging", Section.TOUCH,
            "Along the tabs.", field = P::PRESS_STRETCH, min = 0f, max = 0.05f, unit = "%"),
        Number("press_stretch_across", "Vertical stretch while dragging", Section.TOUCH,
            field = P::PRESS_STRETCH_ACROSS, min = 0f, max = 0.02f, unit = "%"),
        Number("press_shift_across", "Vertical follow", Section.TOUCH,
            "How far the bar follows your finger up and down.",
            field = P::PRESS_MAX_SHIFT_ACROSS_DP, min = 0f, max = 5f, unit = "dp"),

        // ---- Scroll ----
        Number("compact_scale", "Shrunk size", Section.SCROLL,
            field = P::COMPACT_SCALE, min = 0.6f, max = 1f, unit = "%"),
        Number("compact_trigger", "Scroll distance to shrink", Section.SCROLL,
            field = P::COMPACT_TRIGGER_DP, min = 4f, max = 96f, unit = "dp"),

        // ---- Tablet ----
        Number("rail_margin", "Rail capsule margin", Section.TABLET,
            field = P::RAIL_CAPSULE_MARGIN_H_DP, min = 0f, max = 24f, unit = "dp"),
        Number("rail_pill_inset", "Rail pill inset", Section.TABLET,
            field = P::RAIL_PILL_INSET_H_DP, min = 0f, max = 24f, unit = "dp"),
    )

    /** Goes up with every applied change; anything cached from the settings compares against it. */
    @Volatile
    var version = 0
        private set

    /** A setting changed live (the app preview): invalidate cached work. */
    fun touch() {
        version++
    }

    /** Resets [GlassParams] to the defaults. */
    fun resetFields() {
        for (s in all) {
            when (s) {
                is Bool -> s.field.set(s.default)
                is Number -> s.field.set(s.default)
            }
        }
        version++
    }

    /** Copies the saved values into [GlassParams]. Missing ones keep their default. */
    fun apply(prefs: SharedPreferences) {
        for (s in all) {
            when (s) {
                is Bool -> s.field.set(prefs.getBoolean(s.key, s.default))
                is Number -> s.field.set(prefs.getFloat(s.key, s.default))
            }
        }
        version++
    }
}
