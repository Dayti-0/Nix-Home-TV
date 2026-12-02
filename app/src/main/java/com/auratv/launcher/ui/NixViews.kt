package com.auratv.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.auratv.launcher.nixtv.NixItem
import com.auratv.launcher.util.dp
import java.util.Calendar

/**
 * Grand fond de l'accueil : l'image floutée de l'élément sélectionné (affiche, logo ou bannière
 * d'appli), en fondu enchaîné, sous deux dégradés qui gardent le texte lisible. Les images floues
 * sont déjà prêtes ([SoftBlur]) : seule l'opacité est animée.
 */
class HeroBackdrop(context: Context) : FrameLayout(context) {
    private val layers = Array(2) {
        ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
    }
    private var front = 0
    private var current: Bitmap? = null
    private val shade = Shade(context)
    /** Aperçu vidéo d'une chaîne (au-dessus des images, sous les dégradés). */
    val video = android.view.TextureView(context)
    /** Rond de chargement discret pendant la mise en route de l'aperçu. */
    private val spinner = android.widget.ProgressBar(context).apply {
        isIndeterminate = true
        indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.argb(200, 255, 255, 255))
        visibility = View.GONE
    }

    init {
        layers.forEach { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
        addView(video, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(shade, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        shade.visibility = View.GONE
        // En haut à droite, là où l'image de l'aperçu va apparaître.
        addView(spinner, LayoutParams(30.dp, 30.dp, android.view.Gravity.TOP or android.view.Gravity.END).apply {
            rightMargin = 200.dp; topMargin = 150.dp
        })
    }

    val hasImage get() = current != null

    /** Affiche [b] (déjà flouté) en fondu ; null efface le fond. */
    fun show(b: Bitmap?, durationMs: Long) {
        if (b === current) return
        current = b
        val old = layers[front]
        if (b == null) {
            old.animate().alpha(0f).setDuration(durationMs).start()
            shade.animate().alpha(0f).setDuration(durationMs).withEndAction { if (current == null) shade.visibility = View.GONE }.start()
            return
        }
        front = 1 - front
        val next = layers[front]
        next.animate().cancel()
        next.setImageBitmap(b)
        next.alpha = 0f
        bringChildToFront(next); bringChildToFront(video); bringChildToFront(shade); bringChildToFront(spinner)
        shade.visibility = View.VISIBLE
        shade.animate().cancel()
        if (durationMs <= 0L) {
            next.alpha = 1f; shade.alpha = 1f; old.alpha = 0f
        } else {
            next.animate().alpha(1f).setDuration(durationMs).setInterpolator(Style.easeOut).withEndAction { old.alpha = 0f }.start()
            shade.animate().alpha(1f).setDuration(durationMs).start()
        }
    }

    fun onThemeChanged() = shade.rebuild()

    fun setLoading(on: Boolean) {
        spinner.visibility = if (on) View.VISIBLE else View.GONE
        if (on) { spinner.alpha = 0f; spinner.animate().alpha(1f).setStartDelay(250).setDuration(Style.dur(200)).start() }
    }

    /** L'aperçu vidéo s'affiche : les dégradés doivent être là, même sans image dessous. */
    fun videoShown() {
        shade.animate().cancel()
        shade.visibility = View.VISIBLE; shade.alpha = 1f
    }

    /** Dégradés fixes : sombre à gauche (texte du haut) et en bas (rangées). */
    private class Shade(c: Context) : View(c) {
        private val left = Paint(); private val bottom = Paint()
        fun rebuild() {
            val w = width.toFloat(); val h = height.toFloat()
            if (w == 0f) return
            val s = Style.theme.shade
            left.shader = LinearGradient(0f, 0f, w, 0f,
                intArrayOf(Style.withAlpha(s, 245), Style.withAlpha(s, 205), Style.withAlpha(s, 70), Style.withAlpha(s, 0)),
                floatArrayOf(0f, 0.32f, 0.62f, 1f), Shader.TileMode.CLAMP)
            bottom.shader = LinearGradient(0f, h * 0.35f, 0f, h,
                intArrayOf(Color.TRANSPARENT, Style.withAlpha(s, 200), Style.withAlpha(s, 250)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            invalidate()
        }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = rebuild()
        override fun onDraw(c: Canvas) {
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), left)
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bottom)
        }
        override fun hasOverlappingRendering() = false
    }
}

/** Mince barre d'avancement sous le titre du grand bandeau. */
class ProgressLine(context: Context) : View(context) {
    var progress = 0f
        set(v) { if (field != v) { field = v; invalidate() } }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); val w = width.toFloat()
        p.color = Style.withAlpha(Style.theme.text, 60)
        c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, p)
        p.color = Style.accent
        c.drawRoundRect(0f, 0f, (w * progress).coerceAtLeast(h), h, h / 2, h / 2, p)
    }
}

