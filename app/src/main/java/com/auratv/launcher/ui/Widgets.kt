package com.auratv.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Build
import android.view.View
import com.auratv.launcher.util.dp

/**
 * Darkens the wallpaper for legibility in ONE full-screen pass: uniform dim, top shade and bottom
 * shade are pre-combined into a single multi-stop vertical gradient. Every extra translucent
 * full-screen layer costs a whole-screen blend on every animated frame, so this matters on Fire TV.
 */
class ScrimView(context: Context) : View(context) {
    var dim = 0.2f
        set(v) { field = v; rebuild() }
    private val paint = Paint()

    fun rebuild() {
        val h = height.toFloat()
        if (h == 0f) return
        val t = Style.theme
        // Alpha-compose dim with each shade: a = 1 - (1 - dim)(1 - shade)
        fun over(shade: Float) = 1f - (1f - dim) * (1f - shade)
        val stops = floatArrayOf(0f, 0.32f, 0.40f, 0.70f, 1f)
        val alphas = floatArrayOf(over(t.topShade), dim, dim, over(t.bottomShade * 0.55f), over(t.bottomShade))
        val colors = IntArray(stops.size) { Style.withAlpha(t.shade, (255 * alphas[it]).toInt().coerceIn(0, 255)) }
        paint.shader = LinearGradient(0f, 0f, 0f, h, colors, stops, Shader.TileMode.CLAMP)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = rebuild()

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    override fun hasOverlappingRendering() = false
}

/**
 * Vertical scroller for overlay pages (Settings, All Apps).
 *
 * Content is clipped at the top and bottom edges, so scrolled rows never draw over the page title,
 * the brand or the clock. Left and right are not clipped, so a scaled focus card, its ring and glow
 * stay whole at the first and last columns. The clip is a RenderNode property (no extra layer).
 * [focusMargin] keeps the scaled ring/glow of a focused item inside the clip when it is scrolled
 * into view at either edge. Rows cut by an edge fade over [fade] px into the opaque panel colour
 * (the page's background), so nothing ends in a hard line; keep [fade] within [focusMargin].
 */
class EdgeSafeScrollView(context: Context, private val focusMargin: Int, private val sideOverflow: Int, private val fade: Int = 0) :
    android.widget.ScrollView(context) {

    private val clip = Rect()
    private val fadePaint = Paint()
    private var fadeColor = 0
    private var fadeIn: Shader? = null
    private var fadeOut: Shader? = null

    init {
        // On Android 7 a ScrollView is focusable itself; without this, ◀/▼ can park focus on the
        // invisible container and the page scrolls instead of moving between items.
        isFocusable = false
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        isVerticalScrollBarEnabled = false
        isSmoothScrollingEnabled = true
        clipChildren = false
        clipToPadding = false
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        clip.set(-sideOverflow, 0, width + sideOverflow, height)
        clipBounds = clip
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        val padded = Rect(rect)
        padded.top -= focusMargin
        padded.bottom += focusMargin
        return super.computeScrollDeltaToGetChildRectOnScreen(padded)
    }

    /** Painted over the content (no offscreen layer, unlike Android's own fading edges). */
    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        val child = getChildAt(0)
        if (fade <= 0 || child == null) return
        val maxScroll = (child.height - (height - paddingTop - paddingBottom)).coerceAtLeast(0)
        val above = scrollY.coerceIn(0, maxScroll)
        val below = maxScroll - above
        if (above == 0 && below == 0) return
        val panel = Style.withAlpha(Style.theme.panel, 255)
        if (panel != fadeColor || fadeIn == null) {
            fadeColor = panel
            val clear = Style.withAlpha(panel, 0)
            fadeIn = LinearGradient(0f, 0f, 0f, fade.toFloat(), panel, clear, Shader.TileMode.CLAMP)
            fadeOut = LinearGradient(0f, 0f, 0f, fade.toFloat(), clear, panel, Shader.TileMode.CLAMP)
        }
        // Strength follows the distance left to scroll, so the fade eases out at either end.
        fun edge(y: Int, shader: Shader?, left: Int) {
            fadePaint.shader = shader
            fadePaint.alpha = (255 * left.coerceAtMost(fade) / fade)
            val save = c.save()
            c.translate(0f, y.toFloat())
            c.drawRect(-sideOverflow.toFloat(), 0f, (width + sideOverflow).toFloat(), fade.toFloat(), fadePaint)
            c.restoreToCount(save)
        }
        if (above > 0) edge(scrollY, fadeIn, above)
        if (below > 0) edge(scrollY + height - fade, fadeOut, below)
    }
}

/**
 * Pill-shaped quick action on Home ("Toutes les applis", the network, "Paramètres"): a drawn glyph and a
 * short label. Focused = filled with the theme text colour (dark glyph), slightly enlarged.
 */
