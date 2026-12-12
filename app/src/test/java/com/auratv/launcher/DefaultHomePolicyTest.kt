package com.auratv.launcher

import com.auratv.launcher.redirect.DefaultHomePolicy
import com.auratv.launcher.redirect.DefaultHomePolicy.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultHomePolicyTest {
    private fun route(home: Boolean = false, fire: Boolean = false, role: Boolean = false, held: Boolean = false,
                      settings: Boolean = false, chooser: Boolean = false, priority: Boolean = false) =
        DefaultHomePolicy.route(home, fire, role, held, settings, chooser, priority)

    @Test fun alreadyHomeWinsOverEverything() {
        assertEquals(Route.ALREADY_HOME, route(home = true, fire = true, role = true, settings = true, chooser = true))
    }

    @Test fun fireTvNeverOffersADefault() {
        assertEquals(Route.FIRE_TV, route(fire = true, role = true, settings = true, chooser = true))
    }

    @Test fun preferenceOrderIsRoleThenSettingsThenChooser() {
        assertEquals(Route.ROLE, route(role = true, settings = true, chooser = true))
        assertEquals(Route.HOME_SETTINGS, route(settings = true, chooser = true))
        assertEquals(Route.CHOOSER, route(chooser = true))
    }

    @Test fun stockAndroidTvWithAPriorityLauncherUsesTheTvsDebugging() {
        // tvlauncher's priority-2 filter (Mi Box S): Home resolves straight to it, no settings page, no role.
        assertEquals(Route.ADB, route())
        // Google's launcher wins whatever the role or a Home settings page say: straight to debugging.
        assertEquals(Route.ADB, route(role = true, settings = true, priority = true))
        assertEquals("Continuer", DefaultHomePolicy.prompt(Route.ADB).goLabel)
        // The computer is only the last resort, after a failure.
        assertNull(DefaultHomePolicy.prompt(Route.COMPUTER).goLabel)
        assertTrue(DefaultHomePolicy.prompt(Route.COMPUTER).message.contains("--set-home"))
        assertTrue(DefaultHomePolicy.prompt(Route.COMPUTER).message.contains("--replace-home"))
    }

    @Test fun theDebuggingStepsFollowWhatIsAlreadyOn() {
        val off = DefaultHomePolicy.prompt(Route.ADB, debugging = false, developer = false).message
        assertTrue(off, off.contains("7 fois") && off.contains("Débogage USB") && off.contains("Toujours autoriser"))
        val unlocked = DefaultHomePolicy.prompt(Route.ADB, debugging = false, developer = true).message
        assertTrue(!unlocked.contains("7 fois") && unlocked.contains("Options pour les développeurs"))
        val on = DefaultHomePolicy.prompt(Route.ADB, debugging = true, developer = true).message
        assertTrue(!on.contains("Options pour les développeurs") && on.contains("est activé"))
        // Toujours dit : l'accueil de Google est mis en pause, pas supprimé, et peut revenir.
        for (m in listOf(off, unlocked, on)) assertTrue(m.contains("Remettre l’accueil de la télé"))
    }

    @Test fun roleAlreadyHeldWhileHomeOpensTheTvLauncherUsesTheTvsDebugging() {
        // Android TV 14: the HOME role is ours, yet the stock launcher's priority-2 filter still wins.
        assertEquals(Route.ADB, route(role = true, held = true, settings = true, chooser = true))
        assertEquals(Route.ALREADY_HOME, route(home = true, role = true, held = true))
    }

    @Test fun chooserIsTheAndroidResolver() {
        assertTrue(DefaultHomePolicy.isChooser("android"))
        assertFalse(DefaultHomePolicy.isChooser("com.google.android.tvlauncher"))
        assertFalse(DefaultHomePolicy.isChooser(null))
    }

    @Test fun promptShowsOnceAndNeverWhenAlreadyHome() {
        assertTrue(DefaultHomePolicy.shouldPromptOnStart(answered = false, route = Route.ROLE))
        assertTrue(DefaultHomePolicy.shouldPromptOnStart(answered = false, route = Route.ADB))
        assertFalse(DefaultHomePolicy.shouldPromptOnStart(answered = true, route = Route.ROLE))
        assertFalse(DefaultHomePolicy.shouldPromptOnStart(answered = false, route = Route.ALREADY_HOME))
    }

    @Test fun theDebuggingWayIsOfferedOnceMoreToTvsThatOnlySawTheComputerSteps() {
        // Mi Box: the prompt was answered when it only showed the computer commands.
        assertTrue(DefaultHomePolicy.shouldPromptOnStart(answered = true, route = Route.ADB, adbOffered = false))
        assertFalse(DefaultHomePolicy.shouldPromptOnStart(answered = true, route = Route.ADB, adbOffered = true))
        assertFalse(DefaultHomePolicy.shouldPromptOnStart(answered = true, route = Route.ROLE, adbOffered = false))
        assertFalse(DefaultHomePolicy.shouldPromptOnStart(answered = true, route = Route.ALREADY_HOME, adbOffered = false))
    }

    @Test fun everyActionableRouteHasAButton() {
        for (r in listOf(Route.ROLE, Route.HOME_SETTINGS, Route.CHOOSER, Route.FIRE_TV, Route.ADB))
            assertTrue(r.name, DefaultHomePolicy.prompt(r).goLabel != null)
    }
}
