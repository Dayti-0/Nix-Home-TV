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
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.auratv.launcher.BuildConfig
import com.auratv.launcher.R
import com.auratv.launcher.apps.AppOrdering
import com.auratv.launcher.redirect.CoverOverlay
import com.auratv.launcher.redirect.DefaultHome
import com.auratv.launcher.redirect.HomeRedirect
import com.auratv.launcher.settings.AuraTheme
import com.auratv.launcher.settings.Prefs
import com.auratv.launcher.util.Dp
import com.auratv.launcher.util.dp
import com.auratv.launcher.util.sizeDp
import java.io.File

/**
 * Full-screen two-pane settings from the Aura design: a sidebar of sections on the left (moving
 * focus there switches the page live) and the section's content on the right.
 *
 * Remote: ▲▼ move, ▶ enters the content, ◀ returns to the sidebar, ◀ ▶ change values,
 * Select activates, Back goes up one level and finally closes.
 */
class SettingsPanel(activity: MainActivity) : Overlay(activity) {

    // ---------------------------------------------------------------- item model

    sealed class Item
    class Section(val title: String) : Item()
    class Toggle(val title: String, val sub: String? = null, val get: () -> Boolean, val set: (Boolean) -> Unit) : Item()
    class Choice(val title: String, val options: List<String>, val get: () -> Int, val set: (Int) -> Unit, val sub: String? = null) : Item()
    class Nav(val title: String, val sub: () -> String? = { null }, val open: () -> Unit) : Item()
    class Action(val title: String, val sub: String? = null, val value: String? = null, val icon: Int? = null, val run: () -> Unit) : Item()
    class RemoteChoices(val direct: () -> Unit, val branded: () -> Unit) : Item()
    class Guide(val title: String, val instruction: String) : Item()
    class Info(val title: String, val value: String) : Item()
    class Pick(val title: String, val sub: String?, val selected: Boolean,
               val thumb: (((Bitmap?) -> Unit) -> Unit)?, val run: () -> Unit) : Item()
    object ThemeCards : Item()
    object Swatches : Item()
    class WallpaperGrid(val ids: List<Pair<String, String>>, val selected: String?, val onPick: (String) -> Unit) : Item()
    class Buttons(val buttons: List<Triple<Int, String, () -> Unit>>) : Item()

    class Page(val title: String, val build: () -> List<Item>) {
        /** Last focused row (index among the page's focusables) and scroll offset, restored on return. */
        var focusIndex = -1
        var scrollY = 0
    }

    private class SectionDef(val title: String, val icon: Int, val page: () -> Page)

    private val p: Prefs get() = activity.prefs
    private val sections = listOf(
        SectionDef("NixTV", R.drawable.ic_tv_inputs) { nixPage() },
        SectionDef("Apparence", R.drawable.ic_appearance) { appearancePage() },
        SectionDef("Applis", R.drawable.ic_apps) { appsPage() },
        SectionDef("Disposition", R.drawable.ic_layout) { layoutPage() },
        SectionDef("Système", R.drawable.ic_system) { systemPage() },
        SectionDef("Mode enfants", R.drawable.ic_chip_kids) { kidsPage() },
        SectionDef("Télécommande", R.drawable.ic_remote) { remotePage() },
        SectionDef("À propos", R.drawable.ic_about) { aboutPage() },
    )
    private var section = 0
    private val stack = ArrayList<Page>()
    private var pageToken = 0
    /** True while the content list is rebuilt: sidebar focus changes must not switch sections then. */
    private var rendering = false

    // ---------------------------------------------------------------- views

    /** Sidebar: ▲▼ stop at the first/last section instead of escaping into the page content. */
    private val sidebar = object : LinearLayout(ctx) {
        override fun focusSearch(focused: View, direction: Int): View? {
            val next = super.focusSearch(focused, direction)
            if ((direction == View.FOCUS_UP || direction == View.FOCUS_DOWN) && (next == null || next.parent !== this)) return focused
            return next
        }
    }.apply { orientation = LinearLayout.VERTICAL }
    private val sideItems = ArrayList<SideItem>()
    private val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
    // Clipped top and bottom (rows never draw over the heading), open at the sides (focus rings).
    private val scroll = EdgeSafeScrollView(ctx, focusMargin = 10.dp, sideOverflow = 16.dp).apply {
        setPadding(0, 6.dp, 0, 60.dp)
        addView(list)
    }
    private val crumb = TextView(ctx).apply { sizeDp(13f); typeface = Style.MEDIUM; letterSpacing = 0.1f }
    private val heading = TextView(ctx).apply { sizeDp(25f); typeface = Style.REGULAR }

    /** Content column: ◀ from its left edge goes back to the selected sidebar entry. */
    private val content = object : LinearLayout(ctx) {
        override fun focusSearch(focused: View, direction: Int): View? {
            val next = super.focusSearch(focused, direction)
            val inside = next != null && isInside(next)
            if (direction == View.FOCUS_LEFT && !inside) return sideItems[section]
            // ▶ at the end of a row and ▲▼ past the first/last row stay put (never jump to the sidebar).
            if (!inside) return focused
            return next
        }

        private fun isInside(v: View): Boolean {
            var cur: View? = v
            while (cur != null) { if (cur === this) return true; cur = cur.parent as? View }
            return false
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        addView(crumb)
        addView(heading, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8.dp })
        addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    override val coversWallpaper = true

    private val backdrop = Backdrop(ctx)

    override val root: View = FrameLayout(ctx).apply {
        addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val panes = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(activity.safeH - 10.dp, 110.dp, activity.safeH, 0)
            clipChildren = false
            clipToPadding = false // the last card's focus ring scales past the right safe margin
            addView(sidebar, LinearLayout.LayoutParams(206.dp, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = 34.dp })
        }
        addView(panes, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Remembers the focused row of the current page, so returning to the page restores it. */
    private val focusTracker = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
        if (rendering || now == null || stack.isEmpty()) return@OnGlobalFocusChangeListener
        val idx = focusablesInList().indexOf(now)
        if (idx >= 0) stack.last().focusIndex = idx
    }

    init {
        sections.forEachIndexed { i, s ->
            val item = SideItem(ctx, s.icon, s.title)
            item.setOnFocusChangeListener { _, has -> if (has && i != section && !rendering) showSection(i) else item.refresh(i == section) }
            item.setOnClickListener {
                if (section != i) showSection(i)
                focusContent()
            }
            item.setOnKeyListener { _, code, e ->
                if (e.action == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_RIGHT) { focusContent(); true } else false
            }
            sideItems.add(item)
            sidebar.addView(item, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 44.dp).apply { bottomMargin = 4.dp })
        }
        restyle()
        showSection(0)
        root.viewTreeObserver.addOnGlobalFocusChangeListener(focusTracker)
    }

