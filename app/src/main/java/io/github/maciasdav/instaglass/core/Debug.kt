package io.github.maciasdav.instaglass.core

/**
 * Switches you can flip from a computer, without reinstalling:
 *
 *   adb shell setprop debug.igglass.off 1     # no hooks at all (on the next Instagram start)
 *   adb shell setprop debug.igglass.dump 1    # dumps the view tree on every onResume
 *   adb shell setprop debug.igglass.tablet 1  # treats the bar as if it were a tablet's
 *   adb shell setprop debug.igglass.trace 1   # logs every animation (on the next Instagram start)
 *
 * `debug.*` properties can be written by the shell user without root and
 * read by any app.
 */
internal object Debug {

    private val getProp by lazy {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java, String::class.java)
    }

    val isOff: Boolean get() = flag("debug.igglass.off")
    val dump: Boolean get() = flag("debug.igglass.dump")
    val forceTablet: Boolean get() = flag("debug.igglass.tablet")

    /** Read once: [GlassLog.trace] runs on every animation. */
    val trace: Boolean by lazy { flag("debug.igglass.trace") }

    private fun flag(prop: String): Boolean = try {
        getProp.invoke(null, prop, "0") == "1"
    } catch (t: Throwable) {
        false
    }
}