/**
 * Dessin des cartes NixTV dans une [TileView] : chaîne (logo sur un fond de sa couleur), film /
 * épisode (affiche) et match (image, « EN DIRECT », équipes). La barre d'avancement est recalculée
 * à chaque minute sans relire NixTV.
 */
class NixCardArt(private val view: TileView, val item: NixItem) {
    var image: Bitmap? = null
        set(v) { field = v; tint = v?.let { GlowBackdrop.colorOf(it) } ?: fallbackTint(); view.invalidate() }
    private var tint = fallbackTint()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val src = Rect()
    /** Shaders depend only on the card's size and colour: built once, not on every minute's redraw. */
    private var bgShader: Shader? = null
    private var bgFor = ""
    private var veilShader: Shader? = null
    private var veilFor = 0f

    /** Couleur stable tirée du nom quand il n'y a pas de logo (chaque chaîne garde la sienne). */
    private fun fallbackTint(): Int {
        val hsv = floatArrayOf((item.title.hashCode() and 0xffff) % 360f, 0.55f, 0.45f)
        return Color.HSVToColor(hsv)
    }

    fun draw(c: Canvas, w: Float, h: Float) {
        val now = com.auratv.launcher.nixtv.NixClock.now()
        when {
            item.isChannel -> drawChannel(c, w, h)
            item.isMatch -> drawMatch(c, w, h, now)
            else -> drawPoster(c, w, h)
        }
        item.progress(now)?.let { if (it > 0f) drawProgress(c, w, h, it) }
    }

    private fun gradient(c: Canvas, w: Float, h: Float, base: Int) {
        val key = "$w:$h:$base"
        if (key != bgFor) {
            val hsv = FloatArray(3); Color.colorToHSV(base, hsv)
            val top = Color.HSVToColor(floatArrayOf(hsv[0], (hsv[1] * 0.9f).coerceAtMost(0.8f), 0.42f))
            val bot = Color.HSVToColor(floatArrayOf(hsv[0], (hsv[1] * 0.9f).coerceAtMost(0.8f), 0.16f))
            bgShader = LinearGradient(0f, 0f, w * 0.3f, h, top, bot, Shader.TileMode.CLAMP)
            bgFor = key
        }
        fill.shader = bgShader
        c.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
    }

    private fun drawChannel(c: Canvas, w: Float, h: Float) {
        gradient(c, w, h, tint)
        val b = image
        if (b != null) {
            val s = minOf(w * 0.62f / b.width, h * 0.50f / b.height)
            val bw = b.width * s; val bh = b.height * s
            r.set((w - bw) / 2, (h - bh) / 2 - h * 0.04f, (w + bw) / 2, (h + bh) / 2 - h * 0.04f)
            c.drawBitmap(b, null, r, bmp)
        } else {
            centered(c, item.title, w, h, h * 0.2f)
        }
    }

