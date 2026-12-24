package com.auratv.launcher

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import com.auratv.launcher.apps.AppRepository
import com.auratv.launcher.settings.Prefs
import com.auratv.launcher.util.Bg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// 28 : la télé TCL UnionTV (Android TV 9) ; 34 : les télés récentes.
@Config(sdk = [28, 34], application = android.app.Application::class)
class AppRepositoryTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun install(pkg: String, on: Boolean = true) {
        val pm = shadowOf(ctx.packageManager)
        val app = ApplicationInfo().apply {
            packageName = pkg; nonLocalizedLabel = pkg; enabled = on; flags = ApplicationInfo.FLAG_INSTALLED
        }
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = app })
        pm.addOrUpdateActivity(ActivityInfo().apply {
            packageName = pkg; name = "$pkg.Main"; applicationInfo = app; enabled = true; exported = true
        })
        pm.addIntentFilterForActivity(ComponentName(pkg, "$pkg.Main"),
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) })
    }

    private fun AppRepository.scanNow() {
        refresh()
        Bg.apps.submit {}.get()
        shadowOf(Looper.getMainLooper()).idle()
        Bg.apps.submit {}.get() // liste enregistrée
    }

    @Test fun anAppTurnedOffThenOnAgainIsNotPinnedAsNew() {
        val prefs = Prefs(ctx)
        val repo = AppRepository(ctx, prefs)
        assertFalse(repo.scanned)
        install("org.exemple.films"); install("org.exemple.photos")
        repo.scanNow()
        assertTrue(repo.scanned)
        prefs.favorites = listOf("org.exemple.films/org.exemple.films.Main") // Photos retirée des favoris

        install("org.exemple.photos", on = false)
        repo.scanNow()
        assertEquals(listOf("org.exemple.films"), repo.apps.map { it.packageName })
        assertTrue("toujours installée", repo.isAway("org.exemple.photos"))
        install("org.exemple.photos")
        repo.scanNow()
        assertEquals("elle ne revient pas d'elle-même dans les favoris",
            listOf("org.exemple.films/org.exemple.films.Main"), prefs.favorites)

        // Une vraie nouvelle appli est toujours ajoutée ; une appli désinstallée n'est plus « absente ».
        install("org.exemple.musique")
        shadowOf(ctx.packageManager).deletePackage("org.exemple.photos")
        repo.scanNow()
        assertFalse(repo.isAway("org.exemple.photos"))
        assertEquals(listOf("org.exemple.films/org.exemple.films.Main", "org.exemple.musique/org.exemple.musique.Main"), prefs.favorites)
    }

    @Test fun theListKeptOnDiskIsReadBackAtTheNextStart() {
        install("org.exemple.films")
        AppRepository(ctx, Prefs(ctx)).scanNow()
        val next = AppRepository(ctx, Prefs(ctx))
        assertEquals(listOf("org.exemple.films"), next.loadCached().map { it.packageName })
        assertFalse("pas encore de vraie lecture des applis", next.scanned)
    }
}
