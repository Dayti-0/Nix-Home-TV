package com.auratv.launcher.ui

import android.os.Build
import android.util.Log
import com.auratv.launcher.adb.AdbClient
import com.auratv.launcher.adb.AdbKey
import com.auratv.launcher.redirect.DefaultHome
import com.auratv.launcher.redirect.DefaultHomePolicy
import com.auratv.launcher.redirect.HomeTakeover
import com.auratv.launcher.util.Bg
import java.io.File

/**
 * « Faire de NixTV Home l’écran d’accueil » sans ordinateur : NixTV Home se connecte au « Débogage USB » de sa
 * propre télé ([AdbClient]) et fait ce qu’`adb` ferait ([HomeTakeover]). Aussi « Remettre l’accueil de la télé ».
 *
 * Écrans : explication ([explain], étapes selon ce qui est déjà activé) → attente de la télé ([run], « Annuler »
 * coupe la connexion) → résultat. Le travail se fait sur son propre fil : jamais sur le fil principal.
 */
internal class HomeTakeoverFlow(private val a: MainActivity) {
    /** Connexion en cours (une à la fois). */
    @Volatile private var client: AdbClient? = null
    /** « Annuler » (ou Retour) pendant l’attente : plus de nouvel essai. */
    @Volatile private var cancelled = false

    /**
     * L’explication a envoyé vers les réglages de la télé : au retour sur l’accueil, elle revient d’elle-même, mise à jour
     * (étapes faites). Gardé dans les préférences : l’accueil peut être recréé entre-temps.
     */
    var waitingForSettings: Boolean
        get() = a.prefs.sp.getBoolean("home_takeover_waiting", false)
        set(v) { a.prefs.sp.edit().putBoolean("home_takeover_waiting", v).apply() }

    /** Explique la démarche et propose « Continuer ». [onDismissed] : la fenêtre se ferme (choix ou Retour). */
    fun explain(onDismissed: () -> Unit = {}) {
        val debugging = DefaultHome.debuggingEnabled(a)
        val p = DefaultHomePolicy.prompt(DefaultHomePolicy.Route.ADB, debugging, DefaultHome.developerOptionsEnabled(a))
        val choices = ArrayList<Pair<String, () -> Unit>>()
        choices += "Continuer" to { run() }
        if (!debugging) choices += "Ouvrir les réglages de la télé" to { openDebuggingSettings() }
        choices += "Plus tard" to {}
        a.openOverlay(ConfirmOverlay(a, p.heading, p.message, choices, onDismissed))
    }

    /** « Remettre l’accueil de la télé » : rallume ce que NixTV Home a mis en pause. */
    fun explainRestore() {
        val debugging = DefaultHome.debuggingEnabled(a)
        val message = "La touche Accueil ouvrira de nouveau l’accueil de la télé, rallumé par le « Débogage USB ».\n\n" +
            (if (debugging) DefaultHomePolicy.AUTHORIZE
            else DefaultHomePolicy.debuggingSteps(DefaultHome.developerOptionsEnabled(a)) + "• Revenez ici et choisissez « Continuer ».")
        val choices = ArrayList<Pair<String, () -> Unit>>()
        choices += "Continuer" to { run(restore = true) }
        if (!debugging) choices += "Ouvrir les réglages de la télé" to { a.openSystemSettings(DefaultHome.debuggingSettingsAction(a)) }
        choices += "Annuler" to {}
        a.openOverlay(ConfirmOverlay(a, "Remettre l’accueil de la télé", message, choices))
    }

    fun onWindowFocused(): Boolean {
        if (!waitingForSettings) return false
        waitingForSettings = false
        Bg.main.postDelayed({ if (!a.isFinishing && !a.isDestroyed && a.topOverlay == null) explain() }, 800)
        return true
    }

    private fun openDebuggingSettings() {
        waitingForSettings = true
        a.openSystemSettings(DefaultHome.debuggingSettingsAction(a))
    }

    /** Résultat d’une tentative, à afficher sur le fil principal. */
    private sealed interface Result {
        data class Done(val paused: List<String>) : Result
        data class Restored(val left: List<String>) : Result
        data class Refused(val detail: String) : Result
        /** [detail] : où ça s’est arrêté, montré à l’écran (une photo suffit pour comprendre). */
        data class Failed(val reason: AdbClient.Reason, val detail: String = "", val beforeAnswer: Boolean = false) : Result
        object Cancelled : Result
    }

