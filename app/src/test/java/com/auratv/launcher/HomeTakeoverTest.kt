package com.auratv.launcher

import com.auratv.launcher.redirect.HomeTakeover
import com.auratv.launcher.redirect.HomeTakeover.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Remplacement de l'accueil par le débogage USB, sur une fausse télé : pause des accueils de Google, retour en arrière. */
class HomeTakeoverTest {
    private val us = "tv.nixtv.launcher"
    private val activity = "$us/com.auratv.launcher.ui.MainActivity"

    /** Fausse télé : accueils dans l'ordre de priorité, en pause ou non ; [chosen] : accueil choisi par set-home-activity. */
    private inner class Tv(val homes: List<String>, val refusePause: Boolean = false, val chooserFirst: Boolean = false) {
        val paused = linkedSetOf<String>()
        var chosen: String? = null
        val log = ArrayList<String>()
        /** Les accueils de Google passent devant le choix d'Android (filtre de priorité 2). */
        fun home(): String? = homes.firstOrNull { it !in paused } ?: chosen ?: if (chooserFirst) "android" else null
        fun shell(cmd: String): HomeTakeover.Shell {
            log += cmd
            return when {
                cmd == "cmd package set-home-activity $activity" -> { chosen = us; HomeTakeover.Shell("Success", true) }
                cmd.startsWith("pm disable-user --user 0 ") -> {
                    val pkg = cmd.removePrefix("pm disable-user --user 0 ")
                    if (refusePause) HomeTakeover.Shell("Error: java.lang.SecurityException", false)
                    else { paused += pkg; HomeTakeover.Shell("Package $pkg new state: disabled-user", true) }
                }
                cmd.startsWith("pm enable ") -> {
                    val pkg = cmd.removePrefix("pm enable ")
                    paused -= pkg
                    HomeTakeover.Shell("Package $pkg new state: enabled", true)
                }
                else -> HomeTakeover.Shell("Error: inconnu", false)
            }
        }
        fun takeover(canPause: (String) -> Boolean = { it in HomeTakeover.KNOWN_TV_HOMES }) =
            HomeTakeover(us, activity, ::shell, ::home, canPause)
    }

    @Test fun aTvWithoutPriorityLauncherOnlyNeedsTheChoice() {
        val tv = Tv(homes = emptyList())
        assertEquals(Outcome.Done(emptyList()), tv.takeover().run())
        assertEquals(listOf("cmd package set-home-activity $activity"), tv.log)
    }

    @Test fun miBoxAndroidTvHomeIsPausedNotRemoved() {
        val tv = Tv(homes = listOf("com.google.android.tvlauncher"))
        assertEquals(Outcome.Done(listOf("com.google.android.tvlauncher")), tv.takeover().run())
        assertEquals(us, tv.home())
        assertTrue(tv.log.none { it.contains("uninstall") })
    }

    @Test fun googleTvAndItsSetupScreenArePausedInTurn() {
        val tv = Tv(homes = listOf("com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith"))
        val outcome = tv.takeover().run()
        assertEquals(Outcome.Done(listOf("com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith")), outcome)
        assertEquals(us, tv.home())
    }

    @Test fun anUnknownHomeIsNeverPausedAndNothingChanges() {
        // Accueil du fabricant inconnu qui passe devant : on ne touche à rien, ce qui a été mis en pause est rallumé.
        val tv = Tv(homes = listOf("com.google.android.tvlauncher", "com.fabricant.accueil"))
        val outcome = tv.takeover().run()
        assertTrue(outcome is Outcome.Refused)
        assertTrue(tv.paused.isEmpty())
        assertEquals("com.google.android.tvlauncher", tv.home())
        assertTrue(tv.log.contains("pm enable com.google.android.tvlauncher"))
    }

    @Test fun settingsAndTheStoreAreNeverPausedEvenIfAsked() {
        val tv = Tv(homes = listOf("com.android.tv.settings"))
        assertTrue(tv.takeover(canPause = { true }).run() is Outcome.Refused)
        assertTrue(tv.log.none { it.startsWith("pm disable-user") })
    }

    @Test fun aRefusedPauseChangesNothing() {
        val tv = Tv(homes = listOf("com.google.android.tvlauncher"), refusePause = true)
        val outcome = tv.takeover().run() as Outcome.Refused
        assertTrue(outcome.detail, outcome.detail.contains("refusée"))
        assertEquals("com.google.android.tvlauncher", tv.home())
    }

    @Test fun restoreTurnsThePausedHomesBackOn() {
        val tv = Tv(homes = listOf("com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith"))
        val done = tv.takeover().run() as Outcome.Done
        assertEquals(emptyList<String>(), tv.takeover().restore(done.paused))
        assertEquals("com.google.android.apps.tv.launcherx", tv.home())
        assertTrue(tv.paused.isEmpty())
    }

    @Test fun alreadyHomeDoesNothing() {
        val tv = Tv(homes = emptyList()).apply { chosen = us }
        assertEquals(Outcome.Done(emptyList()), tv.takeover().run())
        assertTrue(tv.log.isEmpty())
    }
}
