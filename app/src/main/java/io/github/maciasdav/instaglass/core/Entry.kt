package io.github.maciasdav.instaglass.core

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.maciasdav.instaglass.bar.WindowWatcher
import io.github.maciasdav.instaglass.settings.ModulePrefs

/** Module entry point (assets/xposed_init). */
class Entry : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != Ig.PACKAGE) return
        // Instagram has helper processes (:mqtt...); only the UI one matters.
        if (lpparam.processName != Ig.PACKAGE) return
        // Off at startup: not a single hook, Instagram runs as if the module weren't there.
        if (Debug.isOff) {
            GlassLog.i("disabled by debug.igglass.off: no hooks")
            return
        }
        GlassLog.i("module loaded in ${lpparam.processName}")
        safe("reading settings") { ModulePrefs.load() }
        WindowWatcher.refreshEnabled()
        Hooks.installBase()
    }
}
