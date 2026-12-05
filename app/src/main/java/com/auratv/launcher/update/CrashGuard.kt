package com.auratv.launcher.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.auratv.launcher.BuildConfig
import java.io.File

/**
 * Filet de sécurité des mises à jour automatiques. Un plantage de NixTV Home est noté sur la télé
 * (heure, version, cause : Paramètres → À propos) et lance une recherche de mise à jour hors de
 * l'accueil ([RescueUpdateJob]) : une version qui planterait au démarrage de l'accueil ne pourrait
 * sinon jamais chercher celle qui la corrige. Rien ne quitte la télé.
 */
object CrashGuard {
    private const val CRASH_FILE = "dernier_plantage.txt"
    private const val RESCUE_FILE = "secours_recherche.txt"
    const val JOB_ID = 0x4e6978
    /** Une recherche de secours par demi-heure au plus : GitHub limite les requêtes sans compte. */
    const val RESCUE_EVERY_MS = 30 * 60_000L

    class Crash(val at: Long, val version: String, val cause: String)

    /** Le gestionnaire de plantages, posé une seule fois par processus (pas d'empilement). */
    private class Guard(val app: Context, val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            try { record(app, e) } catch (_: Throwable) {}
            try { scheduleRescue(app) } catch (_: Throwable) {}
            // Puis ce qu'Android fait d'habitude : message éventuel et fin du processus.
            if (previous != null) previous.uncaughtException(t, e)
            else { android.os.Process.killProcess(android.os.Process.myPid()); System.exit(10) }
        }
    }

    fun install(ctx: Context) {
        val current = Thread.getDefaultUncaughtExceptionHandler()
        val previous = (current as? Guard)?.previous ?: current
        Thread.setDefaultUncaughtExceptionHandler(Guard(ctx.applicationContext, previous))
    }

    fun record(ctx: Context, e: Throwable, now: Long = System.currentTimeMillis(), version: String = BuildConfig.VERSION_NAME) {
        File(ctx.filesDir, CRASH_FILE).writeText("$now\n$version\n${cause(e)}")
    }

    /** Le dernier plantage noté sur cette télé, ou null. */
    fun last(ctx: Context): Crash? = try {
        val lines = File(ctx.filesDir, CRASH_FILE).readLines()
        Crash(lines[0].trim().toLong(), lines[1].trim(), lines.getOrElse(2) { "" }.trim())
    } catch (_: Exception) { null }

    /** Le dernier plantage s'il vient de la version installée : une fois la version corrigée arrivée, il n'inquiète plus. */
    fun lastOfThisVersion(ctx: Context): Crash? = last(ctx)?.takeIf { it.version == BuildConfig.VERSION_NAME }

    /**
     * « NullPointerException · ui.MainActivity.onCreate:195 » : l'erreur d'origine et le premier
     * endroit de NixTV Home où elle est passée (noms raccourcis par R8 dans les versions publiées :
     * la table de correspondance de la même version, reconstruite à l'identique, les retrouve).
     */
    fun cause(e: Throwable): String {
        var root = e
        var depth = 0
        while (depth++ < 16) root = root.cause?.takeIf { it !== root } ?: break
        val frame = (root.stackTrace.asSequence() + e.stackTrace.asSequence()).firstOrNull { f -> SYSTEM.none { f.className.startsWith(it) } }
        val where = frame?.let { "${it.className.removePrefix("com.auratv.launcher.")}.${it.methodName}:${it.lineNumber}" }
        return listOfNotNull(root.javaClass.simpleName.ifEmpty { root.javaClass.name }, where).joinToString(" · ")
    }

    private val SYSTEM = listOf("java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.", "com.android.",
        "dalvik.", "libcore.", "sun.", "jdk.", "org.json.", "org.robolectric.", "org.junit.")

    fun scheduleRescue(ctx: Context) {
        val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        // Plantages en série : une recherche qui attend le réseau ou télécharge déjà n'est pas
        // relancée (Android arrêterait celle en cours).
        if (js.allPendingJobs.any { it.id == JOB_ID }) return
        js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, RescueUpdateJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .build())
    }

    /** Vrai (et noté) si aucune recherche de secours n'a eu lieu depuis [RESCUE_EVERY_MS]. */
    fun takeRescueTurn(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        val f = File(ctx.filesDir, RESCUE_FILE)
        val last = try { f.readText().trim().toLong() } catch (_: Exception) { 0L }
        if (now - last in 0 until RESCUE_EVERY_MS) return false
        try { f.writeText("$now") } catch (_: Exception) {}
        return true
    }
}

/**
 * Recherche de mise à jour après un plantage, dans le petit processus « :redirect » : elle aboutit
 * même si l'accueil plante à chaque ouverture.
 */
class RescueUpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        Thread({
            try { if (CrashGuard.takeRescueTurn(app)) AutoUpdate.rescue(app) } catch (_: Throwable) {}
            jobFinished(params, false)
        }, "nixtv-secours").start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}
