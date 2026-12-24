package com.auratv.launcher.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import com.auratv.launcher.AuraApp
import com.auratv.launcher.BuildConfig
import com.auratv.launcher.settings.Prefs
import com.auratv.launcher.util.Bg
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Mise à jour automatique depuis les versions publiées sur GitHub (NixTVHome-X.Y.Z.apk et son
 * .sha256). Au premier affichage de l'accueil après l'allumage de la télé, puis au plus toutes les
 * 6 h : une version plus récente est téléchargée, vérifiée (SHA-256, même appli, numéro supérieur)
 * puis confiée à l'installateur d'Android. Android 12+ l'installe sans rien demander ; avant,
 * il affiche sa confirmation. Android refuse toute mise à jour signée avec une autre clé.
 */
object AutoUpdate {
    private const val TAG = "NixUpdate"
    // Repository renamed from glowhome-tv-launcher on 2026-12-03: versions up to 1.0.15 still reach
    // it through GitHub's redirect for renamed repositories; this one asks the new name directly.
    private const val LATEST = "https://api.github.com/repos/Dayti-0/Nix-Home-TV/releases/latest"
    private const val EVERY_MS = 6 * 60 * 60_000L
    /** Après un téléchargement coupé, pas de nouvel essai automatique avant ce délai. */
    private const val RETRY_MS = 15 * 60_000L
    private const val MAX_APK = 40L * 1024 * 1024
    internal const val EXTRA_VERSION = "version"
    internal const val EXTRA_RESCUE = "secours"
    /** Téléchargements de l'accueil et de la recherche de secours ([rescue], autre processus) : séparés. */
    private const val DIR = "update"
    private const val RESCUE_DIR = "update-secours"
    private val running = AtomicBoolean(false)

    /** Confirmation demandée par Android : montrée dès que l'accueil est à l'écran. */
    private var pending: Intent? = null
    private var homeShown = false

    /** Heure (depuis l'allumage) du dernier téléchargement coupé, ou null. */
    @Volatile private var cutAt: Long? = null

    /** Fichier reçu en entier mais refusé (empreinte, autre appli…) : le retélécharger tout de suite n'y changerait rien. */
    private class Refused(message: String) : IOException(message)

    class Release(val version: String, val apk: String, val sha256: String)

    /** La version publiée si elle est plus récente que [current] (et n'est pas [skip]), sinon null. */
    fun newer(release: JSONObject, current: String, skip: String = ""): Release? {
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null
        val version = release.optString("tag_name").removePrefix("v")
        if (version == skip || compare(version, current) <= 0) return null
        val assets = release.optJSONArray("assets") ?: return null
        fun url(name: String) = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name") == name }?.optString("browser_download_url")?.takeIf { it.startsWith("https://") }
        return Release(version, url("NixTVHome-$version.apk") ?: return null, url("NixTVHome-$version.apk.sha256") ?: return null)
    }

