package io.github.maciasdav.instaglass.core

import android.util.Log

/** The whole module logs under this tag: `adb logcat -s IGGlass`. */
internal object GlassLog {
    const val TAG = "IGGlass"

    fun i(msg: String) = Log.i(TAG, msg)

    fun w(msg: String, t: Throwable? = null) = Log.w(TAG, msg, t)

    /** Only with `setprop debug.igglass.trace 1` (read once per Instagram start). */
    fun trace(msg: String) {
        if (Debug.trace) Log.d(TAG, msg)
    }
}

/**
 * Runs [block] and swallows any exception. Everything that runs inside
 * Instagram goes through here: a module bug ends up in logcat and never
 * reaches Instagram.
 */
internal inline fun safe(what: String, block: () -> Unit) {
    try {
        block()
    } catch (t: Throwable) {
        GlassLog.w("failed: $what", t)
    }
}
