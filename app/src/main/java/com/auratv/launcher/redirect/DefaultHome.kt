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

    /**
     * [pkg] est un accueil qui passe devant les autres : un accueil de Google connu, ou une appli dont le filtre Accueil
     * a une priorité élevée (seules les applis du système peuvent s'en servir). Lui seul peut être mis en pause.
     */
    fun isPriorityHome(ctx: Context, pkg: String?): Boolean {
        if (pkg == null || pkg == ctx.packageName || DefaultHomePolicy.isChooser(pkg)) return false
        if (pkg in HomeTakeover.KNOWN_TV_HOMES) return true
        return try {
            ctx.packageManager.queryIntentActivities(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
                .any { it.activityInfo?.packageName == pkg && it.priority > 0 }
        } catch (_: Exception) { false }
    }

    /** « Débogage USB » activé dans les options pour les développeurs (lisible par toutes les applis). */
    fun debuggingEnabled(ctx: Context): Boolean =
        try { Settings.Global.getInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1 } catch (_: Exception) { false }

    /** Options pour les développeurs déjà débloquées (7 appuis sur « Build »). */
    fun developerOptionsEnabled(ctx: Context): Boolean = try {
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    } catch (_: Exception) { false }

    /** Page des réglages où activer le débogage : options pour les développeurs, sinon « À propos », sinon l'accueil des réglages. */
    fun debuggingSettingsAction(ctx: Context): String = when {
        developerOptionsEnabled(ctx) && resolves(ctx, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) ->
            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
        resolves(ctx, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) -> Settings.ACTION_DEVICE_INFO_SETTINGS
        else -> Settings.ACTION_SETTINGS
    }

    /**
     * Accueils de la télé à rallumer : ceux que NixTV Home a notés, et un accueil de Google connu trouvé en pause
     * (pause faite sans avoir pu être notée : connexion coupée juste après, version 1.0.22).
     */
    fun pausedHomes(ctx: Context, noted: List<String>): List<String> {
        // Seulement une pause faite comme NixTV Home la fait (`pm disable-user`) : jamais un accueil désactivé par le
        // fabricant de la télé.
        val found = HomeTakeover.KNOWN_TV_HOMES.filter { pkg ->
            try {
                ctx.packageManager.getApplicationEnabledSetting(pkg) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            } catch (_: Exception) { false }
        }
        return (noted + found).distinct()
    }

    /** Remplacement de l'accueil par le débogage ([shell] : une commande sur la télé). */
    fun takeover(ctx: Context, shell: (String) -> HomeTakeover.Shell) = HomeTakeover(
        ourPackage = ctx.packageName,
        ourActivity = "${ctx.packageName}/${com.auratv.launcher.ui.MainActivity::class.java.name}",
        shell = shell,
        currentHome = { resolvedHomePackage(ctx) },
        canPause = { isPriorityHome(ctx, it) },
    )

    fun route(ctx: Context): DefaultHomePolicy.Route {
        val resolved = resolvedHomePackage(ctx)
        return DefaultHomePolicy.route(
            auraIsHome = resolved == ctx.packageName,
            fireOs = HomeRedirect.isFireOs(ctx),
            roleAvailable = roleAvailable(ctx),
            roleHeld = roleHeld(ctx),
            homeSettingsAvailable = resolves(ctx, Intent(Settings.ACTION_HOME_SETTINGS)),
            chooserWouldShow = DefaultHomePolicy.isChooser(resolved),
            priorityHomeWins = isPriorityHome(ctx, resolved),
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
         * Google's TV launcher declares a priority-2 Home filter that always wins (Mi Box S, Android TV,
         * Google TV): nothing in the TV's settings can change it. NixTV Home does it itself through the
         * TV's USB debugging ([HomeTakeover]), as adb from a computer would.
         */
        ADB,
        /** Even that failed: only adb from a computer is left (shown after an [ADB] failure). */
        COMPUTER,
    }

    /** Android's chooser (ResolverActivity) lives in the "android" package. */
    fun isChooser(resolvedPackage: String?) = resolvedPackage == "android"

    fun route(auraIsHome: Boolean, fireOs: Boolean, roleAvailable: Boolean, roleHeld: Boolean,
              homeSettingsAvailable: Boolean, chooserWouldShow: Boolean, priorityHomeWins: Boolean = false): Route = when {
        auraIsHome -> Route.ALREADY_HOME
        fireOs -> Route.FIRE_TV
        // The role is already ours, yet Home opens the TV's own launcher: asking again can't help.
        roleHeld -> Route.ADB
        // Google's launcher wins whatever the TV's settings say (the role, a Home settings page).
        priorityHomeWins -> Route.ADB
        roleAvailable -> Route.ROLE
        homeSettingsAvailable -> Route.HOME_SETTINGS
        chooserWouldShow -> Route.CHOOSER
        else -> Route.ADB
    }

    /**
     * The first-start prompt shows until answered once, and never when Aura is already Home. The
     * debugging way ([Route.ADB], 1.0.22) is offered once more to TVs that had only seen the computer
     * steps ([adbOffered] false).
     */
    fun shouldPromptOnStart(answered: Boolean, route: Route, adbOffered: Boolean = true) =
        route != Route.ALREADY_HOME && (!answered || (route == Route.ADB && !adbOffered))

    const val COMPUTER_STEPS = "Depuis un ordinateur sur le même Wi-Fi, lancez\u00A0:\n" +
        "tools/aura-setup <tv-ip>:5555 --set-home\n" +
        "ou\u00A0: tools/tv-cleanup <tv-ip>:5555 --apply --replace-home\n" +
        "(github.com/Dayti-0/Nix-Home-TV)"

    class Prompt(val heading: String, val message: String, val goLabel: String?)

    /** Steps to turn on the TV's USB debugging, from where the viewer stands ([developer]: options already unlocked). */
    fun debuggingSteps(developer: Boolean): String =
        (if (developer) "" else "• Réglages de la télé → Préférences de l’appareil (ou Système) → À propos\u00A0: " +
            "appuyez 7 fois sur «\u00A0Build\u00A0», jusqu’à «\u00A0Vous êtes un développeur\u00A0».\n") +
            "• Préférences de l’appareil (ou Système) → Options pour les développeurs\u00A0: activez «\u00A0Débogage USB\u00A0».\n"

    /** What the TV asks when NixTV Home connects for the first time. */
    const val AUTHORIZE = "La télé demande «\u00A0Autoriser le débogage USB\u00A0?\u00A0»\u00A0: cochez «\u00A0Toujours autoriser\u00A0», puis choisissez OK."

    /**
     * [debugging]: USB debugging is already on; [developer]: developer options are unlocked. Only
     * [Route.ADB] uses them.
     */
    fun prompt(route: Route, debugging: Boolean = false, developer: Boolean = false): Prompt = when (route) {
        Route.ADB -> Prompt("Faire de NixTV Home l’écran d’accueil",
            "Cette télé garde l’accueil de Google\u00A0: ses réglages ne laissent aucune appli le remplacer. NixTV Home peut le " +
                "faire lui-même, sans ordinateur, grâce au «\u00A0Débogage USB\u00A0» de la télé.\n\n" +
                (if (debugging) "Le débogage USB est activé\u00A0: choisissez «\u00A0Continuer\u00A0». $AUTHORIZE"
                else debuggingSteps(developer) + "• Revenez ici et choisissez «\u00A0Continuer\u00A0». $AUTHORIZE") +
                "\n\nL’accueil de Google est mis en pause, pas supprimé\u00A0: Paramètres → Système → «\u00A0Remettre l’accueil " +
                "de la télé\u00A0» le rallume.",
            "Continuer")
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
            "Cette télé garde son propre écran d’accueil et ne laisse pas les applis le changer, même par le débogage.\n$COMPUTER_STEPS",
            null)
        Route.ALREADY_HOME -> Prompt("NixTV Home est votre écran d’accueil", "NixTV Home s’ouvre déjà quand vous appuyez sur Accueil.", null)
    }
}
