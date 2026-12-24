package com.auratv.launcher

import com.auratv.launcher.apps.AppEntry
import com.auratv.launcher.apps.AppOrdering
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppOrderingTest {
    private fun app(pkg: String, cls: String = "$pkg.Main", label: String = pkg, lean: Boolean = true,
                    system: Boolean = false, installed: Long = 0) =
        AppEntry(pkg, cls, label, lean, system, installed, installed)

    private val netflix = app("com.netflix.ninja", label = "Netflix")
    private val youtube = app("com.amazon.firetv.youtube", label = "YouTube")
    private val prime = app("com.amazon.firebat", label = "Prime Video", system = true)
    private val downloader = app("com.esaba.downloader", label = "Downloader")
    private val hijack = app("local.firetv.launcherhijack", label = "Launcher Hijack")
    private val files = app("com.android.documentsui", label = "Files", lean = false, system = true)
    private val zebra = app("com.zebra", label = "Zebra")
    private val all = listOf(zebra, files, hijack, downloader, prime, youtube, netflix)

    @Test fun tclInputTileUsesFriendlyNameOnUpgradeWithoutChangingItsLaunchTarget() {
        val source = app("com.tcl.sourcemananger", "com.tcl.sourcemanager.MainActivity", "SourceManager")
        val cached = AppEntry.parse(source.serialize())
        assertEquals(source.copy(label = "Entrées TV"), cached)
        assertEquals("Entrées TV", AppEntry.displayLabel(source.packageName, source.label))
        assertEquals("SourceManager", AppEntry.displayLabel("other.package", source.label))
    }

    @Test fun seedPutsStreamingFirstAndSkipsUtilities() {
        val seed = AppOrdering.seedFavorites(all)
        assertEquals(listOf(netflix.key, youtube.key, prime.key, downloader.key, zebra.key), seed)
    }

    @Test fun seedRespectsMax() {
        assertEquals(2, AppOrdering.seedFavorites(all, max = 2).size)
    }

    @Test fun visibleHidesSystemNonTvAppsUnlessAsked() {
        assertTrue(files !in AppOrdering.visible(all, emptySet(), showSystem = false))
        assertTrue(files in AppOrdering.visible(all, emptySet(), showSystem = true))
        assertTrue(prime in AppOrdering.visible(all, emptySet(), showSystem = false)) // system but TV app
        assertTrue(zebra !in AppOrdering.visible(all, setOf(zebra.key), showSystem = true))
    }

    @Test fun resolveKeepsOrderAndDropsUninstalled() {
        val r = AppOrdering.resolveFavorites(listOf(youtube.key, "gone.app/gone.Main", netflix.key), all, emptySet())
        assertEquals(listOf(youtube, netflix), r.entries)
        assertEquals(listOf(youtube.key, netflix.key), r.migrated)
    }

    @Test fun aFavouriteOnlyAwayKeepsItsPlace() {
        val away = "org.exemple.surcle/org.exemple.surcle.Main" // clé USB débranchée, appli désactivée…
        val saved = listOf(youtube.key, away, netflix.key)
        val r = AppOrdering.resolveFavorites(saved, all, emptySet()) { it == "org.exemple.surcle" }
        assertEquals("pas affichée pour l'instant", listOf(youtube, netflix), r.entries)
        assertNull("mais la liste enregistrée ne change pas", r.migrated)
        // Une autre appli vraiment désinstallée : elle seule part.
        val r2 = AppOrdering.resolveFavorites(listOf("gone.app/gone.Main") + saved, all, emptySet()) { it == "org.exemple.surcle" }
        assertEquals(saved, r2.migrated)
    }

    @Test fun reorderingShownFavouritesLeavesTheOthersInPlace() {
        val saved = listOf("a", "away", "b", "c")
        assertEquals(listOf("b", "away", "a", "c"), AppOrdering.reorder(saved, listOf("b", "a", "c")))
        assertEquals(listOf("c", "away", "a", "b"), AppOrdering.reorder(saved, listOf("c", "a", "b")))
        assertEquals("liste enregistrée dépassée : l'ordre affiché", listOf("x", "a"), AppOrdering.reorder(saved, listOf("x", "a")))
    }

    @Test fun resolveMigratesChangedActivityByPackage() {
        val moved = app("com.netflix.ninja", cls = "com.netflix.ninja.NewMain", label = "Netflix")
        val r = AppOrdering.resolveFavorites(listOf(netflix.key), listOf(moved), emptySet())
        assertEquals(listOf(moved), r.entries)
        assertEquals(listOf(moved.key), r.migrated)
    }

    @Test fun resolveUnchangedHasNoMigration() {
        val r = AppOrdering.resolveFavorites(listOf(netflix.key, youtube.key), all, emptySet())
        assertNull(r.migrated)
    }

    @Test fun resolveSkipsHiddenAndDuplicates() {
        val r = AppOrdering.resolveFavorites(listOf(netflix.key, netflix.key, youtube.key), all, setOf(youtube.key))
        assertEquals(listOf(netflix), r.entries)
    }

    @Test fun moveWithinBounds() {
        val l = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), AppOrdering.move(l, 0, 1))
        assertEquals(listOf("a", "b", "d", "c"), AppOrdering.move(l, 3, 2))
        assertEquals(listOf("b", "c", "d", "a"), AppOrdering.move(l, 0, 99))
        assertEquals(l, AppOrdering.move(l, 9, 0))
    }

    @Test fun newlyInstalledIgnoresFirstRun() {
        assertTrue(AppOrdering.newlyInstalled(emptyList(), all).isEmpty())
        assertEquals(listOf(zebra), AppOrdering.newlyInstalled(all.filter { it != zebra }.map { it.key }, all))
    }

    @Test fun anUpdateThatRenamesTheStartScreenIsNotANewApp() {
        val moved = app("com.netflix.ninja", cls = "com.netflix.ninja.NewMain", label = "Netflix")
        assertTrue(AppOrdering.newlyInstalled(listOf(netflix.key, zebra.key), listOf(moved, zebra)).isEmpty())
    }

    @Test fun sortModes() {
        val a = app("x.a", label = "beta", installed = 5)
        val b = app("x.b", label = "Alpha", installed = 9)
        assertEquals(listOf(b, a), AppOrdering.sortForAllApps(listOf(a, b), 0))
        assertEquals(listOf(b, a), AppOrdering.sortForAllApps(listOf(a, b), 1))
    }

    @Test fun amazonHomeIsNeverShown() {
        assertTrue("com.amazon.tv.launcher" in AppOrdering.NEVER_SHOW)
        assertTrue("com.auratv.launcher" in AppOrdering.NEVER_SHOW)
    }

    @Test fun excludesTclMaintenanceScreensAndKeepsTvInputs() {
        val excluded = AppOrdering.NEVER_SHOW
        for (pkg in listOf("com.tcl.rc.ota", "com.tcl.tcl_bt_rcu_service", "com.tcl.framework.custom",
            "com.tcl.initsetup", "com.tcl.useragreement")) assertTrue(pkg in excluded)
        for (pkg in listOf("com.tcl.tv", "com.tcl.sourcemananger", "com.tcl.settings")) assertTrue(pkg !in excluded)
    }

    @Test fun entrySerializationRoundTrips() {
        val e = app("p.q", label = "Tab\tName", installed = 1234)
        val back = AppEntry.parse(e.serialize())!!
        assertEquals(e.copy(label = "Tab Name"), back)
        assertNull(AppEntry.parse("garbage"))
    }
}