    override fun onClosed() {
        root.viewTreeObserver.removeOnGlobalFocusChangeListener(focusTracker)
    }

    private fun restyle() {
        crumb.setTextColor(Style.accent)
        heading.setTextColor(Style.theme.text)
        sideItems.forEachIndexed { i, it -> it.refresh(i == section) }
        backdrop.invalidate()
    }

    // ---------------------------------------------------------------- navigation

    private fun showSection(i: Int) {
        section = i
        sideItems.forEachIndexed { idx, it -> it.refresh(idx == section) }
        stack.clear()
        stack.add(sections[i].page())
        render(focusFirst = false)
    }

    /** Opens the Kids Mode page (from the Kids Mode chip on Home before any kids apps are chosen). */
    fun openKidsMode() {
        val i = sections.indexOfFirst { it.title == "Mode enfants" }
        if (i >= 0) showSection(i)
    }

    /** Opens System → Home Button directly (from the first-start prompt on Fire TV). */
    fun openHomeButton() {
        val i = sections.indexOfFirst { it.title == "Système" }
        if (i < 0) return
        showSection(i)
        push(homeButtonPage())
    }

    private fun push(page: Page) {
        stack.last().scrollY = scroll.scrollY
        stack.add(page)
        render(focusFirst = true)
    }