    private fun drawPoster(c: Canvas, w: Float, h: Float) {
        val b = image
        if (b != null) {
            // Recadrage au centre (jamais d'image étirée).
            val sw = b.width.toFloat(); val sh = b.height.toFloat()
            if (sw / sh > w / h) { val cw = sh * w / h; src.set(((sw - cw) / 2).toInt(), 0, ((sw + cw) / 2).toInt(), sh.toInt()) }
            else { val ch = sw * h / w; src.set(0, ((sh - ch) / 2).toInt(), sw.toInt(), ((sh + ch) / 2).toInt()) }
            r.set(0f, 0f, w, h)
            c.drawBitmap(b, src, r, bmp)
        } else {
            gradient(c, w, h, tint)
            centered(c, item.title, w, h, w * 0.11f)
        }
        // Voile en bas : la barre d'avancement reste visible sur une affiche claire.
        if (veilFor != h) {
            veilShader = LinearGradient(0f, h * 0.7f, 0f, h, Color.TRANSPARENT, Color.argb(190, 0, 0, 0), Shader.TileMode.CLAMP)
            veilFor = h
        }
        fill.shader = veilShader
        c.drawRect(0f, h * 0.7f, w, h, fill)
        fill.shader = null
    }

    private fun drawMatch(c: Canvas, w: Float, h: Float, now: Long) {
        gradient(c, w, h, tint)
        image?.let { b ->
            val s = minOf(w * 0.30f / b.width, h * 0.34f / b.height)
            r.set(w - b.width * s - w * 0.06f, h * 0.10f, w - w * 0.06f, h * 0.10f + b.height * s)
            c.drawBitmap(b, null, r, bmp)
        }
        // Pastille : EN DIRECT (rouge), TERMINÉ, ou l'heure de début (aucune sans horaire).
        val live = item.isLive(now)
        val label = matchBadge(item, now)
        text.typeface = Style.MEDIUM; text.textSize = h * 0.11f; text.textAlign = Paint.Align.LEFT
        if (label.isNotEmpty()) {
            val pw = text.measureText(label) + h * 0.14f
            r.set(w * 0.06f, h * 0.10f, w * 0.06f + pw, h * 0.10f + h * 0.17f)
            fill.color = if (live) Color.rgb(229, 57, 53) else Color.argb(120, 0, 0, 0)
            c.drawRoundRect(r, r.height() / 2, r.height() / 2, fill)
            text.color = Color.WHITE
            c.drawText(label, r.left + h * 0.07f, r.centerY() - (text.descent() + text.ascent()) / 2, text)
        }
        text.color = Color.WHITE
        // Compétition puis équipes, en bas à gauche.
        text.typeface = Style.MEDIUM; text.textSize = h * 0.15f
        val t = TextUtils.ellipsize(item.title, text, w * 0.88f, TextUtils.TruncateAt.END)
        c.drawText(t, 0, t.length, w * 0.06f, h * 0.80f, text)
        if (item.subtitle.isNotEmpty()) {
            text.typeface = Style.REGULAR; text.textSize = h * 0.10f; text.color = Color.argb(200, 255, 255, 255)
            val s = TextUtils.ellipsize(item.subtitle, text, w * 0.88f, TextUtils.TruncateAt.END)
            c.drawText(s, 0, s.length, w * 0.06f, h * 0.62f, text)
        }
    }

    /** Inside the card, clear of its edges: the focus ring never covers it. */
    private fun drawProgress(c: Canvas, w: Float, h: Float, p: Float) {
        val th = 3f.dp
        val m = w * 0.08f; val y = h - m * 0.9f
        r.set(m, y - th, w - m, y)
        fill.color = Color.argb(90, 255, 255, 255); c.drawRoundRect(r, th, th, fill)
        r.right = m + (w - 2 * m) * p
        fill.color = Style.accent; c.drawRoundRect(r, th, th, fill)
    }

    private fun centered(c: Canvas, s0: String, w: Float, h: Float, size: Float) {
        text.typeface = Style.MEDIUM; text.textSize = size; text.textAlign = Paint.Align.CENTER
        text.color = Color.argb(235, 255, 255, 255)
        val s = TextUtils.ellipsize(s0, text, w * 0.86f, TextUtils.TruncateAt.END)
        c.drawText(s, 0, s.length, w / 2, h / 2 - (text.descent() + text.ascent()) / 2, text)
        text.textAlign = Paint.Align.LEFT
    }

