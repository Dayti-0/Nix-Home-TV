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
// 28 : la télé TCL UnionTV (Android TV 9) ; 34 : les télés récentes.
@Config(sdk = [28, 34], application = android.app.Application::class)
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

    @Test fun recentChannelsComeWithContractVersion3Only() {
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        val snap = NixTvSource.read(ctx.contentResolver)
        assertEquals(listOf("Musique Live", "Info 24", "Histoire"), snap.recent.map { it.title })
        assertTrue(snap.recent.all { it.isChannel })
        assertEquals("chaine:200", snap.recent[0].target)
        // NixTV plus ancien (contrat v2) : la rangée n'est même pas demandée.
        FakeNixProvider.VERSION = 2
        try {
            assertTrue(NixTvSource.read(ctx.contentResolver).recent.isEmpty())
        } finally { FakeNixProvider.VERSION = 3 }
    }

    @Test fun nixTvThatAnswersLateStillGetsItsRows() {
        // NixTV installé, mais son fournisseur ne répond pas encore (télé qui démarre).
        org.robolectric.Shadows.shadowOf(ctx.packageManager).installPackage(
            android.content.pm.PackageInfo().apply { packageName = NixTvContract.PACKAGE })
        val got = ArrayList<NixSnapshot>()
        val src = NixTvSource(ctx)
        src.start { got += it }
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        repeat(20) { Thread.sleep(20); looper.idle() }
        assertTrue("première lecture ratée : rien à afficher", src.snapshot.isEmpty && !src.snapshot.connected)
        // Le fournisseur répond enfin : la relecture prévue 10 s plus tard trouve les rangées.
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        looper.idleFor(java.time.Duration.ofSeconds(11))
        repeat(20) { Thread.sleep(20); looper.idle() }
        assertTrue("relu tout seul après l'échec", src.snapshot.connected && !src.snapshot.isEmpty)
        assertTrue(got.last().channels.isNotEmpty())
        src.stop()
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
        // Mots entiers seulement : un nom qui finit par « bridge » ou « for » reste entier.
        assertEquals("Cambridge", com.auratv.launcher.apps.AppEntry.shortName("Cambridge"))
        assertEquals("YouTube", com.auratv.launcher.apps.AppEntry.shortName("YouTube for Android TV"))
        assertEquals("Platformfor Android TV", com.auratv.launcher.apps.AppEntry.shortName("Platformfor Android TV"))
    }

    @Test fun matchBadgesAndLinesFollowTheirTimes() {
        val tz = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris"))
        try {
            val now = FakeNixProvider.NOW // lundi 30 novembre 2026, 20 h 41
            val min = 60_000L
            // Sans horaire : ni pastille vide ni « À » tout seul.
            val noTime = NixItem(1, "match", "Lyon – Marseille", subtitle = "Championnat", target = "m1")
            assertEquals("", NixCardArt.matchBadge(noTime, now))
            assertEquals("Championnat", NixCardArt.metaLine(noTime, now))
            val tonight = NixItem(2, "match", "A – B", startMs = now + 40 * min, target = "m2")
            assertEquals("21:21", NixCardArt.matchBadge(tonight, now))
            assertEquals("À 21:21", NixCardArt.metaLine(tonight, now))
            // Un match de demain n'est pas annoncé « 21:00 » comme s'il était ce soir.
            val tomorrow = NixItem(3, "match", "C – D", startMs = now + 24 * 60 * min, target = "m3")
            assertEquals("DEMAIN 20:41", NixCardArt.matchBadge(tomorrow, now))
            assertEquals("Demain à 20:41", NixCardArt.metaLine(tomorrow, now))
            val thursday = NixItem(4, "match", "E – F", startMs = now + 3 * 24 * 60 * min, target = "m4")
            assertEquals("Jeu. 3 déc. à 20:41", NixCardArt.metaLine(thursday, now))
            val live = NixItem(5, "match", "G – H", startMs = now - 30 * min, endMs = now + 60 * min, target = "m5")
            assertEquals("EN DIRECT", NixCardArt.matchBadge(live, now))
            val over = NixItem(6, "match", "I – J", startMs = now - 180 * min, endMs = now - 60 * min, target = "m6")
            assertEquals("TERMINÉ", NixCardArt.matchBadge(over, now))
            assertEquals("Terminé", NixCardArt.metaLine(over, now))
        } finally { java.util.TimeZone.setDefault(tz) }
    }

    /** Attend la lecture en arrière-plan puis livre son résultat sur le fil principal. */
    private fun drain() {
        com.auratv.launcher.util.Bg.nix.submit {}.get()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test fun homeComingBackSeesRowsEmptiedMeanwhile() {
        Robolectric.setupContentProvider(MutableNixProvider::class.java, NixTvContract.AUTHORITY)
        MutableNixProvider.channels = listOf(MutableNixProvider.channel("Horizon", "Le Grand Voyage", 0L, 0L))
        val src = NixTvSource(ctx)
        val got = ArrayList<NixSnapshot>()
        src.start { got += it }; drain()
        assertEquals(1, got.last().channels.size)
        // Accueil caché ; dans NixTV, le dernier favori est retiré (sans prévenir le lanceur).
        src.stop()
        MutableNixProvider.channels = emptyList()
        src.load(); drain()
        // Retour sur l'accueil : la rangée disparaît au lieu de garder l'ancienne chaîne.
        src.start { got += it }; drain()
        assertTrue(got.last().channels.isEmpty())
        assertTrue("NixTV a répondu, même sans rien à montrer", got.last().connected)
        src.stop()
    }

    @Test fun theEndOfAShownProgrammeReloadsNixTv() {
        val now = FakeNixProvider.NOW
        val min = 60_000L
        val clock = NixClock.now
        NixClock.now = { now }
        try {
            Robolectric.setupContentProvider(MutableNixProvider::class.java, NixTvContract.AUTHORITY)
            MutableNixProvider.channels = listOf(MutableNixProvider.channel("Horizon", "Le journal", now - 20 * min, now + 5 * min))
            val src = NixTvSource(ctx)
            val got = ArrayList<NixSnapshot>()
            src.start { got += it }; drain()
            val reads = MutableNixProvider.reads
            src.reloadIfEnded(now + 4 * min); drain()
            assertEquals("programme pas fini : NixTV n'est pas relu", reads, MutableNixProvider.reads)
            // NixTV, gelé en arrière-plan, n'a pas prévenu : le lanceur relit à la fin du programme.
            MutableNixProvider.channels = listOf(MutableNixProvider.channel("Horizon", "Le film", now + 5 * min, now + 100 * min))
            NixClock.now = { now + 5 * min }
            src.reloadIfEnded(now + 5 * min); drain()
            assertEquals("Le film", got.last().channels.single().subtitle)
            // Fin du film, mais le guide n'a rien après : NixTV est relu une fois, pas en boucle.
            NixClock.now = { now + 101 * min }
            val before = MutableNixProvider.reads
            src.reloadIfEnded(now + 101 * min); drain()
            val after = MutableNixProvider.reads
            assertTrue(after > before)
            src.reloadIfEnded(now + 102 * min); drain()
            assertEquals(after, MutableNixProvider.reads)
            src.stop()
        } finally { NixClock.now = clock }
    }

    @Test fun nextEndIgnoresFinishedAndMissingTimes() {
        val snap = NixSnapshot(
            channels = listOf(NixItem(1, "chaine", "A", endMs = 0L, target = "a"), NixItem(2, "chaine", "B", endMs = 500L, target = "b"),
                NixItem(3, "chaine", "C", endMs = 900L, target = "c")),
            live = listOf(NixItem(4, "match", "D", endMs = 700L, target = "d")),
            resume = listOf(NixItem(5, "film", "E", endMs = 600L, target = "e")),
        )
        assertEquals(700L, snap.nextEndAfter(500L))
        assertEquals(Long.MAX_VALUE, snap.nextEndAfter(900L))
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
