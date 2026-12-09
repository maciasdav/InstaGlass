package io.github.maciasdav.instaglass.settings

import de.robv.android.xposed.XSharedPreferences
import io.github.maciasdav.instaglass.BuildConfig
import io.github.maciasdav.instaglass.core.GlassLog

/**
 * The app's settings, read from Instagram's process.
 *
 * With the xposedsharedprefs meta-data, LSPosed/Vector stores the app's
 * preferences somewhere the processes in scope can read.
 */
internal object ModulePrefs {

    private val prefs by lazy { XSharedPreferences(BuildConfig.APPLICATION_ID, Settings.PREFS_NAME) }

    fun load() {
        val p = prefs
        if (!p.file.canRead()) {
            GlassLog.w("settings not readable (${p.file}); using defaults")
            return
        }
        Settings.apply(p)
        GlassLog.i("settings loaded (${p.all.size} saved)")
    }

    fun reloadIfChanged() {
        val p = prefs
        if (!p.hasFileChanged()) return
        p.reload()
        Settings.apply(p)
        GlassLog.i("settings reloaded (${p.all.size} saved)")
    }
}
