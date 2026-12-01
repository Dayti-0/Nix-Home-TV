package com.auratv.launcher.nixtv

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.database.MatrixCursor
import org.robolectric.RuntimeEnvironment
import com.auratv.launcher.ui.NixCardArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NixTvSourceTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    @Test fun withoutNixTvEverythingIsEmpty() {
        // Aucun fournisseur enregistré : NixTV absent ou trop ancien.
        assertTrue(NixTvSource.read(ctx.contentResolver).isEmpty)
    }

    @Test fun readsTheThreeRowsFromTheProvider() {
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        val snap = NixTvSource.read(ctx.contentResolver)
        assertEquals(FakeNixProvider.CHANNELS.size + 1, snap.channels.size) // la ligne sans cible est ignorée
        assertTrue(snap.resume[0].backdrop.startsWith("content://tv.nextv.app.launcher/image/backdrop/"))
        assertEquals(FakeNixProvider.MOVIES.size, snap.resume.size)
        assertEquals(2, snap.live.size)
        val first = snap.channels.first()
        assertEquals("Horizon", first.title)
        assertEquals("Le Grand Voyage", first.subtitle)
        assertEquals("chaine:100", first.target)
        assertTrue(first.isChannel)
        assertTrue(first.image.startsWith("content://tv.nextv.app.launcher/"))
        assertEquals("episode", snap.resume[1].kind)
        assertEquals(FakeNixProvider.PREVIEW_OK, snap.channels[0].preview)
        assertEquals("", snap.channels[1].preview) // adresse du fournisseur : refusée
    }

    @Test fun parseSkipsRowsWithoutTitleOrTargetAndCapsRows() {
        val c = MatrixCursor(arrayOf("_id", "title", "target"))
        c.addRow(arrayOf<Any?>(1, "", "x"))
        c.addRow(arrayOf<Any?>(2, "Ok", null))
        repeat(30) { c.addRow(arrayOf<Any?>(10 + it, "Chaîne $it", "chaine:$it")) }
        val items = NixTvSource.parse(c, NixTvContract.KIND_CHANNEL)
        assertEquals(NixTvSource.MAX_PER_ROW, items.size)
        assertEquals("chaine", items.first().kind)
        // Pas de colonne title / target : rien.
        assertTrue(NixTvSource.parse(MatrixCursor(arrayOf("_id")).apply { addRow(arrayOf<Any?>(1)) }, "film").isEmpty())
    }

    @Test fun imagesWithCredentialsAreRefused() {
        assertEquals("", NixTvSource.safeImage("http://exemple.org/logo.png"))
        assertEquals("", NixTvSource.safeImage("https://user:pass@exemple.org/logo.png"))
        assertEquals("", NixTvSource.safeImage("https://exemple.org/l.png?username=a&password=b"))
        assertEquals("", NixTvSource.safeImage("content://autre.appli/image/1"))
        assertEquals("https://exemple.org/l.png", NixTvSource.safeImage("https://exemple.org/l.png"))
        assertEquals("content://tv.nextv.app.launcher/image/logo/1",
            NixTvSource.safeImage("content://tv.nextv.app.launcher/image/logo/1"))
    }

    @Test fun onlyLocalPreviewsAreAccepted() {
        assertEquals("http://127.0.0.1:8765/a?t=1", NixTvSource.safePreview("http://127.0.0.1:8765/a?t=1"))
        assertEquals("http://localhost:9000/x", NixTvSource.safePreview("http://localhost:9000/x"))
        assertEquals("", NixTvSource.safePreview("http://exemple.org:8080/live/u/p/1.ts"))
        assertEquals("", NixTvSource.safePreview("http://u:p@127.0.0.1:8765/a"))
        assertEquals("", NixTvSource.safePreview("https://127.0.0.1:8765/a"))
        assertEquals("", NixTvSource.safePreview("http://127.0.0.1/a")) // port obligatoire
        assertEquals("", NixTvSource.safePreview("http://127.0.0.1.exemple.org:80/a"))
    }

    @Test fun progressAndMetaLines() {
        val now = 1_000_000_000_000L
        val ch = NixItem(1, "chaine", "Horizon", subtitle = "Le Grand Voyage", startMs = now - 30 * 60_000, endMs = now + 30 * 60_000, target = "c")
        assertEquals(0.5f, ch.progress(now)!!, 0.001f)
        assertEquals(30L, ch.minutesLeft(now))
        assertTrue(NixCardArt.metaLine(ch, now).contains("encore 30 min"))
        assertEquals("Le Grand Voyage", NixCardArt.heroTitle(ch))
        val film = NixItem(2, "film", "Nuit Polaire", positionMs = 30 * 60_000, durationMs = 102 * 60_000, target = "f")
        assertEquals("reste 1 h 12", NixCardArt.metaLine(film, now))
        assertNull(NixItem(3, "chaine", "X", target = "t").progress(now))
        // Chaîne sans programme : le nom n'est pas répété sous le grand titre ni sous la carte.
        val bare = NixItem(4, "chaine", "Les Dessins", target = "c4")
        assertEquals("Les Dessins", NixCardArt.heroTitle(bare))
        assertEquals("", NixCardArt.metaLine(bare, now))
        assertEquals("", NixCardArt.caption(bare))
        assertEquals("SmartTube", com.auratv.launcher.apps.AppEntry.shortName("ATV SmartTube Bridge"))
        assertEquals("Kodi", com.auratv.launcher.apps.AppEntry.shortName("Kodi"))
    }

    @Test fun openIntentTargetsNixTvWithOpaqueId() {
        val pm = shadowOf(ctx.packageManager)
        assertNull(NixTvLauncher.intentFor(ctx, NixItem(1, "chaine", "Horizon", target = "chaine:100")))
        installFakeNixTv(pm)
        val i = NixTvLauncher.intentFor(ctx, NixItem(1, "chaine", "Horizon", target = "chaine:100"))
        assertNotNull(i)
        assertEquals(NixTvContract.PACKAGE, i!!.`package`)
        assertEquals("chaine", i.getStringExtra(NixTvContract.EXTRA_OPEN_KIND))
        assertEquals("chaine:100", i.getStringExtra(NixTvContract.EXTRA_OPEN_TARGET))
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    companion object {
        fun installFakeNixTv(pm: org.robolectric.shadows.ShadowPackageManager) {
            val app = ApplicationInfo().apply { packageName = NixTvContract.PACKAGE; name = "NixTV"; nonLocalizedLabel = "NixTV" }
            pm.installPackage(PackageInfo().apply { packageName = NixTvContract.PACKAGE; applicationInfo = app })
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(NixTvContract.PACKAGE)
            pm.addResolveInfoForIntent(main, ResolveInfo().apply {
                activityInfo = ActivityInfo().apply {
                    packageName = NixTvContract.PACKAGE; name = "tv.nextv.app.MainActivity"; applicationInfo = app
                    nonLocalizedLabel = "NixTV"
                }
            })
        }
    }
}