class ChipButton(context: Context, icon: Int, text: String) : View(context) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * com.auratv.launcher.util.Dp.density
        typeface = Style.MEDIUM
    }
    private val settingsGlyph = if (icon == ICON_GEAR) context.getDrawable(com.auratv.launcher.R.drawable.ic_system)?.mutate() else null
    var text: String = text
        set(v) { if (field != v) { field = v; contentDescription = v; requestLayout(); invalidate() } }
    /** The network chip switches between Wi-Fi, Ethernet and offline. */
    var glyph: Int = icon
        set(v) { if (field != v) { field = v; invalidate() } }
    /** Wi-Fi signal on Android's own 0–4 scale (dot, then three arcs light up); -1 = unknown, all lit. */
    var level: Int = -1
        set(v) { if (field != v) { field = v; invalidate() } }

    init {
        isFocusable = true
        isClickable = true
        contentDescription = text
        if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
    }

    private val padH get() = 14.dp
    private val iconBox get() = 15.dp
    private val gap get() = 8.dp

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = padH * 2 + iconBox + gap + fg.measureText(text).toInt()
        setMeasuredDimension(w, 34.dp)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        val s = if (gainFocus) FocusSpec.SMALL_SCALE else 1f
        animate().scaleX(s).scaleY(s).setDuration(Style.dur(if (gainFocus) FocusSpec.IN_MS else FocusSpec.OUT_MS))
            .setInterpolator(Style.easeOut).start()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val t = Style.theme
        val h = height.toFloat()
        val r = h / 2f
        val ink: Int
        if (isFocused) {
            bg.style = Paint.Style.FILL
            bg.color = t.text
            c.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, bg)
            ink = Color.rgb(16, 16, 22)
        } else {
            bg.style = Paint.Style.FILL
            bg.color = Color.argb(70, 0, 0, 0)
            c.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, bg)
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = 1f * com.auratv.launcher.util.Dp.density
            bg.color = Style.withAlpha(t.text, 70)
            val s = bg.strokeWidth / 2
            c.drawRoundRect(s, s, width - s, h - s, r, r, bg)
            ink = Style.withAlpha(t.text, 235)
        }
        val ix = padH.toFloat()
        val iy = (h - iconBox) / 2f
        drawGlyph(c, ix, iy, iconBox.toFloat(), ink)
        fg.color = ink
        val baseline = h / 2f - (fg.descent() + fg.ascent()) / 2f
        c.drawText(text, ix + iconBox + gap, baseline, fg)
    }

    private fun drawGlyph(c: Canvas, x: Float, y: Float, s: Float, ink: Int) {
        val p = bg
        p.color = ink
        p.strokeWidth = 1.6f * com.auratv.launcher.util.Dp.density
        p.strokeCap = Paint.Cap.ROUND
        when (glyph) {
            ICON_GRID -> {
                p.style = Paint.Style.FILL
                val cell = s * 0.4f; val g = s * 0.2f
                for (i in 0..1) for (j in 0..1) {
                    val l = x + i * (cell + g); val t = y + j * (cell + g)
                    c.drawRoundRect(l, t, l + cell, t + cell, cell * 0.25f, cell * 0.25f, p)
                }
            }
            ICON_WIFI, ICON_OFFLINE -> {
                // Element i (0 = dot, 1–3 = arcs) is lit when the signal level is above i, like
                // Android's own Wi-Fi indicator; unlit ones stay faint so the shape still reads.
                val offline = glyph == ICON_OFFLINE
                val dim = Style.withAlpha(ink, Color.alpha(ink) * 30 / 100)
                fun tone(i: Int) = if (!offline && (level < 0 || i < level)) ink else dim
                val cx = x + s / 2; val cy = y + s * 0.92f
                p.style = Paint.Style.STROKE
                for (k in 1..3) {
                    val rad = s * 0.28f * k
                    p.color = tone(k)
                    c.drawArc(cx - rad, cy - rad, cx + rad, cy + rad, 225f, 90f, false, p)
                }
                p.style = Paint.Style.FILL
                p.color = tone(0)
                c.drawCircle(cx, cy - s * 0.04f, s * 0.08f, p)
                if (offline) {
                    p.color = ink
                    p.style = Paint.Style.STROKE
                    c.drawLine(x + s * 0.05f, y + s * 0.1f, x + s * 0.95f, y + s, p)
                }
            }
            ICON_ETHERNET -> {
                // Câble réseau : une box reliée à trois prises.
                p.style = Paint.Style.FILL
                val b = s * 0.28f; val rr = b * 0.25f
                val top = y + s * 0.04f; val bottom = y + s * 0.96f
                c.drawRoundRect(x + (s - b) / 2, top, x + (s + b) / 2, top + b, rr, rr, p)
                for (i in 0..2) {
                    val l = x + i * (s - b) / 2
                    c.drawRoundRect(l, bottom - b, l + b, bottom, rr, rr, p)
                }
                p.style = Paint.Style.STROKE
                val bus = y + s * 0.5f
                c.drawLine(x + s / 2, top + b, x + s / 2, bottom - b, p)
                c.drawLine(x + b / 2, bus, x + s - b / 2, bus, p)
                c.drawLine(x + b / 2, bus, x + b / 2, bottom - b, p)
                c.drawLine(x + s - b / 2, bus, x + s - b / 2, bottom - b, p)
            }
            ICON_GEAR -> {
                settingsGlyph?.apply {
                    setBounds(x.toInt(), y.toInt(), (x + s).toInt(), (y + s).toInt())
                    setTint(ink)
                    draw(c)
                }
            }
        }
    }

    companion object {
        const val ICON_GRID = 0
        const val ICON_WIFI = 1
        const val ICON_ETHERNET = 2
        const val ICON_GEAR = 3
        const val ICON_OFFLINE = 4
    }
}