    /** « 1.0.10 » > « 1.0.9 » : comparaison nombre par nombre (illisible = 0). */
    fun compare(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /**
     * Premier démarrage d'une version plus récente que la dernière lancée sur cette télé : le message
     * qui l'annonce (une seule fois), sinon null. Une première installation ne dit rien.
     */
    fun updateNotice(p: Prefs, current: String = BuildConfig.VERSION_NAME): String? {
        val before = p.sp.getString(KEY_LAST_VERSION, "").orEmpty()
        if (before == current) return null
        p.sp.edit().putString(KEY_LAST_VERSION, current).apply()
        return if (before.isNotEmpty() && compare(current, before) > 0) "NixTV Home a été mis à jour\u00A0: version $current" else null
    }

    /** Dernière version lancée sur cette télé (propre à la télé, hors sauvegardes). */
    const val KEY_LAST_VERSION = "last_version_started"

    /** Empreinte d'un fichier .sha256 (« hex  nom »), ou null. */
    fun parseSha256(text: String): String? =
        text.trim().split(Regex("\\s+")).first().lowercase().takeIf { it.matches(Regex("[0-9a-f]{64}")) }

    /**
     * C'est le moment de chercher : rien depuis l'allumage ([uptimeMs]) ou depuis 6 h, et pas de téléchargement coupé
     * il y a moins de 15 min ([sinceCutMs]). [last] : dernière recherche menée au bout.
     */
    internal fun isDue(now: Long, last: Long, uptimeMs: Long, sinceCutMs: Long? = null): Boolean =
        (sinceCutMs == null || sinceCutMs >= RETRY_MS) && (last < now - uptimeMs || now - last !in 0..EVERY_MS)

    /**
     * Cherche une mise à jour si c'est le moment (premier passage depuis l'allumage, ou 6 h écoulées).
     * Rien n'est noté tant que GitHub n'a pas répondu (hors ligne, on réessaie au retour du réseau) ni tant que la
     * version trouvée n'est pas arrivée entière.
     * [manual] : demandée dans les paramètres, toujours faite et commentée par un message.
     */
    fun checkIfDue(ctx: Context, p: Prefs, manual: Boolean = false) {
        val uptime = SystemClock.elapsedRealtime()
        val due = isDue(System.currentTimeMillis(), p.updateCheckedAt, uptime, cutAt?.let { uptime - it })
        if (!manual && (BuildConfig.DEBUG || !p.autoUpdate || !due)) return
        if (!running.compareAndSet(false, true)) return
        val app = ctx.applicationContext
        fun say(msg: String) { if (manual) Bg.main.post { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() } }
        Bg.net.execute {
            try {
                fun done() { p.updateCheckedAt = System.currentTimeMillis(); cutAt = null }
                val r = newer(JSONObject(get(LATEST)), BuildConfig.VERSION_NAME, if (manual) "" else p.updateSkip)
                if (r == null) {
                    done()
                    for (d in listOf(DIR, RESCUE_DIR)) File(app.cacheDir, d).deleteRecursively()
                    say("NixTV Home est à jour (${BuildConfig.VERSION_NAME})")
                    return@execute
                }
                val apk = try { fetch(app, r, DIR) } catch (e: Refused) { done(); throw e } catch (e: IOException) {
                    cutAt = SystemClock.elapsedRealtime()
                    throw e
                }
                done()
                Bg.main.post { if (manual || homeShown) Toast.makeText(app, "Mise à jour de NixTV Home vers ${r.version}…", Toast.LENGTH_LONG).show() }
                install(app, apk, r.version)
            } catch (e: Exception) {
                Log.w(TAG, "mise à jour impossible : ${e.javaClass.simpleName} ${e.message}")
                say("Mise à jour impossible\u00A0: vérifiez la connexion")
            } finally {
                running.set(false)
            }
        }
    }

    /**
     * Après un plantage ([CrashGuard], dans le processus « :redirect ») : la même recherche, sans
     * attendre l'accueil qui plante peut-être à chaque ouverture. Avant Android 12, la confirmation
     * d'Android est montrée dès que la version est prête ([onStatus]).
     */
    fun rescue(ctx: Context) {
        // Ce processus garde les réglages lus à son lancement : relus du disque, au cas où
        // « Mises à jour automatiques » a été coupé depuis dans l'accueil.
        @Suppress("DEPRECATION") ctx.getSharedPreferences(Prefs.FILE, Context.MODE_MULTI_PROCESS)
        val p = Prefs(ctx)
        if (BuildConfig.DEBUG || !p.autoUpdate) return
        if (!running.compareAndSet(false, true)) return
        try {
            val r = newer(JSONObject(get(LATEST)), BuildConfig.VERSION_NAME, p.updateSkip) ?: return
            Log.i(TAG, "secours après un plantage : version ${r.version}")
            install(ctx, fetch(ctx, r, RESCUE_DIR), r.version, rescue = true)
        } catch (e: Exception) {
            Log.w(TAG, "secours impossible : ${e.javaClass.simpleName} ${e.message}")
        } finally {
            running.set(false)
        }
    }

    /** L'APK de [r] (téléchargé, ou déjà là d'une fois précédente), vérifié. */
    private fun fetch(ctx: Context, r: Release, dirName: String): File {
        val dir = File(ctx.cacheDir, dirName).apply { mkdirs() }
        val apk = File(dir, "NixTVHome-${r.version}.apk")
        dir.listFiles()?.forEach { if (it != apk) it.delete() }
        val expected = parseSha256(get(r.sha256)) ?: throw Refused("empreinte illisible")
        if (!apk.isFile || sha256(apk) != expected) {
            val part = File(dir, apk.name + ".part")
            download(r.apk, part)
            if (sha256(part) != expected) { part.delete(); throw Refused("empreinte différente") }
            if (!part.renameTo(apk)) throw IOException("écriture impossible")
        }
        @Suppress("DEPRECATION")
        val info = ctx.packageManager.getPackageArchiveInfo(apk.path, 0) ?: throw Refused("APK illisible")
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        if (info.packageName != ctx.packageName || code <= BuildConfig.VERSION_CODE) throw Refused("APK inattendu")
        return apk
    }

    private fun install(ctx: Context, apk: File, version: String, rescue: Boolean = false) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(apk.length())
            // Android 12+ : une appli peut se mettre à jour elle-même sans confirmation.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { s ->
                s.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                val receiver = if (rescue) RescueStatusReceiver::class.java else UpdateReceiver::class.java
                val status = Intent(ctx, receiver).putExtra(EXTRA_VERSION, version).putExtra(EXTRA_RESCUE, rescue)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                s.commit(PendingIntent.getBroadcast(ctx, id, status, flags).intentSender)
            }
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw e
        }
    }

    internal fun onStatus(ctx: Context, intent: Intent) {
        val version = intent.getStringExtra(EXTRA_VERSION).orEmpty()
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                pending = intent.getParcelableExtra(Intent.EXTRA_INTENT)
                // Secours après un plantage : l'accueil ne viendra peut-être pas, Android demande tout
                // de suite (Android 9 le permet hors de l'accueil ; Android 12+ installe sans demander).
                if (homeShown || intent.getBooleanExtra(EXTRA_RESCUE, false)) showPending(ctx)
            }
            PackageInstaller.STATUS_SUCCESS -> Log.i(TAG, "NixTV Home $version installé")
            else -> {
                Log.w(TAG, "installation de $version refusée ($status) : ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                // Autre clé de signature ou APK incompatible : inutile de retenter cette version.
                if (status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
                    (ctx.applicationContext as AuraApp).prefs.updateSkip = version
            }
        }
    }

    fun onHomeResumed(ctx: Context) { homeShown = true; showPending(ctx) }
    fun onHomePaused() { homeShown = false }

    private fun showPending(ctx: Context) {
        val i = pending ?: return
        pending = null
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { Log.w(TAG, "confirmation impossible", e) }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000
        setRequestProperty("User-Agent", "NixTV-Home")
    }

    private fun get(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun download(url: String, to: File) {
        val c = open(url)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            c.inputStream.use { input ->
                to.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_APK) throw Refused("APK trop gros")
                        out.write(buf, 0, n)
                    }
                }
            }
        } finally { c.disconnect() }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/** Résultat de l'installation lancée par [AutoUpdate] (non exporté : seul Android l'envoie). */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = AutoUpdate.onStatus(ctx, intent)
}

/**
 * Résultat d'une installation de secours ([AutoUpdate.rescue]), reçu dans le processus « :redirect » :
 * le processus de l'accueil plante peut-être dès son lancement, il ne pourrait pas montrer la
 * confirmation d'Android.
 */
class RescueStatusReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = AutoUpdate.onStatus(ctx, intent)
}
