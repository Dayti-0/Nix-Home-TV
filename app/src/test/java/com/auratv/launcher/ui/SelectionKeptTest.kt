package com.auratv.launcher.ui

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** La carte sélectionnée le reste quand la liste des applis est refaite ou qu'un menu se ferme. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class SelectionKeptTest {
    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun installApp(pkg: String, label: String) {
        val pm = shadowOf(ctx.packageManager)
        val app = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label; enabled = true }
        val act = ActivityInfo().apply {
            packageName = pkg; name = "$pkg.Main"; applicationInfo = app; nonLocalizedLabel = label; enabled = true; exported = true
        }
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = app })
        pm.addOrUpdateActivity(act)
        pm.addIntentFilterForActivity(ComponentName(pkg, act.name), IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER); addCategory(Intent.CATEGORY_DEFAULT)
        })
    }

    private fun settle(ms: Long = 1000) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat((ms / 50).toInt()) { Thread.sleep(25); looper.idleFor(Duration.ofMillis(50)) }
    }

    private fun views(v: View): List<View> =
        listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    private fun MainActivity.selected(): String? = (window.decorView.findFocus() as? TileCell)?.entry?.label

    /** L'accueil, avec cinq applis en favoris. */
    private fun home(test: (MainActivity) -> Unit) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        listOf("Arte", "Biblio", "Cinéma", "Dessins", "Écoute").forEach { installApp("org.exemple.${it.first().code}", it) }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        // Activity.getCurrentFocus() de Robolectric ne suit pas la vraie sélection : on la lui donne.
        a.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, new -> shadowOf(a).setCurrentFocus(new) }
        settle(1500)
        test(a)
        controller.pause().stop().destroy()
    }

    private fun select(root: View, label: String) {
        views(root).filterIsInstance<TileCell>().first { it.entry?.label == label && it.isShown }.requestFocus()
        settle(300)
    }

    @Test fun refreshingHomeNeverMovesTheSelection() = home { a ->
        select(a.window.decorView, "Cinéma")
        assertEquals("Cinéma", a.selected())
        var moves = 0
        a.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, _ -> moves++ }
        repeat(3) { a.rebuildHome() }
        settle(300)
        assertEquals("Cinéma", a.selected())
        assertEquals("la sélection n'a pas bougé un instant", 0, moves)
    }

    @Test fun anAppGoneFromHomeLeavesTheSelectionAtItsPlace() = home { a ->
        select(a.window.decorView, "Cinéma")
        val before = a.prefs.favorites
        val key = before.first { "org.exemple.${'C'.code}" in it }
        val next = before[before.indexOf(key) + 1]
        a.prefs.favorites = before - key
        a.rebuildHome()
        settle(300)
        assertEquals(next, (a.window.decorView.findFocus() as? TileCell)?.entry?.key)
    }

    @Test fun closingTheAppMenuComesBackToTheSameApp() = home { a ->
        a.openAllApps()
        settle(600)
        val overlay = a.topOverlay as AllAppsOverlay
        assertEquals("ouvert sur la première appli", "Arte", a.selected())
        select(overlay.root, "Dessins")
        val entry = overlay.focusedEntry()!!
        a.openAppMenu(entry, false)
        settle(400)
        assertTrue(a.topOverlay is AppMenuOverlay)
        a.closeOverlay(a.topOverlay!!)
        settle(400)
        assertEquals("Dessins", a.selected())

        // Masquée depuis son menu : la suivante prend sa place, on ne repart pas du début.
        a.setHidden(entry, true)
        settle(400)
        assertEquals("Écoute", a.selected())
    }
}
