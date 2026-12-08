package com.auratv.launcher.nixtv

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.util.Log
import com.auratv.launcher.util.Bg

/**
 * Lit les rangées de NixTV dans son fournisseur et prévient quand elles changent.
 *
 * Sans NixTV, avec un NixTV trop ancien (pas de fournisseur) ou en cas d'erreur, le résultat est
 * simplement vide : les rangées ne s'affichent pas et rien ne plante.
 */
class NixTvSource(private val ctx: Context) {

    fun interface Listener { fun onNixTv(snapshot: NixSnapshot) }

    var snapshot: NixSnapshot = NixSnapshot.EMPTY
        private set
    private var listener: Listener? = null
    private var token = 0
    private var observing = false
    /** Premier résultat après [start] : l'accueil le reçoit même s'il est identique au dernier lu. */
    private var notifyNext = false
    /** Fin du premier programme ou match affiché : passé ce moment, NixTV est relu ([reloadIfEnded]). */
    private var nextEnd = Long.MAX_VALUE

    /** Les changements arrivent souvent en rafale (guide des programmes) : une seule relecture. */
    private val reload = Runnable { load() }

    /**
     * NixTV installé mais injoignable (il démarre encore, la télé est chargée : Android abandonne
     * un fournisseur qui met plus de 10 s à répondre) : relu un peu plus tard, quelques fois.
     */
    private val retry = Runnable { load() }
    private var failures = 0

