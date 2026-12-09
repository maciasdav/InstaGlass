package io.github.maciasdav.instaglass.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.maciasdav.instaglass.bar.BarTransform
import io.github.maciasdav.instaglass.bar.DragLayer
import io.github.maciasdav.instaglass.core.safe
import io.github.maciasdav.instaglass.glass.CapsuleDrawable
import io.github.maciasdav.instaglass.glass.Theme
import io.github.maciasdav.instaglass.pill.PillFollower
import io.github.maciasdav.instaglass.pill.PillHost
import io.github.maciasdav.instaglass.settings.GlassParams
import io.github.maciasdav.instaglass.settings.InstagramVersion
import io.github.maciasdav.instaglass.settings.Settings
import kotlin.math.roundToInt

/** What the preview leaves below the bar in place of the system navigation bar. */
private const val PREVIEW_NAV_INSET_DP = 16f

/**
 * Preview of the floating bar, built from the same parts the module uses
 * inside Instagram (capsule, pill, press and drag) over a sample feed that
 * scrolls by itself. It reads [GlassParams] every frame: changing a setting
 * shows instantly.
 */
@SuppressLint("ViewConstructor")
internal class PreviewBarView(context: Context) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).roundToInt()

    /** Same base as inside Instagram, depending on the installed version. */
    private val baseBottomDp = InstagramVersion.baseBottomOffsetDp(context)

    /** Instagram theme the preview mimics (the app's light / dark selector). */
    var light = false
        set(value) {
            field = value
            setBackgroundColor(themeColor)
            tabs.forEach { ((it as FrameLayout).getChildAt(0)).invalidate() }
            Settings.touch()
        }

    private val themeColor get() = if (light) Color.WHITE else 0xFF0C1014.toInt()
    private val iconColor get() = if (light) Color.BLACK else Color.WHITE

    /** A preview post was liked (the app shows the follow invite). */
    var onLike: (() -> Unit)? = null

    private val content = FeedView(context, { light }, ::onFeedScrolled, { onLike?.invoke() })
    private val bar = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val tabs: List<View>
    private val transform = BarTransform(bar, vertical = false, renderThread = GlassParams.RENDER_THREAD)
    private val capsule = CapsuleDrawable(bar, { listOf(content) }, { themeColor }, transform, ::capsuleShape)
    private val capsuleRect = RectF()
    private lateinit var pill: PillHost
    private lateinit var follower: PillFollower

    init {
        setBackgroundColor(themeColor)
        clipChildren = false
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        tabs = Glyph.Kind.entries.mapIndexed { i, kind ->
            FrameLayout(context).apply {
                isClickable = true
                setOnClickListener { select(i) }
                addView(
                    ImageView(context).apply { setImageDrawable(Glyph(kind, density) { iconColor }) },
                    LayoutParams(dp(24f), dp(24f), Gravity.CENTER),
                )
                bar.addView(this, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            }
        }
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, dp(GlassParams.CAPSULE_HEIGHT_DP), Gravity.BOTTOM).apply {
            bottomMargin = dp(PREVIEW_NAV_INSET_DP + (baseBottomDp + GlassParams.CAPSULE_MARGIN_BOTTOM_DP).coerceAtLeast(0f))
        })
        bar.background = capsule
        // After adding the icons: the "selected" state only reaches children that already exist.
        select(0)

        pill = PillHost(bar, tabs, vertical = false, initialIndex = 0, renderThread = GlassParams.RENDER_THREAD, capsule = ::capsuleShape)
        pill.attach()
        follower = PillFollower(bar, pill.motion, ::selectedIndex) { "tab $it" }
        addView(
            DragLayer(context, bar, tabs, pill.motion, transform),
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    /** The capsule takes the bar's height, inset from the sides. */
    private fun capsuleShape(out: RectF): Boolean {
        val margin = GlassParams.CAPSULE_MARGIN_H_DP * density
        out.set(margin, 0f, bar.width - margin, bar.height.toFloat())
        return out.width() > 0f && out.height() > 0f
    }

    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        safe("preview") { onPreDraw() }
        true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDraw)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDraw)
        transform.reset()
        pill.motion.stop()
        super.onDetachedFromWindow()
    }

    /** Brings the bar to the current settings and records what's behind the capsule. */
    private fun onPreDraw() {
        val lp = bar.layoutParams as LayoutParams
        val h = dp(GlassParams.CAPSULE_HEIGHT_DP)
        // 16dp stand in for the system navigation bar; on top, the bottom margin setting.
        val bottom = dp(PREVIEW_NAV_INSET_DP + (baseBottomDp + GlassParams.CAPSULE_MARGIN_BOTTOM_DP).coerceAtLeast(0f))
        if (lp.height != h || lp.bottomMargin != bottom) {
            lp.height = h
            lp.bottomMargin = bottom
            bar.layoutParams = lp
        }
        val padH = dp(GlassParams.CAPSULE_MARGIN_H_DP + GlassParams.CAPSULE_PADDING_H_DP)
        if (bar.paddingLeft != padH || bar.paddingRight != padH) bar.setPadding(padH, 0, padH, 0)
        if (capsuleShape(capsuleRect)) transform.setFrame(capsuleRect, 0f)
        pill.refresh()
        pill.view.color = Theme.pillFill(themeColor, GlassParams.TINT_ALPHA, GlassParams.TINT_ALPHA_LIGHT)
        follower.update()
        capsule.updateBackdrop()
        // Settings can change at any moment: redraw the capsule.
        capsule.invalidateSelf()
    }

    /** Scrolling section: the bar shrinks when the feed scrolls down and comes back when it scrolls up, like in Instagram. */
    var demoCompact = false
        set(value) {
            field = value
            if (!value) transform.setCompact(false)
        }

    /** Scroll accumulated in the current direction (same as the module inside Instagram). */
    private var scrollAccum = 0f

    private fun onFeedScrolled(dy: Float) {
        if (!demoCompact) return
        if ((dy > 0) != (scrollAccum > 0)) scrollAccum = 0f
        scrollAccum += dy
        if (scrollAccum > GlassParams.COMPACT_TRIGGER_DP * density) {
            transform.setCompact(true)
        } else if (scrollAccum < -GlassParams.EXPAND_TRIGGER_DP * density) {
            transform.setCompact(false)
        }
    }

    private fun select(index: Int) {
        tabs.forEachIndexed { i, tab -> tab.isSelected = i == index }
    }

    private fun selectedIndex(): Int? = tabs.indexOfFirst { it.isSelected }.takeIf { it >= 0 }

    /**
     * A sample feed like Instagram's: posts with avatar and username, the
     * full-width photo and the action row, scrolling by themselves to show
     * the glass at work. The photos come from [PreviewPosts]; without them,
     * color gradients.
     */
    private class FeedView(
        context: Context,
        private val light: () -> Boolean,
        /** Every scroll, in px (positive = the content moves up, like scrolling down the feed). */
        private val onScrolled: (Float) -> Unit,
        /** A post was liked. */
        private val onLiked: () -> Unit,
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private fun dp(v: Float) = v * density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 600, false)
        }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val path = Path()
        private val rect = RectF()
        private val src = android.graphics.Rect()
        // Feed scroll in px. It scrolls by itself until a finger takes over.
        private var scroll = 0f
        private var autoScroll = true
        private var lastFrame = SystemClock.uptimeMillis()
        private val scroller = android.widget.OverScroller(context)
        private var tracker: android.view.VelocityTracker? = null
        private var lastY = 0f
        private val palettes = listOf(
            intArrayOf(0xFF833AB4.toInt(), 0xFFFD1D1D.toInt()),
            intArrayOf(0xFFFCAF45.toInt(), 0xFFE1306C.toInt()),
        )
        private val storyRing = intArrayOf(0xFFFEDA75.toInt(), 0xFFFA7E1E.toInt(), 0xFFD62976.toInt(), 0xFF962FBF.toInt())

        override fun onDraw(canvas: Canvas) {
            val images = PreviewPosts.images
            val posts = maxOf(2, images.size)
            val header = dp(52f)
            val actions = dp(44f)
            val photo = width * 0.9f
            val postH = header + photo + actions + dp(12f)
            val cycle = postH * posts
            advance(cycle)
            val offset = ((scroll % cycle) + cycle) % cycle
            val fg = if (light()) Color.BLACK else Color.WHITE
            heartHits.clear()
            var y = -offset
            var i = 0
            while (y < height + postH) {
                drawPost(canvas, y, header, photo, i % posts, images.getOrNull(i % posts), fg)
                y += postH
                i++
            }
            postInvalidateOnAnimation()
        }

        /** Advances one frame: auto-scroll (until the first touch) or a fling's momentum. */
        private fun advance(cycle: Float) {
            val now = SystemClock.uptimeMillis()
            val dt = (now - lastFrame).coerceAtMost(100) / 1000f
            lastFrame = now
            when {
                scroller.computeScrollOffset() -> {
                    val next = scroller.currY.toFloat()
                    scrollBy(next - scroll)
                }
                autoScroll -> scrollBy(dp(26f) * dt)
            }
        }

        private fun scrollBy(dy: Float) {
            if (dy == 0f) return
            scroll += dy
            onScrolled(dy)
        }

        /** Hearts drawn this frame (touch area → post), to know which one was tapped. */
        private val heartHits = ArrayList<Pair<RectF, Int>>()
        /** Liked posts, and when each one was tapped (for the bounce). */
        private val liked = HashMap<Int, Long>()
        private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var dragging = false

        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    autoScroll = false
                    scroller.forceFinished(true)
                    tracker?.recycle()
                    tracker = android.view.VelocityTracker.obtain()
                    lastY = event.y
                    downX = event.x
                    downY = event.y
                    dragging = false
                    // Don't let the settings list below steal the gesture.
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (!dragging && kotlin.math.abs(event.y - downY) > slop) dragging = true
                    if (dragging) {
                        // Dragging up moves the content up (like scrolling down the feed).
                        scrollBy(lastY - event.y)
                    }
                    lastY = event.y
                }
                android.view.MotionEvent.ACTION_UP -> {
                    if (dragging) fling(event) else tap(event.x, event.y)
                    tracker?.recycle()
                    tracker = null
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    tracker?.recycle()
                    tracker = null
                }
            }
            tracker?.addMovement(event)
            return true
        }

        private fun fling(event: android.view.MotionEvent) {
            val t = tracker ?: return
            t.addMovement(event)
            t.computeCurrentVelocity(1000)
            // Scrolling is endless (the feed repeats): no limits.
            scroller.fling(0, scroll.toInt(), 0, (-t.yVelocity).toInt(), 0, 0, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2)
        }

        /** Tapping the heart: like (red, with a bounce) or unlike. */
        private fun tap(x: Float, y: Float) {
            val post = heartHits.firstOrNull { it.first.contains(x, y) }?.second ?: return
            if (liked.remove(post) == null) {
                liked[post] = SystemClock.uptimeMillis()
                performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                onLiked()
            }
        }

        private fun drawPost(canvas: Canvas, top: Float, header: Float, photo: Float, index: Int, image: Bitmap?, fg: Int) {
            val w = width.toFloat()
            // Header: profile picture with the story ring, verified username and "⋯".
            val cx = dp(30f)
            val cy = top + header / 2
            paint.shader = android.graphics.SweepGradient(cx, cy, storyRing, null)
            canvas.drawCircle(cx, cy, dp(17f), paint)
            paint.shader = null
            paint.color = if (light()) Color.WHITE else 0xFF0C1014.toInt()
            canvas.drawCircle(cx, cy, dp(15f), paint)
            val avatar = PreviewPosts.avatar
            if (avatar != null) {
                canvas.save()
                path.rewind()
                path.addCircle(cx, cy, dp(13f), Path.Direction.CW)
                canvas.clipPath(path)
                rect.set(cx - dp(13f), cy - dp(13f), cx + dp(13f), cy + dp(13f))
                canvas.drawBitmap(avatar, null, rect, paint)
                canvas.restore()
            } else {
                paint.color = 0xFF8E8E93.toInt()
                canvas.drawCircle(cx, cy, dp(13f), paint)
            }
            text.color = fg
            text.textSize = dp(14f)
            val name = PreviewPosts.CREATOR
            canvas.drawText(name, dp(56f), cy + dp(5f), text)
            // Verified checkmark, like in Instagram.
            val bx = dp(56f) + text.measureText(name) + dp(12f)
            paint.color = 0xFF0095F6.toInt()
            canvas.drawCircle(bx, cy, dp(7f), paint)
            stroke.color = Color.WHITE
            stroke.strokeWidth = dp(1.6f)
            stroke.pathEffect = null
            canvas.drawLine(bx - dp(3f), cy, bx - dp(0.8f), cy + dp(2.4f), stroke)
            canvas.drawLine(bx - dp(0.8f), cy + dp(2.4f), bx + dp(3.4f), cy - dp(2.4f), stroke)
            paint.color = fg
            for (k in 0..2) canvas.drawCircle(w - dp(28f) + k * dp(6f), cy, dp(1.8f), paint)

            // The photo, full width (center crop), or a gradient.
            val pTop = top + header
            rect.set(0f, pTop, w, pTop + photo)
            if (image != null) {
                val scale = maxOf(w / image.width, photo / image.height)
                val sw = (w / scale).toInt()
                val sh = (photo / scale).toInt()
                val sx = (image.width - sw) / 2
                val sy = (image.height - sh) / 2
                src.set(sx, sy, sx + sw, sy + sh)
                canvas.drawBitmap(image, src, rect, paint)
            } else {
                val c = palettes[index % palettes.size]
                paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, c[0], c[1], Shader.TileMode.CLAMP)
                canvas.drawRect(rect, paint)
                paint.shader = null
            }

            // Actions: like, comment, share and save.
            val ay = pTop + photo + dp(22f)
            val s = dp(22f)
            stroke.color = fg
            stroke.strokeWidth = dp(2f)
            stroke.pathEffect = android.graphics.CornerPathEffect(s * 0.15f)
            var x = dp(14f)
            likedHeart(canvas, index, x, ay - s / 2, s)
            x += s + dp(14f)
            bubble(canvas, x, ay - s / 2, s)
            x += s + dp(14f)
            plane(canvas, x, ay - s / 2, s)
            bookmark(canvas, w - dp(14f) - s * 0.8f, ay - s / 2, s)
        }

        /**
         * The Material Icons heart ("favorite", in a 24×24 box), drawn as an
         * outline with round joins like Instagram's.
         */
        private val heartPath: Path = androidx.core.graphics.PathParser.createPathFromPathData(
            "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09" +
                "C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z",
        )
        private val heartMatrix = android.graphics.Matrix()

        /** A post's heart: outlined, or filled red with a bounce if liked. */
        private fun likedHeart(c: Canvas, post: Int, x: Float, y: Float, s: Float) {
            heartHits += RectF(x - dp(10f), y - dp(10f), x + s + dp(10f), y + s + dp(10f)) to post
            val since = liked[post] ?: return heart(c, x, y, s)
            // Bounce: grows to 1.3× and comes back in 350 ms.
            val t = ((SystemClock.uptimeMillis() - since) / 350f).coerceIn(0f, 1f)
            val pop = 1f + 0.3f * kotlin.math.sin(t * Math.PI.toFloat())
            c.save()
            c.scale(pop, pop, x + s / 2, y + s / 2)
            val color = stroke.color
            stroke.color = 0xFFFF3040.toInt()
            stroke.style = Paint.Style.FILL_AND_STROKE
            heart(c, x, y, s)
            stroke.style = Paint.Style.STROKE
            stroke.color = color
            c.restore()
        }

        private fun heart(c: Canvas, x: Float, y: Float, s: Float) {
            // The 24 box has a margin of 2: scale it so the heart takes up s.
            val k = s / 20f
            heartMatrix.setTranslate(-2f, -3f)
            heartMatrix.postScale(k, k)
            heartMatrix.postTranslate(x, y + s * 0.04f)
            path.rewind()
            heartPath.transform(heartMatrix, path)
            val effect = stroke.pathEffect
            stroke.pathEffect = null
            c.drawPath(path, stroke)
            stroke.pathEffect = effect
        }

        private fun bubble(c: Canvas, x: Float, y: Float, s: Float) {
            c.drawCircle(x + s / 2, y + s / 2, s * 0.44f, stroke)
            c.drawLine(x + s * 0.18f, y + s * 0.82f, x + s * 0.04f, y + s * 0.98f, stroke)
        }

        private fun plane(c: Canvas, x: Float, y: Float, s: Float) {
            path.rewind()
            path.moveTo(x + s * 0.47f, y + s * 0.65f)
            path.lineTo(x + s * 0.67f, y + s * 0.95f)
            path.lineTo(x + s * 0.95f, y + s * 0.05f)
            path.lineTo(x + s * 0.03f, y + s * 0.33f)
            path.lineTo(x + s * 0.41f, y + s * 0.58f)
            path.lineTo(x + s * 0.59f, y + s * 0.41f)
            c.drawPath(path, stroke)
        }

        private fun bookmark(c: Canvas, x: Float, y: Float, s: Float) {
            path.rewind()
            path.moveTo(x, y + s * 0.05f)
            path.lineTo(x + s * 0.8f, y + s * 0.05f)
            path.lineTo(x + s * 0.8f, y + s)
            path.lineTo(x + s * 0.4f, y + s * 0.66f)
            path.lineTo(x, y + s)
            path.close()
            c.drawPath(path, stroke)
        }
    }

    /**
     * Tab icons drawn like Instagram's: ~2.2 dp stroke, round joins and caps.
     * Selected = filled (the house with the door cut out, Reels with the play
     * cut out), like in the real app.
     */
    private class Glyph(
        private val kind: Kind,
        private val density: Float,
        private val color: () -> Int,
    ) : Drawable() {
        enum class Kind { HOME, REELS, SEND, SEARCH, PROFILE }

        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        }
        private val path = Path()
        private val r = RectF()

        override fun isStateful() = true
        override fun onStateChange(state: IntArray): Boolean = true.also { invalidateSelf() }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val s = b.width().toFloat()
            val selected = state.contains(android.R.attr.state_selected)
            val c = color()
            val sw = 2.2f * density
            stroke.color = c
            stroke.strokeWidth = sw
            // Round corners on every stroke, like Instagram's icons.
            stroke.pathEffect = android.graphics.CornerPathEffect(s * 0.12f)
            fill.color = c
            fill.pathEffect = stroke.pathEffect
            canvas.save()
            canvas.translate(b.left.toFloat(), b.top.toFloat())
            val layer = canvas.saveLayer(0f, 0f, s, s, null)
            fun p(x: Float, y: Float) = s * x to s * y
            when (kind) {
                Kind.HOME -> {
                    path.rewind()
                    val pts = listOf(
                        p(0.5f, 0.08f), p(0.92f, 0.42f), p(0.92f, 0.92f), p(0.64f, 0.92f),
                        p(0.64f, 0.66f), p(0.36f, 0.66f), p(0.36f, 0.92f), p(0.08f, 0.92f), p(0.08f, 0.42f),
                    )
                    path.moveTo(pts[0].first, pts[0].second)
                    pts.drop(1).forEach { path.lineTo(it.first, it.second) }
                    path.close()
                    if (selected) {
                        canvas.drawPath(path, fill)
                        canvas.drawPath(path, stroke)
                    } else {
                        canvas.drawPath(path, stroke)
                    }
                }
                Kind.REELS -> {
                    val inset = sw / 2 + s * 0.04f
                    r.set(inset, inset, s - inset, s - inset)
                    path.rewind()
                    path.moveTo(s * 0.41f, s * 0.33f)
                    path.lineTo(s * 0.70f, s * 0.5f)
                    path.lineTo(s * 0.41f, s * 0.67f)
                    path.close()
                    if (selected) {
                        canvas.drawRoundRect(r, s * 0.28f, s * 0.28f, fill.apply { pathEffect = null })
                        clear.pathEffect = stroke.pathEffect
                        canvas.drawPath(path, clear)
                    } else {
                        canvas.drawRoundRect(r, s * 0.28f, s * 0.28f, stroke.apply { pathEffect = null })
                        stroke.pathEffect = android.graphics.CornerPathEffect(s * 0.06f)
                        canvas.drawPath(path, stroke)
                    }
                }
                Kind.SEND -> {
                    // Paper plane pointing up and right, rounded tips. The outline
                    // doesn't close: it leaves a gap at the bottom left, where the
                    // fold goes towards the center.
                    val round = android.graphics.CornerPathEffect(s * 0.10f)
                    if (selected) {
                        path.rewind()
                        path.moveTo(s * 0.08f, s * 0.34f)
                        path.lineTo(s * 0.92f, s * 0.10f)
                        path.lineTo(s * 0.67f, s * 0.90f)
                        path.lineTo(s * 0.44f, s * 0.60f)
                        path.close()
                        fill.pathEffect = round
                        canvas.drawPath(path, fill)
                    }
                    path.rewind()
                    path.moveTo(s * 0.47f, s * 0.65f)
                    path.lineTo(s * 0.67f, s * 0.90f)
                    path.lineTo(s * 0.92f, s * 0.10f)
                    path.lineTo(s * 0.08f, s * 0.34f)
                    path.lineTo(s * 0.41f, s * 0.58f)
                    path.lineTo(s * 0.59f, s * 0.41f)
                    stroke.pathEffect = round
                    if (selected) {
                        // Filled: the fold is cut out so it still shows.
                        canvas.drawPath(path, stroke)
                        clear.style = Paint.Style.STROKE
                        clear.strokeWidth = sw
                        clear.strokeCap = Paint.Cap.ROUND
                        clear.pathEffect = null
                        canvas.drawLine(s * 0.43f, s * 0.56f, s * 0.59f, s * 0.41f, clear)
                    } else {
                        canvas.drawPath(path, stroke)
                    }
                }
                Kind.SEARCH -> {
                    stroke.pathEffect = null
                    if (selected) stroke.strokeWidth = sw * 1.45f
                    canvas.drawCircle(s * 0.44f, s * 0.44f, s * 0.33f, stroke)
                    canvas.drawLine(s * 0.69f, s * 0.69f, s * 0.92f, s * 0.92f, stroke)
                }
                Kind.PROFILE -> {
                    // Profile picture: a gray gradient; with a ring when selected.
                    val rad = if (selected) s * 0.36f else s * 0.46f
                    fill.pathEffect = null
                    fill.shader = LinearGradient(0f, 0f, s, s, 0xFF8E8E93.toInt(), 0xFF3A3A3C.toInt(), Shader.TileMode.CLAMP)
                    canvas.drawCircle(s / 2f, s / 2f, rad, fill)
                    fill.shader = null
                    if (selected) {
                        stroke.pathEffect = null
                        stroke.strokeWidth = sw * 0.9f
                        canvas.drawCircle(s / 2f, s / 2f, s * 0.46f, stroke)
                    }
                }
            }
            canvas.restoreToCount(layer)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
