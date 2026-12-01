package com.auratv.launcher.ui

import android.util.Log
import com.auratv.launcher.redirect.DefaultHome
import com.auratv.launcher.redirect.DefaultHomePolicy
import com.auratv.launcher.util.Bg

/**
 * "Faire de NixTV Home l’écran d’accueil": offered once after the first start, and from
 * Settings → System, using the best way this TV allows ([DefaultHomePolicy]).
 */
internal class HomePrompt(private val a: MainActivity) {
    private var tries = 0
    /** Waiting for the window to get focus back (e.g. from a permission dialog). */
    private var pending = false
    private val prompt = Runnable { maybeOffer() }

    /**
     * A system Home step (role dialog, Home settings, chooser) was started and its outcome not checked
     * yet. Kept in prefs: Android starts a new activity when NixTV Home becomes the Home app.
     */
    private var stepStarted: Boolean
        get() = a.prefs.sp.getBoolean("home_step_started", false)
        set(v) { a.prefs.sp.edit().putBoolean("home_step_started", v).apply() }

    /** First start: ask once Home has drawn and settled. */
    fun scheduleFirstStart() { Bg.main.postDelayed(prompt, DELAY_MS) }

    fun cancel() = Bg.main.removeCallbacks(prompt)

    /** The window has focus again: a waiting prompt shows, and a finished system step is checked. */
    fun onWindowFocused() {
        if (pending) {
            pending = false
            Bg.main.postDelayed(prompt, 800)
        }
        // Back from the system step (singleTask: onActivityResult isn't reliable, so check directly).
        if (stepStarted) {
            stepStarted = false
            val home = DefaultHome.isAuraHome(a)
            Log.i(TAG, "home step finished, NixTV Home is Home: $home")
            if (home) a.toast("NixTV Home est maintenant votre écran d’accueil")
            (a.topOverlay as? SettingsPanel)?.reload()
        }
    }

    private fun maybeOffer() {
        if (a.isFinishing || a.isDestroyed || a.family.active || a.family.lockSettings || a.prefs.homePromptAnswered) return
        // Another window (a permission dialog) is in front: ask once it is gone.
        if (!a.hasWindowFocus()) { pending = true; return }
        // One of NixTV Home's own overlays is open: try again shortly.
        if (a.topOverlay != null) {
            if (++tries < 150) Bg.main.postDelayed(prompt, 2_000)
            return
        }
        val route = DefaultHome.route(a)
        Log.i(TAG, "home prompt: route $route")
        if (DefaultHomePolicy.shouldPromptOnStart(a.prefs.homePromptAnswered, route)) offer(route, firstStart = true)
    }

    /** Explains and starts the best way this TV allows to make NixTV Home the Home app. */
    fun offer(route: DefaultHomePolicy.Route = DefaultHome.route(a), firstStart: Boolean = false) {
        val p = DefaultHomePolicy.prompt(route)
        val choices = ArrayList<Pair<String, () -> Unit>>()
        p.goLabel?.let { label -> choices += label to { go(route) } }
        choices += (if (p.goLabel == null) "OK" else "Plus tard") to {}
        // Any answer (a choice or Back) counts: the first-start prompt is never shown again.
        a.openOverlay(ConfirmOverlay(a, p.heading, p.message, choices,
            onDismissed = { if (firstStart) a.prefs.homePromptAnswered = true }))
    }

    private fun go(route: DefaultHomePolicy.Route) {
        if (route == DefaultHomePolicy.Route.FIRE_TV) {
            a.withSettingsAccess { SettingsPanel(a).also { a.openOverlay(it); it.openHomeButton() } }
        } else if (DefaultHome.start(a, route, REQ_HOME_ROLE)) {
            stepStarted = true
        } else {
            offer(DefaultHomePolicy.Route.COMPUTER)
        }
    }

    private companion object {
        const val TAG = "Aura"
        const val DELAY_MS = 1_500L
        const val REQ_HOME_ROLE = 9
    }
}
