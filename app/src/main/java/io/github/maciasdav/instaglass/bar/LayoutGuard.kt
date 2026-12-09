package io.github.maciasdav.instaglass.bar

import android.view.View
import android.view.ViewGroup
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.Hooks
import io.github.maciasdav.instaglass.core.Ig
import java.util.WeakHashMap

/**
 * Pins the bottom margin (and the height) of a few Instagram views: with the
 * classic bar, and the content margin in Reels.
 *
 * Instagram sets its margins again whenever the tab changes. Fixing them
 * after layout makes the bar jump for a frame. Instead, the hooks on
 * View.setLayoutParams and ViewGroup.measureChildWithMargins go through
 * here: if the view is registered, the value is rewritten before it's
 * applied and the size never actually changes.
 */
internal object LayoutGuard {

    class Rule(
        /** The bottom margin the view must have right now. */
        val bottomMargin: () -> Int,
        /** The height it must have, or null to leave it alone. */
        val height: (() -> Int)? = null,
        /** Gets the margin Instagram was trying to set (before rewriting it). */
        val onIncomingMargin: (Int) -> Unit = {},
        /** Gets the height Instagram was trying to set. */
        val onIncomingHeight: (Int) -> Unit = {},
    )

    private val rules = WeakHashMap<View, Rule>()

    fun register(view: View, rule: Rule) {
        Hooks.ensureLayoutHooks()
        rules[view] = rule
    }

    fun unregister(view: View) {
        rules.remove(view)
    }

    fun beforeSetLayoutParams(view: View, lp: ViewGroup.LayoutParams?) {
        if (rules.isEmpty() || lp == null) return
        val rule = rules[view] ?: return
        fix(view, rule, lp, "intercepted")
    }

    /**
     * Instagram also changes some margins by writing the field and requesting
     * a layout, without going through setLayoutParams. Every container reads
     * its children's margins in measureChildWithMargins: fix them there,
     * before measuring.
     */
    fun beforeMeasureChild(child: View) {
        if (rules.isEmpty()) return
        val rule = rules[child] ?: return
        val lp = child.layoutParams ?: return
        fix(child, rule, lp, "fixed on measure")
    }

    private fun fix(view: View, rule: Rule, lp: ViewGroup.LayoutParams, how: String) {
        rule.height?.invoke()?.let { want ->
            if (want > 0 && lp.height != want) {
                rule.onIncomingHeight(lp.height)
                GlassLog.i("$how: ${Ig.nameOf(view)} height ${lp.height} -> $want")
                lp.height = want
            }
        }
        val margins = lp as? ViewGroup.MarginLayoutParams ?: return
        val want = rule.bottomMargin()
        if (margins.bottomMargin != want) {
            rule.onIncomingMargin(margins.bottomMargin)
            GlassLog.i("$how: ${Ig.nameOf(view)} mar.bottom ${margins.bottomMargin} -> $want")
            margins.bottomMargin = rule.bottomMargin()
        }
    }
}