    /** Back from a sub-page: the parent page comes back with the row that opened it focused. */
    private fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.size - 1)
        render(focusFirst = false)
        restoreFocus(stack.last())
        return true
    }

    private fun restoreFocus(page: Page) {
        val rows = focusablesInList()
        val target = rows.getOrNull(page.focusIndex) ?: return focusFirstRow()
        scroll.scrollTo(0, page.scrollY)
        target.requestFocus()
    }

    private fun focusFirstRow() {
        scroll.scrollTo(0, 0)
        focusablesInList().firstOrNull()?.requestFocus()
    }

    /** Rebuild the current page in place (values changed), keeping focus at the same position. */
    fun reload() {
        val idx = focusedIndex()
        val y = scroll.scrollY
        render(focusFirst = false)
        scroll.scrollTo(0, y)
        if (idx >= 0) (focusablesInList().getOrNull(idx) ?: focusablesInList().lastOrNull())?.requestFocus()
    }

    private fun focusablesInList(): List<View> {
        val out = ArrayList<View>()
        list.addFocusables(out, View.FOCUS_DOWN)
        return out
    }

    private fun focusedIndex(): Int {
        val f = list.findFocus() ?: return -1
        return focusablesInList().indexOf(f)
    }

    /** ▶ from the sidebar: back to the row last used on this page, else the first row at the top. */
    private fun focusContent() {
        val page = stack.last()
        if (page.focusIndex >= 0) restoreFocus(page) else focusFirstRow()
    }

    private fun render(focusFirst: Boolean) {
        val page = stack.last()
        pageToken++
        crumb.text = when {
            stack.size <= 1 -> ""
            sections[section].title == "Télécommande" -> stack.first().title.uppercase()
            else -> stack.dropLast(1).joinToString("  ›  ") { it.title }.uppercase()
        }
        crumb.visibility = if (stack.size > 1) View.VISIBLE else View.GONE
        heading.text = page.title
        rendering = true
        // Removing the focused row would make Android hand focus to the first sidebar entry (and
        // switch sections); park it on the current section's entry while the list is rebuilt.
        if (list.findFocus() != null) sideItems[section].requestFocus()
        list.removeAllViews()
        val items = page.build()
        for (item in items) list.addView(makeView(item))
        // A page with nothing to select (e.g. "No hidden apps") still takes focus on its first
        // message, so focus never stays parked on the sidebar where ▲▼ would switch sections.
        if (items.all { it is Info || it is Section }) {
            val first = items.indexOfFirst { it is Info }
            if (first >= 0) list.getChildAt(first).isFocusable = true
        }
        scroll.scrollTo(0, 0)
        rendering = false
        if (focusFirst) focusContent()
    }

    override fun focusInitial() {
        sideItems[section].requestFocus()
    }

    override fun onBack(): Boolean {
        if (pop()) return true
        if (list.findFocus() != null) { sideItems[section].requestFocus(); return true }
        return false
    }

    /**
     * ◀ on the sidebar has nowhere to go: consume it. Everything else must reach Android's focus
     * search (Activity.onKeyDown runs before it), so cards, swatches and rows can be navigated.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        SettingsKeys.consumeBeforeFocusSearch(keyCode, sidebar.hasFocus())

    override fun onThemeChanged() {
        restyle()
        reload()
    }

    // ---------------------------------------------------------------- item views

    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = top; bottomMargin = 2.dp }

    private fun remoteCard(icon: Int, label: String, hint: String, fill: Int, open: () -> Unit) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            setPadding(16.dp, 15.dp, 16.dp, 15.dp)
            fun outline(focused: Boolean) = familySurface(fill, if (focused) Style.accent else Style.theme.panelStroke, 14)
            background = outline(false)
            setOnFocusChangeListener { _, focused -> background = outline(focused) }
            setOnClickListener { open() }
            addView(ImageView(ctx).apply { setImageResource(icon); setColorFilter(Style.theme.text) },
                LinearLayout.LayoutParams(25.dp, 25.dp))
            addView(TextView(ctx).apply {
                text = label
                sizeDp(18f)
                typeface = Style.MEDIUM
                setTextColor(Style.theme.text)
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12.dp })
            addView(TextView(ctx).apply { text = hint; sizeDp(14f); setTextColor(Style.theme.textDim) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = 4.dp })
        }

    private fun makeView(item: Item): View = when (item) {
        is Section -> TextView(ctx).apply {
            text = item.title
            sizeDp(14f); typeface = Style.MEDIUM
            setTextColor(Style.withAlpha(Style.theme.text, 170))
            setPadding(4.dp, 16.dp, 0, 8.dp)
            layoutParams = lp()
        }
        is Toggle -> MenuRow(ctx).apply {
            layoutParams = lp()
            title.text = item.title
            setSubtitle(item.sub)
            value.visibility = View.GONE
            val sw = ToggleView(ctx).apply { checked = item.get() }
            addView(sw, LinearLayout.LayoutParams(44.dp, 24.dp).apply { leftMargin = 14.dp })
            // Select toggles. ◀ ▶ only navigate, so moving around never flips a switch by accident.
            setOnClickListener { item.set(!item.get()); sw.checked = item.get() }
        }
        is Choice -> MenuRow(ctx).apply {
            layoutParams = lp()
            title.text = item.title
            setSubtitle(item.sub)
            fun show() { value.text = "‹  ${item.options[item.get().coerceIn(0, item.options.size - 1)]}  ›" }
            show()
            fun step(d: Int) { item.set((item.get() + d + item.options.size) % item.options.size); show() }
            setOnClickListener { step(1) }
            setOnKeyListener { _, code, e ->
                if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (code) {
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { step(1); true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> { step(-1); true }
                    else -> false
                }
            }
        }
        is Nav -> MenuRow(ctx).apply {
            layoutParams = lp()
            title.text = item.title
            setSubtitle(item.sub())
            value.text = "›"; value.sizeDp(22f)
            setOnClickListener { item.open() }
            setOnKeyListener { _, code, e ->
                if (e.action == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_RIGHT) { item.open(); true } else false
            }
        }
        is Action -> MenuRow(ctx).apply {
            layoutParams = lp()
            title.text = item.title
            setSubtitle(item.sub)
            value.text = item.value ?: ""
            item.icon?.let { icon ->
                setThumb(null, 28, 28)
                thumb.setBackgroundColor(Color.TRANSPARENT)
                thumb.setImageResource(icon)
                thumb.setColorFilter(Style.theme.text)
            }
            setOnClickListener { item.run() }
        }
        is RemoteChoices -> LinearLayout(ctx).apply {
            layoutParams = lp(12.dp)
            val direct = remoteCard(R.drawable.ic_remote, "Changer un bouton sur NixTV Home",
                "Ouvrir une appli d’un bouton quand vous êtes sur l’accueil.", 0xff26364b.toInt(), item.direct)
            val branded = remoteCard(R.drawable.ic_app_redirect, "Rediriger un bouton d’appli",
                "Pour les boutons comme Netflix qui ouvrent directement une appli.", 0xff303249.toInt(), item.branded)
            addView(direct, LinearLayout.LayoutParams(0, -1, 1f))
            addView(branded, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = 12.dp })
        }
        is Guide -> LinearLayout(ctx).apply {
            layoutParams = lp().apply { bottomMargin = 8.dp }
            background = Style.panelBackground(14f)
            setPadding(16.dp, 12.dp, 16.dp, 12.dp)
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(ctx).apply {
                setImageResource(R.drawable.ic_remote)
                setColorFilter(Style.accent)
            }, LinearLayout.LayoutParams(32.dp, 40.dp).apply { rightMargin = 16.dp })
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(ctx).apply {
                    text = item.title
                    typeface = Style.MEDIUM
                    sizeDp(18f)
                    setTextColor(Style.theme.text)
                })
                addView(TextView(ctx).apply {
                    text = item.instruction
                    sizeDp(15f)
                    setTextColor(Style.theme.textDim)
                })
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        is Info -> MenuRow(ctx).apply {
            layoutParams = lp()
            isFocusable = false
            title.text = item.title
            if (item.value.isEmpty()) { title.maxLines = 3; title.sizeDp(15f) } else useInfoLayout()
            value.text = item.value
            value.setTextColor(Style.theme.textDim)
        }
        is Pick -> MenuRow(ctx).apply {
            layoutParams = lp()
            title.text = item.title
            setSubtitle(item.sub)
            value.text = if (item.selected) "✓" else ""
            value.sizeDp(18f)
            if (item.thumb != null) {
                setThumb(null)
                val token = pageToken
                item.thumb.invoke { b -> if (token == pageToken && b != null) thumb.setImageBitmap(b) }
            }
            setOnClickListener { item.run() }
        }
        is ThemeCards -> cardRow(AuraTheme.ALL.map { t ->
            CardSpec(t.name, selected = p.themeId == t.id, render = { cb -> themePreview(t, cb) }) {
                p.themeId = t.id
                activity.applyAppearance()
                onThemeChanged()
            }
        }, 116, 70)
        is Swatches -> swatchRow()
        is WallpaperGrid -> wallpaperGrid(item)
        is Buttons -> LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(10.dp)
            item.buttons.forEachIndexed { i, (icon, label, run) ->
                addView(PillButton(ctx, icon, label).apply { setOnClickListener { run() } },
                    LinearLayout.LayoutParams(0, 46.dp, 1f).apply { if (i > 0) leftMargin = 12.dp })
            }
        }
    }

    // ---------------------------------------------------------------- cards (themes, wallpapers)

    private class CardSpec(val title: String, val selected: Boolean, val render: ((Bitmap?) -> Unit) -> Unit, val run: () -> Unit)

    /** Cards three to a line: all six themes fit beside the sidebar (a sixth one was cut off). */
    private fun cardRow(specs: List<CardSpec>, wDp: Int, hDp: Int): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        layoutParams = lp()
        val token = pageToken
        for (line in specs.chunked(3)) addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false // the focused card scales past the row's padding edge
            setPadding(4.dp, 4.dp, 0, 10.dp)
            line.forEachIndexed { i, s ->
                val card = Card(ctx, wDp.dp, hDp.dp, s.title, s.selected)
                s.render { b -> if (token == pageToken && b != null) card.image.setImageBitmap(b) }
                card.setOnClickListener { s.run() }
                addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (i > 0) leftMargin = 12.dp
                })
            }
        })
    }

    private fun wallpaperGrid(item: WallpaperGrid): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        layoutParams = lp()
        val cols = 3
        val w = 168.dp
        val h = 94.dp
        var row: LinearLayout? = null
        val token = pageToken
        item.ids.forEachIndexed { i, (id, name) ->
            if (i % cols == 0) {
                row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false
                    setPadding(4.dp, 4.dp, 0, 6.dp)
                }
                addView(row)
            }
            val card = Card(ctx, w, h, name, id == item.selected)
            activity.loadThumb(id) { b -> if (token == pageToken && b != null) card.image.setImageBitmap(b) }
            card.setOnClickListener { item.onPick(id) }
            row!!.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (i % cols != 0) leftMargin = 14.dp
            })
        }
    }

    private fun swatchRow(): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = lp()
        setPadding(6.dp, 6.dp, 0, 10.dp)
        Style.ACCENTS.forEachIndexed { i, c ->
            val color = if (c == 0) Style.theme.accent else c
            val sw = Swatch(ctx, color, selected = p.accentColor == c, auto = c == 0)
            sw.setOnClickListener {
                p.accentColor = c
                activity.applyAppearance()
                onThemeChanged()
            }
            addView(sw, LinearLayout.LayoutParams(34.dp, 34.dp).apply { if (i > 0) leftMargin = 14.dp })
        }
    }

    /** Small preview of a theme: current wallpaper, the theme's shading, and a row of mini cards. */
    private fun themePreview(t: AuraTheme, cb: (Bitmap?) -> Unit) {
        activity.loadThumb(p.wallpaperId) { wall ->
            val w = 116.dp
            val h = 70.dp
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            if (wall != null) c.drawBitmap(wall, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            else c.drawColor(t.placeholder)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Style.withAlpha(t.shade, (255 * t.topShade * 0.6f).toInt()),
                Style.withAlpha(t.shade, (255 * t.bottomShade).toInt()), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
            val cw = w * 0.17f
            val ch = cw * 0.75f
            val gap = w * 0.04f
            val y = h * 0.60f
            val r = t.cornerDp / 4f * Dp.density
            for (i in 0 until 4) {
                val x = w * 0.08f + i * (cw + gap)
                paint.style = Paint.Style.FILL
                paint.color = Style.withAlpha(t.placeholder, 235)
                c.drawRoundRect(RectF(x, y, x + cw, y + ch), r, r, paint)
                if (i == 0) {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f * Dp.density; paint.color = t.ring
                    c.drawRoundRect(RectF(x, y, x + cw, y + ch), r, r, paint)
                }
            }
            paint.style = Paint.Style.FILL
            paint.color = t.text
            c.drawRoundRect(RectF(w * 0.08f, h * 0.20f, w * 0.44f, h * 0.20f + 3.5f * Dp.density), 2f, 2f, paint)
            paint.color = Style.withAlpha(t.text, 140)
            c.drawRoundRect(RectF(w * 0.08f, h * 0.33f, w * 0.31f, h * 0.33f + 2.5f * Dp.density), 2f, 2f, paint)
            cb(b)
        }
    }

    // ---------------------------------------------------------------- pages

    private fun minutesLabel(m: Int) = when (m) { 0 -> "Jamais"; 60 -> "Toutes les heures"; else -> "Toutes les $m minutes" }

    private fun appearancePage() = Page("Apparence") {
        listOf(
            Section("Thème"),
            ThemeCards,
            Section("Couleur d’accent"),
            Swatches,
            Section("Affichage"),
            Toggle("Afficher l’heure", get = { p.showClock }, set = { p.showClock = it; activity.applyAppearance() }),
            Toggle("Afficher la date", get = { p.showDate }, set = { p.showDate = it; activity.applyAppearance() }),
            Choice("Format de l’heure", listOf("Système", "12-hour", "24-hour"), { p.clockFormat }, { p.clockFormat = it; activity.applyAppearance() }),
            Choice("Fond", listOf("Uni", "Lueur d’ambiance"), { if (p.wallpaperType == Prefs.TYPE_GLOW) 1 else 0 }, {
                p.wallpaperType = if (it == 1) Prefs.TYPE_GLOW else Prefs.TYPE_SOLID
                activity.wallpaper.refresh(); activity.applyAppearance()
            }, "Uni est le plus léger ; la lueur prend la couleur de l’appli sélectionnée"),
            Toggle("Bouton Mode enfants", "Sur l’accueil, à côté de Paramètres", { p.showKidsChip }, { p.showKidsChip = it; activity.applyAppearance() }),
        )
    }

    private fun wallpapersPage() = Page("Fonds d’écran") {
        val cat = activity.wallpaper.catalog
        val all = cat.all(p.importedWallpapers).map { it.id to it.name }
        val items = ArrayList<Item>()
        val types = listOf(Prefs.TYPE_SOLID, Prefs.TYPE_GLOW, Prefs.TYPE_IMAGE)
        items += Choice("Fond", listOf("Uni", "Lueur d’ambiance", "Fond d’écran"),
            { types.indexOf(p.wallpaperType).let { if (it < 0) 2 else it } }, {
            p.wallpaperType = types[it]
            activity.wallpaper.refresh()
            activity.applyAppearance()
        }, "Uni est le plus léger ; la lueur prend la couleur de l’appli sélectionnée")
        items += WallpaperGrid(all, if (p.wallpaperType == Prefs.TYPE_IMAGE) p.wallpaperId else null) { id ->
            activity.wallpaper.select(id)
            activity.applyAppearance()
            reload()
        }
        items += Buttons(listOf(
            Triple(R.drawable.ic_add_image, "Ajouter un fond personnel") { activity.withStoragePermission { push(importPage()) } },
        ))
        items += Choice("Changer de fond", Prefs.ROTATION_CHOICES.map { minutesLabel(it) },
            { Prefs.ROTATION_CHOICES.indexOf(p.rotationMinutes).coerceAtLeast(0) },
            { p.rotationMinutes = Prefs.ROTATION_CHOICES[it]; p.lastWallpaperChange = System.currentTimeMillis(); activity.wallpaper.refresh() })
        items += Section("Vidéo")
        items += Nav("Fond vidéo", { if (p.wallpaperType == Prefs.TYPE_VIDEO) "Activé · " + File(p.videoPath).name else "Utiliser un MP4 local (sans le son)" }) {
            activity.withStoragePermission { push(videoPage()) }
        }
        if (p.importedWallpapers.isNotEmpty()) items += Nav("Retirer les fonds importés") { push(removeImportsPage()) }
        items
    }

    private fun importPage() = Page("Ajouter un fond personnel") {
        val files = activity.wallpaper.catalog.scanMedia(video = false)
        if (files.isEmpty()) listOf(
            Info("Aucune image trouvée. Copiez des fichiers JPG ou PNG dans /sdcard/AuraTV (par exemple avec Downloader ou adb push), puis revenez ici.", ""),
        ) else files.map { f ->
            Pick(f.name, f.parentFile?.name + " · " + (f.length() / 1024) + " Ko", false,
                thumb = { cb -> activity.loadFileThumb(f, cb) }) {
                activity.importWallpaper(f) { pop() }
            }
        }
    }

    private fun removeImportsPage() = Page("Retirer les fonds importés") {
        p.importedWallpapers.mapIndexed { i, id ->
            Pick("Import ${i + 1}", "OK pour supprimer", false, thumb = { cb -> activity.loadThumb(id, cb) }) {
                activity.removeImported(id)
                if (p.importedWallpapers.isEmpty()) pop() else reload()
            }
        }
    }

    private fun videoPage() = Page("Fond vidéo") {
        val files = activity.wallpaper.catalog.scanMedia(video = true)
        val items = ArrayList<Item>()
        items += Info("Lu sans le son (la piste audio n’est jamais ouverte) et décodé par la puce. Les images cinématiques consomment moins.", "")
        if (p.wallpaperType == Prefs.TYPE_VIDEO) items += Action("Revenir aux images") {
            p.wallpaperType = Prefs.TYPE_IMAGE; activity.wallpaper.refresh(); reload()
        }
        if (files.isEmpty()) items += Info("Aucune vidéo trouvée. Copiez un MP4 (H.264, 1080p conseillé) dans /sdcard/AuraTV ou Movies.", "")
        for (f in files) items += Pick(f.name, f.parentFile?.name + " · " + (f.length() / (1024 * 1024)) + " Mo",
            p.wallpaperType == Prefs.TYPE_VIDEO && p.videoPath == f.path, null) {
            p.videoPath = f.path
            p.wallpaperType = Prefs.TYPE_VIDEO
            p.videoWarningShown = false
            activity.wallpaper.refresh()
            reload()
        }
        items
    }

    private fun appsPage() = Page("Applis") {
        listOf(
            Nav("Favoris", { "${p.favorites.size} épinglées · choisissez les applis affichées" }) { push(favoritesPage()) },
            Nav("Applis masquées", { "${p.hidden.size} masquée(s)" }) { push(hiddenPage()) },
            Toggle("Ajouter les nouvelles applis TV aux favoris", get = { p.autoAddNew }, set = { p.autoAddNew = it }),
            Toggle("Afficher les utilitaires système", "Applis système hors TV, comme les gestionnaires de fichiers", { p.showSystemApps },
                { p.showSystemApps = it; activity.rebuildHome() }),
            Choice("Ordre de toutes les applis", listOf("A–Z", "Installées récemment"), { p.allAppsSort }, { p.allAppsSort = it; activity.rebuildHome() }),
            Action("Actualiser la liste des applis", "Relire les applis installées et redessiner les icônes") {
                activity.tiles.clearAll(); activity.repo.refresh(); activity.toast("Actualisation des applis…")
            },
            Action("Réinitialiser les favoris", "Revenir à la sélection automatique") {
                activity.openOverlay(ConfirmOverlay(activity, "Réinitialiser les favoris ?",
                    "Vos applis épinglées et leur ordre seront remplacés par la sélection par défaut.",
                    listOf("Réinitialiser" to { activity.resetFavorites() }, "Annuler" to {})))
            },
        )
    }

    private fun favoritesPage() = Page("Favoris") {
        val favs = p.favorites.toHashSet()
        AppOrdering.sortForAllApps(AppOrdering.visible(activity.repo.apps, p.hiddenSet(), p.showSystemApps), 0).map { e ->
            Pick(e.label, if (e.key in favs) "Sur l’accueil" else null, e.key in favs,
                thumb = { cb -> activity.tiles.get(e, Style.tileW(p.iconSize), Style.tileH(p.iconSize)) { cb(it) }?.let(cb) }) {
                activity.setFavorite(e, e.key !in p.favorites)
                reload()
            }
        }
    }

    private fun hiddenPage() = Page("Applis masquées") {
        val hidden = p.hiddenSet()
        val apps = activity.repo.apps.filter { it.key in hidden }
        if (apps.isEmpty()) listOf(Info("Aucune appli masquée. Maintenez OK sur une appli et choisissez Masquer.", ""))
        else apps.map { e ->
            Pick(e.label, "OK pour réafficher", false,
                thumb = { cb -> activity.tiles.get(e, Style.tileW(p.iconSize), Style.tileH(p.iconSize)) { cb(it) }?.let(cb) }) {
                activity.setHidden(e, false)
                reload()
            }
        }
    }

    private fun kidsPage() = Page("Mode enfants") {
        val family = activity.family
        listOf(
            Action("Lancer le mode enfants", "N’affiche que les applis choisies. Sortie avec votre code.") { activity.startKidsMode() },
            Nav("Applis visibles par les enfants", { "${activity.repo.apps.count { it.packageName in family.allowed }} choisie(s)" }) {
                push(Page("Applis visibles par les enfants") {
                    val selected = family.allowed
                    AppOrdering.sortForAllApps(activity.repo.apps, 0).map { app ->
                        Pick(app.label, null, app.packageName in selected, null) {
                            family.allowed = if (app.packageName in selected) selected - app.packageName else selected + app.packageName
                            reload()
                        }
                    }
                })
            },
            Choice("Décor", listOf("Automatique", "Jour", "Nuit"), { p.kidsScenery },
                { p.kidsScenery = it }, "Automatique : jour de 6 h à 18 h sur cette télé."),
            Action("Choisir ou changer le code", "Code oublié ? Réinstallez NixTV Home pour effacer ses données.") {
                val choose = { activity.pin.set { reload() } }
                if (family.hasPin) activity.pin.verify(choose) else choose()
            },
            Toggle("Code pour les réglages", "Verrouille aussi les réglages en mode normal.", { family.lockSettings }) { on ->
                val save = { family.lockSettings = on; reload() }
                if (family.hasPin) activity.pin.verify(save) else activity.pin.set(save)
            }
        )
    }

    fun resumeRemoteSetup() {
        showSection(sections.indexOfFirst { it.title == "Télécommande" })
        remoteButtons.resumeSetup()
    }

    private fun remotePage(): Page = remoteButtons.page()

    internal val remoteButtons = RemoteButtons(activity, ::push, { stack.lastOrNull() }, {
        showSection(sections.indexOfFirst { it.title == "Télécommande" })
        focusContent()
    }, ::reload)

    private fun layoutPage() = Page("Disposition") {
        val items = ArrayList<Item>()
        // NixTV Home : toujours des rangées (la grille et la position du dock ont été retirées).
        if (!p.homeGrid) {
            items += Choice("Taille des favoris", Style.SIZE_NAMES, { p.iconSize }, { p.iconSize = it; activity.applyAppearance() })
            items += Toggle("Rangée Utilisées récemment", get = { p.showRecentsRow }, set = { p.showRecentsRow = it; activity.refreshRecents(); activity.rebuildHome() })
            items += Toggle("Rangée Toutes les applis", "Une rangée de plus avec toutes les autres applis", { p.showAppsRow }, { p.showAppsRow = it; activity.rebuildHome() })
        }
        items += Choice("Animations", listOf("Douces", "Normales", "Rapides", "Désactivées"), { p.uiAnimSpeed }, { p.uiAnimSpeed = it; Style.load(p) })
        items
    }

    private fun nixPage() = Page("NixTV") {
        val installed = com.auratv.launcher.nixtv.NixTvLauncher.isInstalled(ctx)
        listOf(
            Info("NixTV", when {
                !installed -> "Non installé"
                activity.nixConnected() -> "Connecté"
                else -> "Installé, sans rangées (version trop ancienne ?)"
            }),
            Toggle("Rangées NixTV", "Chaînes favorites, Reprendre et matchs en direct en haut de l’accueil",
                { p.nixRows }, { p.nixRows = it; activity.applyAppearance() }),
            Toggle("Grand fond flouté", "L’image de l’élément sélectionné, floutée, derrière l’accueil",
                { p.heroBackdrop }, { p.heroBackdrop = it; activity.applyAppearance() }),
            Toggle("Aperçu vidéo des chaînes", "Sur une chaîne favorite sélectionnée 1,5 s, sans le son",
                { p.nixPreview }, { p.nixPreview = it; if (!it) activity.stopPreview() }),
            Action("Météo", "Ville affichée à côté de la date (Open-Meteo, sans compte)",
                value = p.weatherCity.ifEmpty { "Désactivée" }) {
                activity.openOverlay(TextInputOverlay(activity, "Ville pour la météo",
                    "Exemple : Lyon. Laissez vide pour masquer la météo.", p.weatherCity) { city ->
                    p.weatherCity = city.trim()
                    p.weatherFetchedAt = 0L
                    activity.refreshWeather(force = true)
                    reload()
                })
            },
        )
    }

    private fun systemPage() = Page("Système") {
        val items = ArrayList<Item>()
        val fire = HomeRedirect.isFireOs(ctx)
        items += Action(if (fire) "Réglages Fire TV" else "Réglages de la télé", "Réseau, image, son, applis…", icon = R.drawable.ic_system) { activity.openSystemSettings() }
        if (fire) items += Nav("Touche Accueil", { homeButtonSummary() }) { push(homeButtonPage()) }
        else items += Action("Faire de NixTV Home l’écran d’accueil",
            if (DefaultHome.isAuraHome(ctx)) "C’est fait : la touche Accueil ouvre NixTV Home" else "Pour que la touche Accueil ouvre NixTV Home") { activity.offerDefaultHome() }
        items += Toggle("Garder la télé légère", "Libère les images en cache quand vous quittez l’accueil.",
            { p.keepTvLight }, { p.keepTvLight = it })
        items += Toggle("Mises à jour automatiques", "Au démarrage de la télé, installe la dernière version publiée",
            { p.autoUpdate }, { p.autoUpdate = it; if (it) activity.checkForUpdate() })
        items += Action("Rechercher une mise à jour", "Version installée : ${BuildConfig.VERSION_NAME}") { activity.checkForUpdate(manual = true) }
        items += Section("Sauvegarde")
        items += Action("Sauvegarder les réglages", "Choisir où enregistrer vos réglages") { push(backupPage(true)) }
        items += Action("Restaurer une sauvegarde", "Choisir un fichier de réglages") { push(backupPage(false)) }
        items += Action("Réinitialiser NixTV Home", "Thème, fond, favoris : tout") {
            activity.openOverlay(ConfirmOverlay(activity, "Réinitialiser NixTV Home ?",
                "Tous les réglages, favoris et applis masquées reviennent par défaut. Les images importées sont gardées.",
                listOf("Tout réinitialiser" to { activity.resetAll() }, "Annuler" to {})))
        }
        items
    }

    private fun backupPage(export: Boolean) = Page(if (export) "Sauvegarder les réglages" else "Restaurer une sauvegarde") {
        buildList {
            val picker = activity.backupDocumentIntent(export)
            if (picker != null) add(Action("Choisir un emplacement", "Clés USB ou partages réseau proposés par le sélecteur de fichiers") {
                activity.pickBackupDocument(picker, export)
            })
            val drives = com.auratv.launcher.settings.BackupFiles.usbFiles(ctx, export)
            if (picker == null && drives.isEmpty())
                add(Info("Branchez une clé USB, puis rouvrez cette page pour la choisir.", ""))
            for (file in drives) {
                val volume = file.path.substringBefore("/Android/")
                add(Action("Clé USB · $volume", if (export) "Débranchez la clé avant une remise à zéro." else file.name) {
                    if (export && file.exists()) activity.openOverlay(ConfirmOverlay(activity, "Remplacer la sauvegarde USB ?",
                        file.path, listOf("Remplacer" to { activity.transferBackup(file, true) }, "Annuler" to {})))
                    else activity.transferBackup(file, export)
                })
            }
            add(Action("Cette télé", activity.backupFile().path) { activity.transferBackup(activity.backupFile(), export) })
            if (export) add(Info("Avant une remise à zéro, gardez une copie sur une clé ou un partage réseau.", ""))
        }
    }

    private fun homeButtonSummary(): String = when {
        !HomeRedirect.isFireOs(ctx) -> "Inutile sur cet appareil"
        !p.redirectEnabled -> "Désactivées"
        !HomeRedirect.hasUsageAccess(ctx) -> "Activé · autorisation unique nécessaire"
        else -> "Activé"
    }

    private fun applyRedirect() = HomeRedirect.apply(ctx, p)

    /** Overlay access: the system screen where the TV has one, otherwise the one-time ADB command. */
    private fun askOverlayAccess() {
        if (HomeRedirect.openOverlaySettings(activity)) return
        activity.openOverlay(ConfirmOverlay(activity, "Autoriser NixTV Home à couvrir l’accueil Amazon",
            "Cette télé n’a pas de réglage pour ça. Lancez une fois depuis un ordinateur du même réseau :\n\n" +
                "${HomeRedirect.overlayCommand(ctx)}\n\nEn attendant, le cache reste désactivé et l’accueil Amazon s’affiche comme avant. " +
                "tools/aura-setup le fait pour vous.",
            listOf("OK" to { reload() })))
    }

    private fun homeButtonPage() = Page("Touche Accueil") {
        val items = ArrayList<Item>()
        if (!HomeRedirect.isFireOs(ctx)) {
            items += Info("Cet appareil permet de choisir NixTV Home comme appli d’accueil directement.", "")
            items += Action("Faire de NixTV Home l’écran d’accueil") { activity.offerDefaultHome() }
            return@Page items
        }
        val hijack = HomeRedirect.installedHijack(ctx)
        items += Toggle("Ouvrir NixTV Home avec la touche Accueil", "Intégré à NixTV Home, sans autre appli", { p.redirectEnabled }) { on ->
            if (on && hijack != null) {
                activity.openOverlay(ConfirmOverlay(activity, "Launcher Hijack est installé",
                    "S’il redirige encore la touche Accueil vers un autre lanceur, les deux se gêneront. Pendant l’essai de la redirection de NixTV Home, " +
                        "arrêtez Launcher Hijack (ou faites-le pointer vers NixTV Home). Vous pourrez revenir en arrière.",
                    listOf("Activer la redirection de NixTV Home" to { p.redirectEnabled = true; applyRedirect(); reload() }, "Annuler" to { reload() })))
            } else {
                p.redirectEnabled = on
                applyRedirect()
            }
        }
        items += Toggle("Ouvrir NixTV Home au démarrage", "S’ouvre une fois quand la Fire TV a fini de démarrer",
            { p.openAfterRestart }, { p.openAfterRestart = it; applyRedirect() })
        val access = HomeRedirect.hasUsageAccess(ctx)
        items += Info("Accès aux données d’utilisation", if (access) "Accordé ✓" else "Non accordé")
        if (!access) items += Info("À accorder une fois depuis un ordinateur :\n${HomeRedirect.usageAccessCommand(ctx)}", "")
        items += Choice("Vitesse de détection", HomeRedirect.SPEED_NAMES, { p.redirectSpeed }, { p.redirectSpeed = it; applyRedirect() },
            "Fire OS bloque les changements d’appli environ 5 s après Accueil ; une détection rapide aide surtout après Retour")
        val overlay = CoverOverlay.permitted(ctx)
        items += Toggle("Cacher l’accueil Amazon pendant le passage",
            when {
                overlay -> "Couvre l’écran Amazon jusqu’à l’ouverture de NixTV Home · Retour reste sur l’accueil Amazon"
                p.redirectCover -> "Désactivé tant que la superposition n’est pas autorisée (l’accueil Amazon s’affiche comme avant)"
                else -> "Nécessite la superposition (demandée à l’activation)"
            },
            { p.redirectCover }) { on ->
            p.redirectCover = on
            applyRedirect()
            if (on && !CoverOverlay.permitted(ctx)) askOverlayAccess()
        }
        items += Toggle("Double appui sur Accueil pour l’accueil Amazon", "Appuyez encore sur Accueil dans les 3 s qui suivent l’arrivée de NixTV Home",
            { p.redirectDoublePress }, { p.redirectDoublePress = it; applyRedirect() })
        items += Toggle("Rester actif en arrière-plan", "Conseillé sur les appareils de 1,5 Go", { p.redirectResident },
            { p.redirectResident = it; applyRedirect() })
        items += Action("Ouvrir l’accueil Amazon", "Une fois, sans redirection") {
            if (!HomeRedirect.openAmazonHome(ctx)) activity.toast("L’accueil Amazon n’est pas disponible")
        }
        items += Section("Expérimental")
        val acc = HomeRedirect.accessibilityEnabled(ctx)
        items += Toggle("Mode instantané (accessibilité)",
            if (acc) "Service d’accessibilité activé · maintenez Accueil pour l’accueil Amazon" else "Nécessite le service d’accessibilité de NixTV Home (voir README)",
            { p.redirectInstant }, { p.redirectInstant = it; applyRedirect() })
        items += Section("Redirections récentes")
        val log = p.redirectLog
        if (log.isEmpty()) items += Info("Aucune pour l’instant", "")
        val fmt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
        for (line in log.take(8)) {
            val parts = line.split('|')
            if (parts.size < 4) continue
            items += Info("${fmt.format(java.util.Date(parts[0].toLong()))} · ${parts[1].substringBefore(':')}",
                "${parts[2]} ms  (détectée en ${parts[3]} ms)")
        }
        items
    }

    private fun aboutPage() = Page("À propos") {
        val rt = Runtime.getRuntime()
        listOf(
            Info("Version", BuildConfig.VERSION_NAME),
            Info("Appareil", "${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"),
            Info("Accueil prêt en", activity.startupMs?.let { "$it ms" } ?: "—"),
            Info("Mémoire du lanceur (PSS)", "${android.os.Debug.getPss() / 1024} Mo"),
            Info("Mémoire Java utilisée", "${(rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)} Mo"),
            Info("Applis trouvées", "${activity.repo.apps.size}"),
            Info("Réglé pour cette télé", p.sp.getString("profile_label", null) ?: "—"),
            Info("Vie privée", "Aucun compte, aucun pistage"),
        )
    }

    // ---------------------------------------------------------------- small views

    /** Dark glass over the wallpaper, fading out at the top so Home's brand and clock stay visible. */
    private class Backdrop(c: Context) : View(c) {
        private val paint = Paint()

        override fun onDraw(cv: Canvas) {
            val t = Style.theme
            val top = 70f * Dp.density
            val solid = 106f * Dp.density
            paint.shader = LinearGradient(0f, top, 0f, solid, Style.withAlpha(t.panel, 0), Style.withAlpha(t.panel, 255), Shader.TileMode.CLAMP)
            cv.drawRect(0f, top, width.toFloat(), solid, paint)
            paint.shader = null
            paint.color = Style.withAlpha(t.panel, 255)
            cv.drawRect(0f, solid, width.toFloat(), height.toFloat(), paint)
            paint.color = Style.withAlpha(t.shade, 90)
            cv.drawRect(0f, 0f, width.toFloat(), top, paint)
        }
    }

    private class SideItem(c: Context, icon: Int, label: String) : LinearLayout(c) {
        private val img = ImageView(c).apply { setImageResource(icon) }
        private val text = TextView(c).apply { text = label; sizeDp(16f); typeface = Style.REGULAR }
        private var isSelectedSection = false

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
            setPadding(14.dp, 0, 12.dp, 0)
            addView(img, LayoutParams(20.dp, 20.dp))
            addView(text, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = 14.dp })
        }

        fun refresh(selected: Boolean) {
            isSelectedSection = selected
            val t = Style.theme
            background = when {
                isFocused -> Style.focusHighlight()
                selected -> GradientDrawable().apply { setColor(Style.withAlpha(t.text, 22)); cornerRadius = 10f * Dp.density }
                else -> null
            }
            val c = if (isFocused || selected) t.text else Style.withAlpha(t.text, 175)
            text.setTextColor(c)
            img.setColorFilter(c)
        }

        override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
            super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
            refresh(isSelectedSection)
        }
    }

    /** Focusable picture card with a caption (themes, wallpapers). */
    private class Card(c: Context, w: Int, h: Int, title: String, private val selected: Boolean) : LinearLayout(c) {
        val image = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        private val frame = FrameLayout(c)
        private val ring = View(c)
        private val badge = CheckBadge(c)
        private val caption = TextView(c).apply {
            text = title; sizeDp(12f); gravity = Gravity.CENTER_HORIZONTAL; maxLines = 1
        }

        init {
            orientation = VERTICAL
            isFocusable = true
            isClickable = true
            clipChildren = false
            if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
            image.setBackgroundColor(Style.theme.placeholder)
            frame.clipToOutline = true
            frame.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 8f * Dp.density)
                }
            }
            frame.addView(image, FrameLayout.LayoutParams(w, h))
            frame.addView(ring, FrameLayout.LayoutParams(w, h))
            badge.visibility = if (selected) View.VISIBLE else View.GONE
            frame.addView(badge, FrameLayout.LayoutParams(22.dp, 22.dp, Gravity.TOP or Gravity.END).apply {
                topMargin = 6.dp; rightMargin = 6.dp
            })
            addView(frame, LayoutParams(w, h))
            addView(caption, LayoutParams(w, LayoutParams.WRAP_CONTENT).apply { topMargin = 6.dp })
            frame.pivotX = w / 2f; frame.pivotY = h / 2f
            refresh()
        }

        private fun refresh() {
            val t = Style.theme
            ring.background = GradientDrawable().apply {
                cornerRadius = 8f * Dp.density
                setColor(Color.TRANSPARENT)
                // Focus is the ring; "selected" is the ✓ badge, so focused + selected shows both.
                if (isFocused) setStroke((FocusSpec.ringDp(t.ringWidthDp) * Dp.density).toInt(), t.ring)
                else setStroke(1.dp, Style.withAlpha(t.text, 30))
            }
            caption.setTextColor(if (isFocused || selected) t.text else Style.withAlpha(t.text, 170))
        }

        override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
            super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
            refresh()
            val s = if (gainFocus) FocusSpec.SMALL_SCALE else 1f
            frame.animate().scaleX(s).scaleY(s).setDuration(Style.dur(if (gainFocus) FocusSpec.IN_MS else FocusSpec.OUT_MS))
                .setInterpolator(Style.easeOut).start()
        }
    }

    private class Swatch(c: Context, private val color: Int, private val selected: Boolean, private val auto: Boolean) : View(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            isFocusable = true
            isClickable = true
            if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
            contentDescription = if (auto) "Couleur du thème" else "Couleur d’accent"
        }

        override fun onDraw(cv: Canvas) {
            val r = width / 2f
            if (isFocused) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = FocusSpec.ringDp(Style.theme.ringWidthDp) * Dp.density
                paint.color = Style.theme.ring
                cv.drawCircle(r, r, r - paint.strokeWidth, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = color
            cv.drawCircle(r, r, r * 0.62f, paint)
            if (auto && !selected) { // inner ring marks "par défaut"
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f * Dp.density
                paint.color = Style.withAlpha(Color.BLACK, 120)
                cv.drawCircle(r, r, r * 0.36f, paint)
            }
            if (selected) CheckBadge.drawCheck(cv, r, r, r * 0.30f, Style.contrastOn(color), paint)
        }

        override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
            super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
            invalidate()
            val s = if (gainFocus) FocusSpec.SMALL_SCALE else 1f
            animate().scaleX(s).scaleY(s).setDuration(Style.dur(if (gainFocus) FocusSpec.IN_MS else FocusSpec.OUT_MS))
                .setInterpolator(Style.easeOut).start()
        }
    }

    private class PillButton(c: Context, icon: Int, label: String) : LinearLayout(c) {
        private val img = ImageView(c).apply { setImageResource(icon) }
        private val text = TextView(c).apply { text = label; sizeDp(15f); typeface = Style.REGULAR }

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
            addView(img, LayoutParams(20.dp, 20.dp))
            addView(text, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = 10.dp })
            refresh()
        }

        private fun refresh() {
            val t = Style.theme
            background = GradientDrawable().apply {
                cornerRadius = 10f * Dp.density
                setColor(if (isFocused) Style.withAlpha(Style.accent, FocusSpec.FILL_ALPHA) else Style.withAlpha(t.text, 18))
                setStroke(1.dp, if (isFocused) Style.withAlpha(Style.accent, FocusSpec.STROKE_ALPHA) else Style.withAlpha(t.text, 40))
            }
            text.setTextColor(t.text)
            img.setColorFilter(t.text)
        }

        override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
            super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
            refresh()
        }
    }

    /** "Choisi" marker: accent disc with a white ✓, drawn in one pass. */
    private class CheckBadge(c: Context) : View(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(cv: Canvas) {
            val r = width / 2f
            paint.style = Paint.Style.FILL
            paint.color = Style.accent
            cv.drawCircle(r, r, r, paint)
            drawCheck(cv, r, r, r * 0.55f, Style.contrastOn(Style.accent), paint)
        }

        companion object {
            fun drawCheck(cv: Canvas, cx: Float, cy: Float, s: Float, color: Int, paint: Paint) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = maxOf(1.6f * Dp.density, s * 0.28f)
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = color
                val path = android.graphics.Path()
                path.moveTo(cx - s * 0.75f, cy + s * 0.02f)
                path.lineTo(cx - s * 0.2f, cy + s * 0.55f)
                path.lineTo(cx + s * 0.8f, cy - s * 0.5f)
                cv.drawPath(path, paint)
                paint.strokeCap = Paint.Cap.BUTT
                paint.style = Paint.Style.FILL
            }
        }
    }

    /** iOS-style switch drawn in one pass. */
    private class ToggleView(c: Context) : View(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var checked = false
            set(v) { field = v; invalidate() }

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            paint.color = if (checked) Style.accent else Style.withAlpha(Style.theme.text, 60)
            cv.drawRoundRect(RectF(0f, 0f, w, h), h / 2, h / 2, paint)
            // Knob contrasts with the track (a white accent, e.g. Minimal Dark, hid the "on" state).
            paint.color = if (checked) Style.contrastOn(Style.accent) else Color.WHITE
            val r = h / 2 - 3f * Dp.density
            cv.drawCircle(if (checked) w - h / 2 else h / 2, h / 2, r, paint)
        }
    }
}
