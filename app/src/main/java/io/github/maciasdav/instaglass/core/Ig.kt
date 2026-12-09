package io.github.maciasdav.instaglass.core

import android.view.View
import android.view.ViewGroup

/**
 * What we know about Instagram. Everything is looked up by resource name
 * (stable across versions), never by obfuscated classes.
 */
internal object Ig {

    const val PACKAGE = "com.instagram.android"

    /** The tabs of the bottom bar, in order. */
    val TAB_NAMES = listOf("feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab")

    /** Tabs that open another screen instead of switching tabs: their tap goes straight through. */
    val NO_PILL_TABS = setOf("creation_tab")

    /** Instagram's resources don't change while the process lives. */
    private val ids = HashMap<String, Int>()

    /** ID of resource [name], or 0 if this Instagram version doesn't have it. */
    fun id(view: View, name: String): Int =
        ids.getOrPut(name) { view.resources.getIdentifier(name, "id", PACKAGE) }

    fun find(root: View, name: String): View? =
        id(root, name).takeIf { it != 0 }?.let { root.findViewById(it) }

    fun nameOf(view: View): String = try {
        view.resources.getResourceEntryName(view.id)
    } catch (t: Throwable) {
        view.javaClass.simpleName
    }

    /** Instagram marks the active tab on the container or on its icon. */
    fun isSelected(view: View): Boolean {
        if (view.isSelected || view.isActivated) return true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i) ?: continue
                if (child.isSelected || child.isActivated) return true
            }
        }
        return false
    }

    fun isAncestor(ancestor: View, view: View): Boolean {
        var p = view.parent
        while (p is View) {
            if (p === ancestor) return true
            p = p.parent
        }
        return false
    }
}