    companion object {
        fun hhmm(ms: Long): String {
            if (ms <= 0) return ""
            val cal = Calendar.getInstance().apply { timeInMillis = ms }
            return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        }

        /** Jours de calendrier entre [now] et [ms] (0 = aujourd'hui, 1 = demain). */
        private fun daysFrom(now: Long, ms: Long): Int {
            fun day(t: Long) = Calendar.getInstance().apply {
                timeInMillis = t; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            return Math.round((day(ms) - day(now)) / 86_400_000.0).toInt()
        }

        /** Début d'un match à venir : « 21:00 », « demain 21:00 » ou « sam. 6 déc. 21:00 » ; "" sans horaire. */
        private fun startsAt(ms: Long, now: Long): String = when {
            ms <= 0 -> ""
            daysFrom(now, ms) == 0 -> hhmm(ms)
            daysFrom(now, ms) == 1 -> "demain ${hhmm(ms)}"
            else -> "${com.auratv.launcher.util.frenchDate("EEE d MMM", ms)} ${hhmm(ms)}"
        }

        /** Début d'un match pour la ligne d'infos : « À 21:00 », « Demain à 21:00 », « Sam. 6 déc. à 21:00 ». */
        fun startLine(ms: Long, now: Long): String = when {
            ms <= 0 -> ""
            daysFrom(now, ms) == 0 -> "À ${hhmm(ms)}"
            daysFrom(now, ms) == 1 -> "Demain à ${hhmm(ms)}"
            else -> com.auratv.launcher.util.frenchDate("EEE d MMM", ms).replaceFirstChar { it.titlecase(java.util.Locale.FRANCE) } + " à ${hhmm(ms)}"
        }

        /** Match terminé (fin connue et passée). */
        private fun isOver(item: NixItem, now: Long) = item.endMs in 1..now

        /** Pastille d'une carte de match (en majuscules), ou "" s'il n'y a rien à dire. */
        fun matchBadge(item: NixItem, now: Long): String = when {
            item.isLive(now) -> "EN DIRECT"
            isOver(item, now) -> "TERMINÉ"
            else -> startsAt(item.startMs, now).uppercase(java.util.Locale.FRANCE)
        }

        /** « 1 h 12 » ou « 38 min ». */
        fun duration(min: Long): String = if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"

        /** Ligne d'informations du grand bandeau (pure, testée). */
        fun metaLine(item: NixItem, now: Long): String {
            val parts = ArrayList<String>()
            when {
                item.isChannel -> {
                    // Sans programme, le grand titre est déjà le nom de la chaîne : pas de répétition.
                    if (item.subtitle.isNotEmpty()) parts += item.title
                    if (item.startMs > 0 && item.endMs > 0) parts += "${hhmm(item.startMs)} – ${hhmm(item.endMs)}"
                    item.minutesLeft(now)?.let { parts += "encore ${duration(it)}" }
                }
                item.isMatch -> {
                    parts += when {
                        item.isLive(now) -> "EN DIRECT"
                        isOver(item, now) -> "Terminé"
                        else -> startLine(item.startMs, now)
                    }
                    if (item.subtitle.isNotEmpty()) parts += item.subtitle
                    if (item.next.isNotEmpty()) parts += item.next
                }
                else -> {
                    if (item.subtitle.isNotEmpty()) parts += item.subtitle
                    item.minutesLeft(now)?.let { parts += "reste ${duration(it)}" }
                }
            }
            return parts.filter { it.isNotEmpty() }.joinToString("  ·  ")
        }

        /** Grand titre : le programme en cours pour une chaîne, sinon le titre. */
        fun heroTitle(item: NixItem): String = if (item.isChannel && item.subtitle.isNotEmpty()) item.subtitle else item.title

        /** Texte sous la carte. */
        fun caption(item: NixItem): String = when {
            // Sans programme : le nom seulement si la carte n'a pas de logo… qui l'affiche déjà en grand.
            item.isChannel -> item.subtitle
            else -> ""
        }
    }
}

/** Flou des fonds, partagé et limité (20 Ko par image : 40 images = moins de 1 Mo). */
object BlurCache {
    private val cache = android.util.LruCache<String, Bitmap>(40)
    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, b: Bitmap) { cache.put(key, b) }
    fun clear() = cache.evictAll()
}