    private fun run(restore: Boolean = false) {
        if (client != null) return
        cancelled = false
        var finished = false
        val waiting = ConfirmOverlay(
            a,
            if (restore) "Remettre l’accueil de la télé" else "Connexion au débogage de la télé",
            "Un instant…\n\nSi la télé demande « Autoriser le débogage USB ? », cochez « Toujours autoriser », " +
                "puis choisissez OK.",
            listOf("Annuler" to {}),
            onDismissed = { if (!finished) { finished = true; cancelled = true; client?.close() } },
        )
        a.openOverlay(waiting)
        val keyFile = File(a.noBackupFilesDir, "adb/nixtvhome.key")
        val app = a.applicationContext
        Thread({
            val result = attempt(app, keyFile, restore)
            Bg.main.post {
                client = null
                val cancelled = finished
                finished = true
                if (a.isDestroyed) return@post
                a.closeOverlay(waiting, animate = false)
                if (!cancelled) show(result, restore)
            }
        }, "nixtv-adb").start()
    }

    /**
     * Connexion coupée avant toute réponse de la télé (débogage qui redémarre juste après avoir été activé) : jusqu’à
     * [TRIES] essais, à [RETRY_MS] d’intervalle.
     */
    private fun attempt(app: android.content.Context, keyFile: File, restore: Boolean): Result {
        var tries = 0
        while (true) {
            val result = attemptOnce(app, keyFile, restore)
            if (cancelled) return Result.Cancelled
            if (result !is Result.Failed || !result.beforeAnswer || ++tries >= TRIES) return result
            Log.i(TAG, "adb: nouvel essai (${result.detail})")
            try { Thread.sleep(RETRY_MS) } catch (_: InterruptedException) { return result }
            if (cancelled) return Result.Cancelled
        }
    }

    private fun attemptOnce(app: android.content.Context, keyFile: File, restore: Boolean): Result {
        val c = try {
            AdbClient(AdbKey.loadOrCreate(keyFile), port = adbPort).also { client = it }
        } catch (e: Exception) {
            Log.w(TAG, "adb key", e)
            return Result.Failed(AdbClient.Reason.BROKEN, "clé de NixTV Home : ${e.javaClass.simpleName} ${e.message.orEmpty()}")
        }
        return try {
            c.connect()
            val takeover = DefaultHome.takeover(app) { cmd ->
                val r = c.shell(cmd)
                Log.i(TAG, "adb: $cmd → ${r.exitCode} ${r.output.take(200)}")
                noteAtOnce(cmd, r.output)
                HomeTakeover.Shell(r.output, r.ok && !r.output.startsWith("Error"))
            }
            if (restore) {
                val left = takeover.restore(DefaultHome.pausedHomes(app, a.prefs.pausedHomes))
                a.prefs.pausedHomes = left
                Result.Restored(left)
            } else when (val outcome = takeover.run()) {
                is HomeTakeover.Outcome.Done -> {
                    a.prefs.pausedHomes = a.prefs.pausedHomes + outcome.paused
                    Result.Done(outcome.paused)
                }
                is HomeTakeover.Outcome.Refused -> Result.Refused(outcome.detail)
            }
        } catch (e: AdbClient.Failure) {
            Log.w(TAG, "adb: ${e.reason} ${e.message}", e)
            if (cancelled) Result.Cancelled else Result.Failed(e.reason, e.message.orEmpty(), e.beforeAnswer)
        } catch (e: Exception) {
            Log.w(TAG, "adb", e)
            if (cancelled) Result.Cancelled
            else Result.Failed(AdbClient.Reason.BROKEN, "${e.javaClass.simpleName} ${e.message.orEmpty()}".trim())
        } finally {
            c.close()
        }
    }

    /**
     * Un accueil mis en pause ou rallumé est noté tout de suite : si la connexion est coupée juste après, « Remettre
     * l’accueil de la télé » sait encore quoi rallumer.
     */
    private fun noteAtOnce(cmd: String, output: String) {
        val pkg = cmd.substringAfterLast(' ')
        when {
            cmd.startsWith("pm disable-user") && output.contains("disabled-user") -> a.prefs.pausedHomes = a.prefs.pausedHomes + pkg
            cmd.startsWith("pm enable") && (output.contains("new state: enabled") || output.contains("new state: default")) ->
                a.prefs.pausedHomes = a.prefs.pausedHomes - pkg
        }
    }

