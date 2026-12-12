package com.auratv.launcher.nixtv

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Faux NixTV pour les tests et les captures : chaînes et films fictifs, images dessinées à la volée.
 * Reproduit exactement le contrat de docs/CONTRAT-NIXTV.md (lecture seule).
 */
class FakeNixProvider : ContentProvider() {

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        val now = NOW
        val min = 60_000L
        val c = NixTvContract
        return when (uri.lastPathSegment) {
            c.PATH_INFO -> MatrixCursor(arrayOf(c.COL_VERSION)).apply { addRow(arrayOf<Any>(VERSION)) }
            c.PATH_CHANNELS -> MatrixCursor(arrayOf(c.COL_ID, c.COL_KIND, c.COL_TITLE, c.COL_SUBTITLE, c.COL_DESCRIPTION,
                c.COL_NEXT, c.COL_IMAGE, c.COL_START, c.COL_END, c.COL_TARGET, c.COL_PREVIEW)).apply {
                CHANNELS.forEachIndexed { i, ch ->
                    // Contrat v2 : aperçu local pour la première chaîne ; la deuxième donne (à tort)
                    // une adresse de fournisseur, que le lanceur doit ignorer.
                    val preview = when (i) { 0 -> PREVIEW_OK; 1 -> "http://fournisseur.exemple:8080/live/u/p/101.ts"; else -> null }
                    addRow(arrayOf<Any?>(i + 1L, c.KIND_CHANNEL, ch[0], ch[1], ch[2], ch[3], img("logo", i),
                        now - (12 + i * 9) * min, now + (35 + i * 7) * min, "chaine:${100 + i}", preview))
                }
                // Chaîne sans programme ni logo : son nom ne doit apparaître qu'une fois.
                addRow(arrayOf<Any?>(50L, c.KIND_CHANNEL, "Dessins animés 24/24", "", "", "", "", 0L, 0L, "chaine:150", null))
                // Ligne invalide (pas de cible) : doit être ignorée.
                addRow(arrayOf<Any?>(99L, c.KIND_CHANNEL, "Sans cible", "", "", "", "", 0L, 0L, "", null))
            }
            // Contrat v3 : chaînes regardées dernièrement. La deuxième est aussi une favorite (NixTV
            // pris entre deux lectures) : le lanceur ne doit pas la montrer deux fois.
            c.PATH_RECENT -> MatrixCursor(arrayOf(c.COL_ID, c.COL_KIND, c.COL_TITLE, c.COL_SUBTITLE, c.COL_NEXT,
                c.COL_IMAGE, c.COL_START, c.COL_END, c.COL_TARGET)).apply {
                RECENT.forEachIndexed { i, ch ->
                    addRow(arrayOf<Any?>(i + 1L, c.KIND_CHANNEL, ch[0], ch[1], ch[2], img("logo", 100 + i),
                        now - (20 + i * 5) * min, now + (25 + i * 11) * min, "chaine:${200 + i}"))
                    if (i == 0) addRow(arrayOf<Any?>(9L, c.KIND_CHANNEL, CHANNELS[3][0], CHANNELS[3][1], CHANNELS[3][3],
                        img("logo", 3), now - 30 * min, now + 30 * min, "chaine:103"))
                }
            }
            c.PATH_RESUME -> MatrixCursor(arrayOf(c.COL_ID, c.COL_KIND, c.COL_TITLE, c.COL_SUBTITLE, c.COL_DESCRIPTION,
                c.COL_IMAGE, c.COL_BACKDROP, c.COL_POSITION, c.COL_DURATION, c.COL_TARGET)).apply {
                MOVIES.forEachIndexed { i, m ->
                    // Grande image (style TMDB) pour les deux premiers films seulement : les autres gardent le flou.
                    addRow(arrayOf<Any?>(i + 1L, m[0], m[1], m[2], m[3], img("poster", i), if (i < 2) img("backdrop", i) else null,
                        (20 + i * 17) * min, (95 + i * 10) * min, "${m[0]}:${500 + i}"))
                }
            }
            // NixTV 3.0.69 : aperçu de la chaîne du match, comme pour une chaîne favorite.
            c.PATH_LIVE -> MatrixCursor(arrayOf(c.COL_ID, c.COL_KIND, c.COL_TITLE, c.COL_SUBTITLE, c.COL_NEXT,
                c.COL_IMAGE, c.COL_START, c.COL_END, c.COL_TARGET, c.COL_PREVIEW)).apply {
                addRow(arrayOf<Any?>(1L, c.KIND_MATCH, "Lyon – Marseille", "Championnat · 2e mi-temps", "Sport Arena",
                    img("logo", 2), now - 70 * min, now + 25 * min, "match:1", PREVIEW_MATCH))
                addRow(arrayOf<Any?>(2L, c.KIND_MATCH, "Lille – Nantes", "Championnat", "Sport Arena 2",
                    img("logo", 2), now + 40 * min, now + 150 * min, "match:2", null))
            }
            else -> null
        }
    }

    private fun img(kind: String, i: Int) = "content://${NixTvContract.AUTHORITY}/image/$kind/$i"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val seg = uri.pathSegments
        if (seg.size < 3 || seg[0] != "image") return null
        val i = seg[2].toInt()
        val f = File(context!!.cacheDir, "fake-${seg[1]}-$i.png")
        if (!f.exists()) f.outputStream().use {
            when (seg[1]) { "logo" -> logo(i); "backdrop" -> scene(i); else -> poster(i) }.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        /** Heure figée des captures (lundi 30 novembre 2026, 20 h 41). */
        var NOW = 1_796_067_660_000L
        /** Version du contrat annoncée (2 : NixTV sans la rangée des dernières chaînes). */
        @Volatile var VERSION = 3
        const val PREVIEW_OK = "http://127.0.0.1:8765/apercu/100?jeton=essai"
        /** Aperçu de la chaîne d'un match en direct (NixTV 3.0.69). */
        const val PREVIEW_MATCH = "http://127.0.0.1:8765/apercu/102?jeton=essai"

        val CHANNELS = listOf(
            listOf("Horizon", "Le Grand Voyage", "Des Alpes au Sahara, un tour du monde en train de nuit.", "Journal de la nuit"),
            listOf("Cinéma Club", "Les Lumières de la ville", "Un classique restauré, présenté par la rédaction.", "Court métrage"),
            listOf("Sport Arena", "Lyon – Marseille", "Championnat, 15e journée, en direct du stade.", "L’après-match"),
            listOf("Info 24", "Le journal du soir", "Toute l’actualité de la journée.", "Météo"),
            listOf("Découverte", "Océans secrets", "Plongée dans les grands fonds.", "Planète sauvage"),
            listOf("Jeunesse", "Les Explorateurs", "Dessin animé.", "Le Petit Atelier"),
        )
        /** Dernières chaînes regardées (hors favorites). */
        val RECENT = listOf(
            listOf("Musique Live", "Concert au Zénith", "Clips"),
            listOf("Histoire", "Les Grandes Batailles", "Le Dossier"),
        )
        val MOVIES = listOf(
            listOf("film", "Nuit Polaire", "", "Une station isolée, une tempête, un secret."),
            listOf("episode", "La Brigade", "S02 E05 · Le témoin", ""),
            listOf("film", "Le Dernier Été", "", "Chronique douce-amère d’un été en Provence."),
            listOf("episode", "Station Orbitale", "S01 E03 · Dérive", ""),
            listOf("film", "Rivages", "", ""),
        )
        private val COLORS = intArrayOf(0xFFE8A33D.toInt(), 0xFFE0405E.toInt(), 0xFF2FB36D.toInt(),
            0xFF3D8BE8.toInt(), 0xFF18B5C4.toInt(), 0xFFA05CE6.toInt())

        /** Logo fictif : sigle blanc sur pastille de couleur, fond transparent. */
        fun logo(i: Int): Bitmap {
            val b = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = COLORS[i % COLORS.size]
            c.drawRoundRect(8f, 14f, 232f, 106f, 46f, 46f, p)
            p.color = Color.WHITE; p.textSize = 54f; p.isFakeBoldText = true; p.textAlign = Paint.Align.CENTER
            val name = if (i >= 100) RECENT[(i - 100) % RECENT.size][0] else CHANNELS[i % CHANNELS.size][0]
            val sigle = name.split(' ').joinToString("") { it.take(1) }.take(3).let { if (it.length == 1) name.take(3) else it }
            c.drawText(sigle.uppercase(), 120f, 79f, p)
            return b
        }

        /** Grande image fictive 16:9 : ciel, soleil et collines. */
        fun scene(i: Int): Bitmap {
            val w = 1280; val h = 720
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val (sky, ground) = if (i == 0) Color.rgb(28, 60, 120) to Color.rgb(8, 20, 40) else Color.rgb(230, 120, 60) to Color.rgb(60, 30, 50)
            p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), sky, Color.rgb(250, 200, 150), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
            p.color = Color.argb(230, 255, 240, 200); c.drawCircle(w * 0.72f, h * 0.38f, 70f, p)
            p.color = ground
            val path = android.graphics.Path().apply {
                moveTo(0f, h * 0.7f); quadTo(w * 0.3f, h * 0.5f, w * 0.55f, h * 0.68f); quadTo(w * 0.8f, h * 0.82f, w.toFloat(), h * 0.6f)
                lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
            }
            c.drawPath(path, p)
            return b
        }

        /** Affiche fictive : dégradé et titre. */
        fun poster(i: Int): Bitmap {
            val b = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val col = COLORS[(i + 3) % COLORS.size]
            p.shader = LinearGradient(0f, 0f, 200f, 300f, col, Color.rgb(10, 12, 24), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 200f, 300f, p)
            p.shader = null
            p.color = Color.argb(70, 255, 255, 255)
            c.drawCircle(150f, 90f, 60f, p)
            p.color = Color.WHITE; p.textSize = 24f; p.isFakeBoldText = true
            val title = MOVIES[i % MOVIES.size][1]
            c.drawText(title.uppercase(), 14f, 250f, p)
            return b
        }
    }
}