    private val observer = object : ContentObserver(Bg.main) {
        override fun onChange(selfChange: Boolean) = onChange(selfChange, null)
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            Bg.main.removeCallbacks(reload)
            Bg.main.postDelayed(reload, 400)
        }
    }

    fun start(l: Listener) {
        listener = l
        // Une relecture faite pendant que l'accueil était caché n'a prévenu personne : la suivante
        // prévient toujours, même vide (favoris retirés ou NixTV désinstallé entre-temps).
        notifyNext = true
        if (!observing) {
            observing = try {
                ctx.contentResolver.registerContentObserver(NixTvContract.BASE, true, observer); true
            } catch (e: Exception) { false }
        }
        load()
    }

    fun stop() {
        listener = null
        Bg.main.removeCallbacks(reload)
        Bg.main.removeCallbacks(retry)
        failures = 0
        if (observing) try { ctx.contentResolver.unregisterContentObserver(observer) } catch (_: Exception) {}
        observing = false
    }

    /** Relit le fournisseur hors du fil principal, puis prévient sur le fil principal. */
    fun load() {
        val t = ++token
        Bg.nix.execute {
            val snap = read(ctx.contentResolver)
            Bg.main.post {
                if (t != token) return@post
                val changed = snap != snapshot
                snapshot = snap
                nextEnd = snap.nextEndAfter(NixClock.now())
                Bg.main.removeCallbacks(retry)
                if (snap.connected || listener == null || !NixTvLauncher.isInstalled(ctx)) failures = 0
                else if (failures < RETRY_DELAYS_MS.size) Bg.main.postDelayed(retry, RETRY_DELAYS_MS[failures++])
                val l = listener ?: return@post
                if (changed || notifyNext) { notifyNext = false; l.onNixTv(snap) }
            }
        }
    }

    /**
     * Appelé chaque minute par l'accueil : un programme ou un match affiché vient de finir, NixTV
     * est relu. NixTV, gelé en arrière-plan par Android, ne peut pas toujours prévenir lui-même.
     */
    fun reloadIfEnded(nowMs: Long) {
        if (listener == null || nowMs < nextEnd) return
        nextEnd = Long.MAX_VALUE
        load()
    }

    companion object {
        private const val TAG = "NixTvSource"
        /** Pas plus de cartes par rangée : l'accueil reste léger sur une Fire TV Stick Lite. */
        const val MAX_PER_ROW = 20
        /** Relectures après un échec : au-delà, NixTV est relu au retour sur l'accueil. */
        private val RETRY_DELAYS_MS = longArrayOf(10_000, 30_000, 60_000, 120_000)

        /** Lecture synchrone des rangées (appelée hors du fil principal). */
        fun read(cr: ContentResolver): NixSnapshot {
            val version = try {
                cr.query(NixTvContract.uri(NixTvContract.PATH_INFO), null, null, null, null)?.use { c ->
                    val i = c.getColumnIndex(NixTvContract.COL_VERSION)
                    if (c.moveToFirst() && i >= 0) c.getInt(i) else NixTvContract.VERSION
                }
            } catch (e: Exception) { null }
            // Pas de fournisseur (NixTV absent ou trop ancien) : on n'essaie pas plus loin.
            if (version == null && !hasProvider(cr)) return NixSnapshot.EMPTY
            return NixSnapshot(
                channels = query(cr, NixTvContract.PATH_CHANNELS, NixTvContract.KIND_CHANNEL),
                resume = query(cr, NixTvContract.PATH_RESUME, NixTvContract.KIND_MOVIE),
                live = query(cr, NixTvContract.PATH_LIVE, NixTvContract.KIND_MATCH),
                // Version 3 seulement : un NixTV plus ancien ne connaît pas cette rangée.
                recent = if ((version ?: NixTvContract.VERSION) >= 3) query(cr, NixTvContract.PATH_RECENT, NixTvContract.KIND_CHANNEL)
                    else emptyList(),
                connected = true,
            )
        }

        @Suppress("DEPRECATION") // close() n'existe qu'à partir d'Android 7 ; release() partout.
        private fun hasProvider(cr: ContentResolver): Boolean = try {
            cr.acquireUnstableContentProviderClient(NixTvContract.AUTHORITY)?.let { it.release(); true } ?: false
        } catch (_: Exception) { false }

        private fun query(cr: ContentResolver, path: String, defaultKind: String): List<NixItem> = try {
            cr.query(NixTvContract.uri(path), null, null, null, null)?.use { parse(it, defaultKind) } ?: emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "lecture de $path impossible: ${e.javaClass.simpleName}")
            emptyList()
        }

        /** Transforme un curseur en éléments ; les lignes sans titre ou sans cible sont ignorées. */
        fun parse(c: Cursor, defaultKind: String): List<NixItem> {
            fun idx(n: String) = c.getColumnIndex(n)
            val iId = idx(NixTvContract.COL_ID); val iKind = idx(NixTvContract.COL_KIND)
            val iTitle = idx(NixTvContract.COL_TITLE); val iSub = idx(NixTvContract.COL_SUBTITLE)
            val iDesc = idx(NixTvContract.COL_DESCRIPTION); val iNext = idx(NixTvContract.COL_NEXT)
            val iImg = idx(NixTvContract.COL_IMAGE); val iBack = idx(NixTvContract.COL_BACKDROP)
            val iStart = idx(NixTvContract.COL_START); val iEnd = idx(NixTvContract.COL_END)
            val iPos = idx(NixTvContract.COL_POSITION); val iDur = idx(NixTvContract.COL_DURATION)
            val iTarget = idx(NixTvContract.COL_TARGET)
            val iPreview = idx(NixTvContract.COL_PREVIEW)
            if (iTitle < 0 || iTarget < 0) return emptyList()
            fun str(i: Int) = if (i >= 0 && !c.isNull(i)) c.getString(i).orEmpty().trim() else ""
            fun num(i: Int) = if (i >= 0 && !c.isNull(i)) try { c.getLong(i) } catch (_: Exception) { 0L } else 0L
            val out = ArrayList<NixItem>()
            var row = 0L
            while (c.moveToNext() && out.size < MAX_PER_ROW) {
                row++
                val title = str(iTitle); val target = str(iTarget)
                if (title.isEmpty() || target.isEmpty()) continue
                out += NixItem(
                    id = if (iId >= 0) num(iId) else row,
                    kind = str(iKind).ifEmpty { defaultKind },
                    title = title, subtitle = str(iSub), description = str(iDesc), next = str(iNext),
                    image = safeImage(str(iImg)), backdrop = safeImage(str(iBack)),
                    startMs = num(iStart), endMs = num(iEnd), positionMs = num(iPos), durationMs = num(iDur),
                    target = target, preview = safePreview(str(iPreview)),
                )
            }
            return out
        }

        /**
         * Aperçu vidéo accepté seulement s'il est servi par NixTV sur la télé elle-même
         * (`http://127.0.0.1:port/…` ou `http://localhost:port/…`), sans `user:mdp@`.
         */
        fun safePreview(s: String): String {
            if (s.isEmpty()) return ""
            val u = try { Uri.parse(s) } catch (_: Exception) { return "" }
            if (u.scheme != "http" || u.userInfo != null || u.port <= 0) return ""
            return if (u.host == "127.0.0.1" || u.host == "localhost") s else ""
        }

        /**
         * Images acceptées : fichiers servis par NixTV (`content://tv.nextv.app.launcher/…`) ou
         * adresses https sans identifiant (`user:mdp@` ou paramètres username/password refusés).
         */
        fun safeImage(s: String): String {
            if (s.isEmpty()) return ""
            if (s.startsWith("content://${NixTvContract.AUTHORITY}/")) return s
            if (!s.startsWith("https://")) return ""
            val u = try { Uri.parse(s) } catch (_: Exception) { return "" }
            if (u.userInfo != null) return ""
            val q = (u.encodedQuery ?: "").lowercase()
            if (listOf("username=", "password=", "pass=", "token=").any { it in q }) return ""
            return s
        }
    }
}
