package com.auratv.launcher.redirect

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

/**
 * "Faire de NixTV Home l’écran d’accueil". Android never lets an app make itself the default Home app, so Aura
 * asks the viewer, using the most each TV allows. [DefaultHomePolicy] picks the way; this object
 * reads the device and starts it.
 */
object DefaultHome {
    const val ROLE_HOME = "android.app.role.HOME"

    private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    /** The package Android would open for Home right now ("android" means its chooser would show). */
    fun resolvedHomePackage(ctx: Context): String? = try {
        ctx.packageManager.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    } catch (_: Exception) { null }

    /**
     * The Home key really opens NixTV Home. Holding the Home role is not enough: Google's TV launchers
     * declare a priority-2 Home filter that still wins (seen on Android TV 14).
     */
    fun isAuraHome(ctx: Context): Boolean = resolvedHomePackage(ctx) == ctx.packageName

    private fun roleHeld(ctx: Context): Boolean = roleAvailable(ctx) && try {
        roleManager(ctx)?.isRoleHeld(ROLE_HOME) == true
    } catch (_: Exception) { false }

    private fun roleManager(ctx: Context): android.app.role.RoleManager? =
        if (Build.VERSION.SDK_INT >= 29) ctx.getSystemService(android.app.role.RoleManager::class.java) else null

    private fun roleAvailable(ctx: Context): Boolean = Build.VERSION.SDK_INT >= 29 && try {
        roleManager(ctx)?.isRoleAvailable(ROLE_HOME) == true
    } catch (_: Exception) { false }

    private fun resolves(ctx: Context, i: Intent) = try {
        ctx.packageManager.resolveActivity(i, 0) != null
    } catch (_: Exception) { false }

    fun route(ctx: Context): DefaultHomePolicy.Route {
        val resolved = resolvedHomePackage(ctx)
        return DefaultHomePolicy.route(
            auraIsHome = resolved == ctx.packageName,
            fireOs = HomeRedirect.isFireOs(ctx),
            roleAvailable = roleAvailable(ctx),
            roleHeld = roleHeld(ctx),
            homeSettingsAvailable = resolves(ctx, Intent(Settings.ACTION_HOME_SETTINGS)),
            chooserWouldShow = DefaultHomePolicy.isChooser(resolved),
        )
    }

    /**
     * Starts the system step for [route]. Returns false when nothing could be started (the caller
     * then explains the computer setup). ROLE results arrive in onActivityResult with [requestCode].
     */
    fun start(activity: Activity, route: DefaultHomePolicy.Route, requestCode: Int): Boolean = try {
        when (route) {
            DefaultHomePolicy.Route.ROLE -> {
                val i = if (Build.VERSION.SDK_INT >= 29) roleManager(activity)?.createRequestRoleIntent(ROLE_HOME) else null
                if (i != null) { activity.startActivityForResult(i, requestCode); true } else false
            }
            DefaultHomePolicy.Route.HOME_SETTINGS -> { activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)); true }
            DefaultHomePolicy.Route.CHOOSER -> { activity.startActivity(homeIntent()); true }
            else -> false
        }
    } catch (_: Exception) { false }
}

/** Pure decisions for the first-start Home prompt (unit-tested). */
object DefaultHomePolicy {
    enum class Route {
        /** Aura already opens on Home: nothing to ask. */
        ALREADY_HOME,
        /** Android 10+: one system yes/no dialog (RoleManager ROLE_HOME). */
        ROLE,
        /** The system's "Appli d’accueil" settings page, where Aura can be picked. */
        HOME_SETTINGS,
        /** No default yet: pressing Home shows Android's "which app?" chooser. */
        CHOOSER,
        /** Fire OS: no default Home is possible; Aura's own Home button redirect instead. */
        FIRE_TV,
        /**
         * Nothing on the TV itself works, typically because Google's stock TV launcher declares a
         * priority-2 Home filter that always wins. Only adb from a computer can change it.
         */
        COMPUTER,
    }

    /** Android's chooser (ResolverActivity) lives in the "android" package. */
    fun isChooser(resolvedPackage: String?) = resolvedPackage == "android"

    fun route(auraIsHome: Boolean, fireOs: Boolean, roleAvailable: Boolean, roleHeld: Boolean,
              homeSettingsAvailable: Boolean, chooserWouldShow: Boolean): Route = when {
        auraIsHome -> Route.ALREADY_HOME
        fireOs -> Route.FIRE_TV
        // The role is already ours, yet Home opens the TV's own launcher: asking again can't help.
        roleHeld -> Route.COMPUTER
        roleAvailable -> Route.ROLE
        homeSettingsAvailable -> Route.HOME_SETTINGS
        chooserWouldShow -> Route.CHOOSER
        else -> Route.COMPUTER
    }

    /** The first-start prompt shows until answered once, and never when Aura is already Home. */
    fun shouldPromptOnStart(answered: Boolean, route: Route) = !answered && route != Route.ALREADY_HOME

    const val COMPUTER_STEPS = "Depuis un ordinateur sur le même Wi-Fi, lancez\u00A0:\n" +
        "tools/aura-setup <tv-ip>:5555 --set-home\n" +
        "ou\u00A0: tools/tv-cleanup <tv-ip>:5555 --apply --replace-home\n" +
        "(github.com/Dayti-0/glowhome-tv-launcher)"

    class Prompt(val heading: String, val message: String, val goLabel: String?)

    fun prompt(route: Route): Prompt = when (route) {
        Route.ROLE -> Prompt("Faire de NixTV Home l’écran d’accueil",
            "NixTV Home s’ouvrira à chaque appui sur la touche Accueil. À l’écran suivant, choisissez NixTV Home, " +
                "puis Définir par défaut. Vous pourrez revenir en arrière dans les réglages de la télé.", "Faire de NixTV Home mon écran d’accueil")
        Route.HOME_SETTINGS -> Prompt("Faire de NixTV Home l’écran d’accueil",
            "NixTV Home s’ouvrira à chaque appui sur la touche Accueil. À l’écran suivant, choisissez NixTV Home. " +
                "Vous pourrez revenir en arrière au même endroit.", "Choisir NixTV Home")
        Route.CHOOSER -> Prompt("Faire de NixTV Home l’écran d’accueil",
            "NixTV Home s’ouvrira à chaque appui sur la touche Accueil. À l’écran suivant, choisissez NixTV Home, puis Toujours.",
            "Choisir NixTV Home")
        Route.FIRE_TV -> Prompt("Ouvrir NixTV Home avec la touche Accueil",
            "La Fire TV garde toujours l’accueil Amazon et ne laisse aucune appli le remplacer. NixTV Home peut quand même s’afficher " +
                "quand vous appuyez sur Accueil\u00A0: activez Paramètres → Système → Touche Accueil dans NixTV Home. Il faut une étape depuis un ordinateur\u00A0:\n" +
                "tools/aura-setup <tv-ip>:5555 --grant-usage", "Ouvrir les réglages de la touche Accueil")
        Route.COMPUTER -> Prompt("Faire de NixTV Home l’écran d’accueil",
            "Cette télé garde son propre écran d’accueil et ne laisse pas les applis le changer depuis la télé.\n$COMPUTER_STEPS",
            null)
        Route.ALREADY_HOME -> Prompt("NixTV Home est votre écran d’accueil", "NixTV Home s’ouvre déjà quand vous appuyez sur Accueil.", null)
    }
}
