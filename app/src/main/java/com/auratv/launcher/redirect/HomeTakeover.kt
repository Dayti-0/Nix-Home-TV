package com.auratv.launcher.redirect

/**
 * Fait de NixTV Home l'écran d'accueil par le débogage de la télé ([shell] : une commande adb), comme
 * `tools/tv-cleanup --replace-home` depuis un ordinateur, sans ordinateur :
 *  1. `cmd package set-home-activity` (Android choisit NixTV Home pour la touche Accueil) ;
 *  2. si l'accueil de la télé passe encore devant (filtre prioritaire des lanceurs de Google), il est mis en pause
 *     (`pm disable-user`, jamais désinstallé), puis le suivant s'il en vient un autre, au plus [MAX_PAUSED] ;
 *  3. si NixTV Home n'est toujours pas l'accueil, tout ce qui a été mis en pause est rallumé : rien ne change.
 *
 * [currentHome] : appli qu'Android ouvre maintenant pour la touche Accueil (« android » : son choix d'appli).
 * [canPause] : un accueil qu'on peut mettre en pause (lanceur connu, ou filtre Accueil de priorité élevée).
 * Logique pure, testée sans télé.
 */
class HomeTakeover(
    private val ourPackage: String,
    private val ourActivity: String,
    private val shell: (String) -> Shell,
    private val currentHome: () -> String?,
    private val canPause: (String) -> Boolean,
) {
    /** Sortie d'une commande et son succès. */
    data class Shell(val output: String, val ok: Boolean)

    sealed interface Outcome {
        /** NixTV Home est l'accueil ; [paused] : accueils mis en pause pour cela (à rallumer pour revenir en arrière). */
        data class Done(val paused: List<String>) : Outcome

        /** La télé n'a pas laissé faire : rien n'a été changé. [home] : l'accueil qui reste. */
        data class Refused(val home: String?, val detail: String) : Outcome
    }

    fun run(): Outcome {
        if (currentHome() == ourPackage) return Outcome.Done(emptyList())
        setHome()
        if (currentHome() == ourPackage) return Outcome.Done(emptyList())
        val paused = ArrayList<String>()
        var detail = ""
        for (round in 0 until MAX_PAUSED) {
            val winner = currentHome()
            if (winner == null || winner == ourPackage || winner in NEVER_PAUSE || !canPause(winner)) {
                detail = "accueil ${winner ?: "inconnu"} gardé"
                break
            }
            val result = shell("pm disable-user --user 0 $winner")
            if (!result.output.contains("disabled-user")) {
                detail = "pause de $winner refusée : ${result.output.take(160)}"
                break
            }
            paused += winner
            setHome()
            if (currentHome() == ourPackage) return Outcome.Done(paused)
        }
        // Rien n'a suffi : la télé reprend son accueil.
        restore(paused)
        return Outcome.Refused(currentHome(), detail.ifEmpty { "accueil ${currentHome()} toujours devant" })
    }

    /** Rallume les accueils mis en pause ; rend ceux qui n'ont pas pu l'être. */
    fun restore(packages: List<String>): List<String> = packages.filterNot { pkg ->
        shell("pm enable $pkg").output.let { it.contains("new state: enabled") || it.contains("new state: default") }
    }

    private fun setHome() {
        if (!shell("cmd package set-home-activity $ourActivity").ok) shell("pm set-home-activity $ourActivity")
    }

    companion object {
        const val MAX_PAUSED = 4

        /** Jamais mis en pause : réglages, choix d'Android, magasin d'applis, services de Google, accueil Amazon. */
        val NEVER_PAUSE = setOf(
            "android", "com.android.settings", "com.android.tv.settings", "com.google.android.tv.settings",
            "com.android.systemui", "com.android.vending", "com.google.android.gms", "com.google.android.gsf",
            "com.amazon.tv.launcher", "com.amazon.firelauncher",
        )

        /**
         * Accueils de Google connus : Android TV (Mi Box S), son ancien accueil, Google TV et son assistant d'installation
         * (qui devient l'accueil quand celui de Google TV est en pause).
         */
        val KNOWN_TV_HOMES = setOf(
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tungsten.setupwraith",
        )
    }
}
