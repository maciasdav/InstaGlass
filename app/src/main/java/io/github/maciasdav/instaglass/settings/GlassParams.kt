package io.github.maciasdav.instaglass.settings

/**
 * Every tunable parameter, in one place. The values here are the defaults;
 * the ones listed in [Settings] can be changed from the app, and inside
 * Instagram [ModulePrefs] applies them when you come back to it.
 *
 * Spring constants live next to their physics (BarTransform, PillMotion).
 */
internal object GlassParams {

    // --- Features --------------------------------------------------------------

    /** The bar is a floating glass capsule with the content scrolling underneath. */
    @JvmField var FLOATING_BAR = true

    /** Drag the pill with your finger between tabs. */
    @JvmField var PILL_DRAG = true

    /**
     * The pill and the bar's spring-back run on Android's RenderThread: they
     * stay smooth even while Instagram blocks its main thread (the first time
     * it opens a tab it takes 300-650 ms).
     */
    @JvmField var RENDER_THREAD = true

    /**
     * Without the RenderThread, a tap on another tab reaches Instagram this
     * long after, once the pill has landed on the main thread.
     */
    @JvmField var TAB_SWITCH_DELAY_MS = 250L

    // --- Reels -------------------------------------------------------------------

    /** Reels: the video goes all the way down and its UI is lifted above the capsule. */
    @JvmField var REELS_LIFT_UI = true

    /** Reels slightly shorter than the page are enlarged to fill it (the sides go off-screen). */
    @JvmField var REELS_FILL_VIDEO = true

    /** Maximum fill scale: a 9:16 video on a 20:9 screen needs ~1.2. */
    @JvmField var REELS_FILL_MAX_SCALE = 1.3f

    /** Gap between the lifted UI and the capsule. */
    @JvmField var REELS_UI_GAP_DP = 4f

    /**
     * Views Instagram anchors to the bottom edge of the content that would
     * end up behind the capsule: they are lifted above it. The camera bubble
     * of instant snaps in Messages (Instagram 456+).
     */
    val LIFT_ABOVE_CAPSULE = listOf("direct_quick_snap_consumption_preview")

    // --- Touch response -------------------------------------------------------------

    /** How much the bar grows when pressed (0.02 = 2 %). */
    @JvmField var PRESS_SCALE = 0.02f

    /** Maximum opacity of the glow under the finger. */
    @JvmField var PRESS_GLOW_ALPHA = 0.25f

    @JvmField var PRESS_GLOW_RADIUS_DP = 64f

    /**
     * How far the bar follows the finger at most (never reached: rubber-band
     * resistance): along the tabs, and much less across them.
     */
    @JvmField var PRESS_MAX_SHIFT_DP = 5f
    @JvmField var PRESS_MAX_SHIFT_ACROSS_DP = 1f

    /** Stretch while pulling: along the tabs (0.015 = 1.5 %), and a hint across them. */
    @JvmField var PRESS_STRETCH = 0.015f
    @JvmField var PRESS_STRETCH_ACROSS = 0.002f

    /**
     * How much a stretch on one axis thins the other one (0.15 = 15 % of the
     * stretch). Kept small so the bar barely deforms across the tabs.
     */
    @JvmField var PRESS_THINNING = 0.15f

    // --- Shrink on scroll -----------------------------------------------------------

    @JvmField var COMPACT_ON_SCROLL = true

    /** Size of the shrunk bar (0.86 = 86 %). */
    @JvmField var COMPACT_SCALE = 0.86f

    /** How much further down the shrunk bar drops. */
    @JvmField var COMPACT_DROP_DP = 4f

    /** Accumulated scroll down to shrink, and up to come back. */
    @JvmField var COMPACT_TRIGGER_DP = 24f
    @JvmField var EXPAND_TRIGGER_DP = 12f

    /** Tabs where the bar never shrinks. */
    val NO_COMPACT_TABS = setOf("clips_tab")

    // --- Capsule --------------------------------------------------------------------

    /** Capsule height (iOS: ~54dp; Instagram's tabs are 47dp). */
    @JvmField var CAPSULE_HEIGHT_DP = 54f

    /** Gap between the capsule and the sides of the screen (iOS: ~21dp). */
    @JvmField var CAPSULE_MARGIN_H_DP = 21f

    /**
     * Extra space below the capsule. 0 = where Instagram puts its floating
     * bar (or right above the system bar with the classic bar).
     */
    @JvmField var CAPSULE_MARGIN_BOTTOM_DP = 0f

    /** Gap between the capsule's ends and the first/last tab. */
    @JvmField var CAPSULE_PADDING_H_DP = 0f

    /** Thin, even outline (0 = none). */
    @JvmField var CAPSULE_EDGE_ALPHA = 0.12f

    /** Fraction of the resolution at which the backdrop is captured and processed. */
    @JvmField var CAPSULE_RESOLUTION_SCALE = 0.33f

    @JvmField var CAPSULE_BLUR_DP = 8f

    /** 1 = original colors, 1.5 = more vivid. */
    @JvmField var CAPSULE_SATURATION = 1.5f

    /** Lens at the edge: width of the bent band, and strength. */
    @JvmField var CAPSULE_LENS_HEIGHT_DP = 18f
    @JvmField var CAPSULE_LENS_AMOUNT_DP = 16f

    /** Splits colors at the edge, like a prism. */
    @JvmField var CHROMATIC_ABERRATION = true

    /** Color veil: almost black in dark theme, almost white (and more opaque) in light theme. */
    @JvmField var CAPSULE_TINT_ALPHA = 0.4f
    @JvmField var CAPSULE_TINT_ALPHA_LIGHT = 0.65f

    /** Compositor blur over videos (SurfaceView). 0 = sharp video. */
    @JvmField var VIDEO_BLUR_RADIUS_DP = 16f

    // --- Rim highlight -----------------------------------------------------------------

    @JvmField var RIM_WIDTH_DP = 0.5f
    @JvmField var RIM_ALPHA = 0.5f

    /** Where the light comes from (45 = top left and bottom right). */
    @JvmField var RIM_ANGLE_DEG = 45f
    @JvmField var RIM_FALLOFF = 1f

    // --- Pill ----------------------------------------------------------------------------

    /** Inset between the pill and its tab's sides, and the capsule's top/bottom (iOS: ~4dp). */
    @JvmField var PILL_INSET_H_DP = 4f
    @JvmField var PILL_INSET_V_DP = 4f

    /** How much taller it gets while travelling. More than 2 × [PILL_INSET_V_DP] pokes out of the capsule. */
    @JvmField var PILL_LIFT_DP = 6f

    /** How much the pill flattens across the bar while stretched by speed (0.3 = 30 % of the stretch). */
    @JvmField var PILL_SQUASH = 0.3f

    /** Fill: white on a dark capsule, black on a light one. */
    @JvmField var TINT_ALPHA = 0.16f
    @JvmField var TINT_ALPHA_LIGHT = 0.10f

    // --- Side rail (tablets / wide windows) -------------------------------------------------

    @JvmField var RAIL_GLASS = true
    @JvmField var RAIL_CAPSULE_MARGIN_H_DP = 6f
    @JvmField var RAIL_CAPSULE_PADDING_V_DP = 8f
    @JvmField var RAIL_PILL_INSET_H_DP = 10f
}