    private fun show(result: Result, restore: Boolean) {
        (a.topOverlay as? SettingsPanel)?.reload()
        val retry: Pair<String, () -> Unit> = "Réessayer" to { run(restore) }
        val settings: Pair<String, () -> Unit> = "Ouvrir les réglages de la télé" to {
            if (!restore) waitingForSettings = true
            a.openSystemSettings(DefaultHome.debuggingSettingsAction(a))
        }
        when (result) {
            is Result.Done -> {
                a.toast("NixTV Home est maintenant votre écran d’accueil")
                a.openOverlay(ConfirmOverlay(a, "C’est fait",
                    "La touche Accueil ouvre maintenant NixTV Home." +
                        (if (result.paused.isEmpty()) "" else "\n\nL’accueil de Google est en pause, pas supprimé : Paramètres → Système → " +
                            "« Remettre l’accueil de la télé » le rallume.") +
                        "\n\nVous pouvez couper le « Débogage USB » dans les options pour les développeurs. Il ne faudra le " +
                        "rallumer que pour remettre l’accueil de la télé.",
                    listOf("OK" to {})))
            }
            is Result.Restored -> a.openOverlay(ConfirmOverlay(a,
                if (result.left.isEmpty()) "L’accueil de la télé est rallumé" else "L’accueil de la télé n’a pas pu être rallumé",
                if (result.left.isEmpty()) "La touche Accueil ouvre de nouveau l’accueil de la télé. NixTV Home reste dans vos applis."
                else "La télé a refusé de rallumer : ${result.left.joinToString()}.",
                if (result.left.isEmpty()) listOf("OK" to {}) else listOf(retry, "Fermer" to {})))
            is Result.Refused -> a.openOverlay(ConfirmOverlay(a, "La télé n’a pas laissé faire",
                "Rien n’a été changé : la télé garde son accueil.\n${DefaultHomePolicy.COMPUTER_STEPS}",
                listOf("OK" to {})))
            is Result.Failed -> when (result.reason) {
                AdbClient.Reason.NOT_ENABLED -> a.openOverlay(ConfirmOverlay(a, "Le débogage USB n’est pas actif",
                    (if (DefaultHome.debuggingEnabled(a))
                        "Le débogage USB est activé, mais la télé n’accepte pas encore la connexion. S’il y a aussi « Débogage " +
                            "réseau », « ADB sur le réseau » ou « Débogage sans fil » dans les options pour les " +
                            "développeurs, activez-le, puis réessayez. Sinon, éteignez et rallumez le débogage USB."
                    else "Il faut d’abord l’activer :\n" + DefaultHomePolicy.debuggingSteps(DefaultHome.developerOptionsEnabled(a)) +
                        "• Revenez ici et réessayez."),
                    listOf(retry, settings, "Fermer" to {})))
                AdbClient.Reason.NOT_AUTHORIZED -> a.openOverlay(ConfirmOverlay(a, "La télé n’a pas autorisé NixTV Home",
                    "Réessayez, puis choisissez OK quand la télé demande « Autoriser le débogage USB ? » (cochez " +
                        "« Toujours autoriser »)." + details(result.detail),
                    listOf(retry, "Fermer" to {})))
                AdbClient.Reason.TLS_REQUIRED -> a.openOverlay(ConfirmOverlay(a, "Débogage sans fil",
                    "Cette télé n’accepte que le débogage sans fil avec association, que NixTV Home ne sait pas faire.\n" +
                        DefaultHomePolicy.COMPUTER_STEPS,
                    listOf("OK" to {})))
                AdbClient.Reason.BROKEN -> a.openOverlay(ConfirmOverlay(a, "La connexion a été coupée",
                    "Réessayez dans un instant. Si ça recommence, envoyez une photo de cet écran." + details(result.detail),
                    listOf(retry, "Fermer" to {})))
            }
            Result.Cancelled -> Unit
        }
    }

    /** Ce qui s’est passé, et l’appareil : pour qu’une photo de l’écran suffise. Rien n’est envoyé nulle part. */
    private fun details(detail: String): String =
        "\n\nDétail : " + detail.ifBlank { "aucun" } + "\n" + "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"

    companion object {
        private const val TAG = "Aura"
        private const val TRIES = 3
        private const val RETRY_MS = 2_000L

        /** Port du débogage de la télé (essais : une fausse télé sur un autre port). */
        @Volatile internal var adbPort = 5555
    }
}
