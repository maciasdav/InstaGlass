package io.github.maciasdav.instaglass.settings

import android.content.Context
import android.content.pm.PackageManager

/**
 * The installed Instagram version and what depends on it.
 *
 * Instagram 452 brings its own floating tab bar (a pill without blur),
 * switched on from Instagram's servers through MobileConfig. Inside
 * Instagram it's detected by looking at the bar (see BarLayout); the version
 * is only used by the app's preview, which can't see that.
 */
internal object InstagramVersion {

    const val PACKAGE = "com.instagram.android"

    /** First version with Instagram's own floating bar. */
    const val FLOATING_BAR_SINCE = 452

    /** How far Instagram raises its floating bar above the system bar. */
    const val FLOATING_BAR_OFFSET_DP = 32f

    /** Major version (459 from 459.0.0.0.17), or null if it isn't installed or can't be read. */
    fun major(context: Context): Int? = try {
        context.packageManager.getPackageInfo(PACKAGE, 0).versionName
            ?.substringBefore('.')?.toIntOrNull()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** Base gap below the capsule: the one of Instagram's floating bar, or 0 on older versions. */
    fun baseBottomOffsetDp(context: Context): Float {
        val major = major(context) ?: return 0f
        return if (major >= FLOATING_BAR_SINCE) FLOATING_BAR_OFFSET_DP else 0f
    }
}
