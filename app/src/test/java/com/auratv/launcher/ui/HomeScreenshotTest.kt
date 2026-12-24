package com.auratv.launcher.ui

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import com.auratv.launcher.nixtv.FakeNixProvider
import com.auratv.launcher.nixtv.NixTvContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Captures de l'accueil (télé 1920×1080) avec un faux NixTV, enregistrées dans docs/ecrans.
 * Vérifie aussi que les rangées apparaissent avec NixTV et disparaissent sans lui.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class HomeScreenshotTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun installApp(pkg: String, label: String) {
        val pm = shadowOf(ctx.packageManager)
        val app = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label; enabled = true }
        val act = ActivityInfo().apply {
            packageName = pkg; name = "$pkg.Main"; applicationInfo = app; nonLocalizedLabel = label; enabled = true; exported = true
        }
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = app })
        val comp = ComponentName(pkg, act.name)
        pm.addOrUpdateActivity(act)
        pm.addIntentFilterForActivity(comp, IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER); addCategory(Intent.CATEGORY_DEFAULT)
        })
    }

    private fun settle(ms: Long = 1500) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat((ms / 50).toInt()) { Thread.sleep(25); looper.idleFor(Duration.ofMillis(50)) }
    }

    /** Rendu matériel (PixelCopy) : coins arrondis, halos et dégradés comme sur la télé. */
    private fun capture(activity: MainActivity, name: String) {
        val root = activity.window.decorView
        // Robolectric ne dessine pas de TextureView (l'aperçu vidéo, vide ici) : masquée le temps de la capture.
        val textures = ArrayList<View>()
        fun hide(v: View) {
            if (v is android.view.TextureView && v.visibility == View.VISIBLE) { v.visibility = View.INVISIBLE; textures += v }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) hide(v.getChildAt(i))
        }
        hide(root)
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        try {
            android.view.PixelCopy.request(activity.window, b, { result = it }, android.os.Handler(Looper.getMainLooper()))
            shadowOf(Looper.getMainLooper()).idle()
        } catch (_: Exception) {}
        textures.forEach { it.visibility = View.VISIBLE }
        // Sans rendu matériel sur la machine de test : rendu logiciel (coins carrés), jamais d'échec.
        if (result != android.view.PixelCopy.SUCCESS) { b.eraseColor(android.graphics.Color.BLACK); root.draw(android.graphics.Canvas(b)) }
        // docs/ecrans montre l'accueil en 1920×1080 ; les autres configurations restent dans build/.
        val docs = android.os.Build.VERSION.SDK_INT == 34 && root.width == 1920
        val dir = File(if (docs) System.getProperty("nixtv.screenshots") ?: "build/ecrans"
            else "build/ecrans-sdk${android.os.Build.VERSION.SDK_INT}-${root.width}x${root.height}").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun focused(a: MainActivity): View? = a.window.decorView.findFocus()

    private fun views(v: View): List<View> =
        listOf(v) + if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    /** Flèche de la télécommande : même recherche de focus que ViewRootImpl (rangées incluses). */
    private fun key(a: MainActivity, code: Int) {
        val dir = when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT; KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP; else -> View.FOCUS_DOWN
        }
        val f = focused(a) ?: return
        if (!a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))) f.focusSearch(dir)?.requestFocus(dir)
        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        settle(900)
    }

    /** Télécommande : pas de mode tactile ; heure fixe (lundi 30 novembre 2026, 20 h 41). */
    private fun tvMode() {
        org.robolectric.shadows.ShadowLog.stream = System.out
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris"))
        android.os.SystemClock.setCurrentTimeMillis(FakeNixProvider.NOW)
        com.auratv.launcher.nixtv.NixClock.now = { FakeNixProvider.NOW }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
    }

    @Test fun homeWithNixTv() {
        tvMode()
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        installApp(NixTvContract.PACKAGE, "NixTV")
        listOf("org.exemple.films" to "Films Plus", "org.exemple.musique" to "Musique", "org.exemple.videos" to "Vidéothèque",
            "org.exemple.web" to "Navigateur", "org.exemple.photos" to "Photos").forEach { (p, l) -> installApp(p, l) }

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(3000)

        val focused = focused(a) as? TileCell
        assertNotNull("une carte doit avoir le focus", focused)
        assertEquals("la première chaîne a le focus", "Horizon", focused!!.media?.title)
        // Aperçu de la chaîne sélectionnée depuis plus de 1,5 s : son adresse locale, avec le
        // service d'aperçu de NixTV lié (contrat v2.1 : sinon Android 15 gèle NixTV).
        assertEquals(FakeNixProvider.PREVIEW_OK, a.previewUrl)
        val app = shadowOf(RuntimeEnvironment.getApplication())
        assertEquals(1, app.boundServiceConnections.size)
        capture(a, "accueil-chaines")

        key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("changer de carte arrête l'aperçu", null, a.previewUrl)
        assertEquals("et délie le service de NixTV", 0, app.boundServiceConnections.size)
        settle(1800)
        assertEquals("adresse de fournisseur ignorée : pas d'aperçu", null, a.previewUrl)
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        capture(a, "accueil-chaine-sport")

        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("rangée des matchs", (focused(a) as TileCell).media?.isMatch == true)
        // Match pas encore commencé : pas de barre d'avancement vide sous le grand titre.
        assertEquals("Lille – Nantes", (focused(a) as TileCell).media?.title)
        assertTrue(views(a.window.decorView).none { it is ProgressLine && it.isShown })
        capture(a, "accueil-direct")
        key(a, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue("match en cours : la barre est là", views(a.window.decorView).any { it is ProgressLine && it.isShown })
        // Match en cours resté sélectionné 1,5 s : l'aperçu de sa chaîne (NixTV 3.0.69), comme une chaîne favorite.
        assertEquals("pas d'aperçu avant 1,5 s", null, a.previewUrl)
        settle(1800)
        assertEquals(FakeNixProvider.PREVIEW_MATCH, a.previewUrl)
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("autre match (sans aperçu) : l'aperçu s'arrête", null, a.previewUrl)

        // Dernières chaînes regardées (contrat v3), sans la favorite que NixTV y a laissée.
        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        val last = focused(a) as TileCell
        assertTrue(last.media?.isChannel == true)
        val strip = last.parent as android.view.ViewGroup
        assertEquals(listOf("Musique Live", "Histoire"), (0 until strip.childCount).map { (strip.getChildAt(it) as TileCell).media?.title })
        assertTrue("titre de la rangée", texts(a.window.decorView).any { it.equals("Dernières chaînes", true) })
        capture(a, "accueil-dernieres-chaines")

        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("film", (focused(a) as TileCell).media?.kind)
        capture(a, "accueil-reprendre")
        // Premier film : grande image nette (backdrop) au lieu du flou.
        key(a, KeyEvent.KEYCODE_DPAD_LEFT); key(a, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("Nuit Polaire", (focused(a) as TileCell).media?.title)
        capture(a, "accueil-grande-image")
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT); key(a, KeyEvent.KEYCODE_DPAD_RIGHT)

        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("rangée des applis", (focused(a) as TileCell).media == null)
        // 1.0.25 : fond photo, jamais la couleur de l'appli sélectionnée ; « Toutes les applis » au bout de la rangée à
        // la place du « + » ; plus de rangée « Utilisées récemment ».
        val all = views(a.window.decorView)
        assertTrue("fond photo affiché", all.filterIsInstance<com.auratv.launcher.wallpaper.WallpaperView>().single().let { it.isShown && it.hasImage })
        assertTrue("pas de bannière d'appli floutée en grand", !all.filterIsInstance<HeroBackdrop>().single().hasImage)
        val appCells = ((focused(a) as TileCell).parent as android.view.ViewGroup).let { s -> (0 until s.childCount).map { s.getChildAt(it) as TileCell } }
        assertEquals(TileView.KIND_ALL_APPS, appCells.last().tile.kind)
        assertTrue(texts(a.window.decorView).none { it.equals("Utilisées récemment", true) })
        capture(a, "accueil-applis")
        repeat(appCells.size) { key(a, KeyEvent.KEYCODE_DPAD_RIGHT) }
        assertEquals("Toutes les applis", (focused(a) as TileCell).contentDescription)
        capture(a, "accueil-toutes-les-applis")
        (focused(a) as TileCell).performClick(); settle(600)
        assertTrue("OK ouvre Toutes les applis", a.topOverlay is AllAppsOverlay)
        @Suppress("DEPRECATION") a.onBackPressed(); settle(600)

        // Paramètres : la page NixTV est la première.
        a.openSettings(); settle(900)
        capture(a, "parametres-nixtv")
        // Apparence : les photos du fond (1.0.25).
        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        capture(a, "parametres-apparence")
        fun photoCard(name: String) = views(a.window.decorView).first { it is android.widget.TextView && it.text == name }.parent as View
        photoCard("Lac de montagne").requestFocus(); settle(900)
        capture(a, "parametres-fond")
        photoCard("Lac de montagne").performClick(); settle(900)
        assertEquals("asset:lake.jpg", a.prefs.wallpaperId)
        assertEquals(com.auratv.launcher.settings.Prefs.TYPE_IMAGE, a.prefs.wallpaperType)
        photoCard("Aurore").performClick(); settle(900)
        assertEquals("asset:aurora.jpg", a.prefs.wallpaperId)
        @Suppress("DEPRECATION") a.onBackPressed(); settle(600)
        if (a.topOverlay != null) { @Suppress("DEPRECATION") a.onBackPressed(); settle(600) }

        // Un clic sur une chaîne ouvre NixTV sur cette chaîne.
        repeat(4) { key(a, KeyEvent.KEYCODE_DPAD_UP) }
        repeat(6) { if ((focused(a) as TileCell).media?.title != "Horizon") key(a, KeyEvent.KEYCODE_DPAD_LEFT) }
        assertEquals("Horizon", (focused(a) as TileCell).media?.title)
        assertEquals("pas d'aperçu avant 1,5 s", null, a.previewUrl)
        settle(1800)
        assertEquals(FakeNixProvider.PREVIEW_OK, a.previewUrl)
        (focused(a) as TileCell).performClick()
        assertEquals("ouvrir une chaîne libère d'abord la connexion", null, a.previewUrl)
        val started = shadowOf(a).nextStartedActivity
        assertEquals(NixTvContract.PACKAGE, started.component?.packageName ?: started.`package`)
        assertTrue(started.getStringExtra(NixTvContract.EXTRA_OPEN_TARGET)!!.startsWith("chaine:"))
        controller.pause().stop().destroy()
    }

    @Test fun homeKeyGoesToAppsAndBackKeepsTheCard() {
        tvMode()
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        installApp(NixTvContract.PACKAGE, "NixTV")
        listOf("org.exemple.films" to "Films Plus", "org.exemple.musique" to "Musique").forEach { (p, l) -> installApp(p, l) }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(3000)
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("Cinéma Club", (focused(a) as TileCell).media?.title)

        // Touche Accueil alors que le lanceur est affiché : première appli de « Applications ».
        controller.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        settle(900)
        val home = focused(a) as TileCell
        assertTrue("une appli, pas une chaîne", home.media == null)
        assertEquals("NixTV", home.entry?.label)
        val loc = IntArray(2); home.getLocationInWindow(loc)
        assertTrue("rangée Applications amenée à l'écran", loc[1] in 0 until a.window.decorView.height - home.height)
        capture(a, "accueil-touche-accueil")

        // ◀ sur la première carte : rien ne bouge (ni focus, ni secousse de la vignette).
        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        home.focusSearch(View.FOCUS_LEFT)
        settle(100)
        assertTrue(home.isFocused)
        assertEquals(0f, home.tile.translationX, 0f)

        // Ouvrir NixTV depuis une chaîne puis revenir par Retour (pas de nouvel intent) : même carte.
        key(a, KeyEvent.KEYCODE_DPAD_UP)
        val before = (focused(a) as TileCell).media?.title
        assertNotNull(before)
        controller.pause().stop()
        settle(300)
        controller.restart().start().resume()
        settle(900)
        assertEquals(before, (focused(a) as TileCell).media?.title)
        controller.pause().stop().destroy()
    }

    @Test fun aWindowOverHomeStopsThePreviewUntilHomeIsBack() {
        tvMode()
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        installApp(NixTvContract.PACKAGE, "NixTV")
        installApp("org.exemple.films", "Films Plus")
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        controller.windowFocusChanged(true)
        settle(3000)
        assertEquals("Horizon", (focused(a) as TileCell).media?.title)
        assertEquals(FakeNixProvider.PREVIEW_OK, a.previewUrl)
        assertTrue("avec le son (réglage par défaut)", a.previewPlayer!!.withSound())

        // Assistant vocal, économiseur d'écran, panneau de la télé : ni image ni son dessous.
        controller.windowFocusChanged(false)
        assertEquals(null, a.previewUrl)
        settle(2500)
        assertEquals("pas de reprise tant que la fenêtre est là", null, a.previewUrl)

        // L'accueil retrouve la main : l'aperçu de la carte sélectionnée revient après 1,5 s.
        controller.windowFocusChanged(true)
        assertEquals(null, a.previewUrl)
        settle(1800)
        assertEquals(FakeNixProvider.PREVIEW_OK, a.previewUrl)
        controller.pause().stop().destroy()
    }

    @Test fun downFromTheTopChipsComesBackToTheCardLeft() {
        tvMode()
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        installApp(NixTvContract.PACKAGE, "NixTV")
        installApp("org.exemple.films", "Films Plus")
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(3000)
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT); key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        val left = focused(a) as TileCell
        assertEquals("Sport Arena", left.media?.title)
        key(a, KeyEvent.KEYCODE_DPAD_UP)
        assertTrue("▲ depuis la première rangée : les boutons du haut", focused(a) is ChipButton)
        key(a, KeyEvent.KEYCODE_DPAD_LEFT)
        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("▼ revient sur la carte quittée, pas sur la première", left === focused(a))
        controller.pause().stop().destroy()
    }

    @Test fun rowsArrivingLateNeverMoveTheSelectionUnderTheUser() {
        tvMode()
        val nix = com.auratv.launcher.nixtv.MutableNixProvider
        val gate = java.util.concurrent.CountDownLatch(1)
        nix.gate = gate
        nix.channels = listOf(nix.channel("Horizon", "Le journal", 0L, 0L))
        try {
            Robolectric.setupContentProvider(com.auratv.launcher.nixtv.MutableNixProvider::class.java, NixTvContract.AUTHORITY)
            installApp(NixTvContract.PACKAGE, "NixTV")
            installApp("org.exemple.films", "Films Plus")
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val a = controller.get()
            settle(1200)
            // NixTV lent à répondre : les applis sont là, et on commence déjà à se déplacer.
            assertTrue((focused(a) as TileCell).media == null)
            key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
            val mine = focused(a)
            gate.countDown()
            settle(1500)
            fun cards(v: View): List<TileCell> = when (v) {
                is TileCell -> listOf(v)
                is android.view.ViewGroup -> (0 until v.childCount).flatMap { cards(v.getChildAt(it)) }
                else -> emptyList()
            }
            assertTrue("la rangée des chaînes est arrivée", cards(a.window.decorView).any { it.media?.title == "Horizon" && it.isShown })
            assertTrue("la sélection reste où l'utilisateur l'a mise", mine === focused(a))
            controller.pause().stop().destroy()
        } finally { nix.gate = null; nix.channels = emptyList() }
    }

    @Test fun focusGlowFadesOutBeforeItsEdges() {
        com.auratv.launcher.util.Dp.init(ctx)
        val b = TileCell.glowDrawable(340, 190).bitmap
        val border = (0 until b.width).flatMap { x -> listOf(b.getPixel(x, 0), b.getPixel(x, b.height - 1)) } +
            (0 until b.height).flatMap { y -> listOf(b.getPixel(0, y), b.getPixel(b.width - 1, y)) }
        assertTrue("bords transparents : le halo ne peut pas être coupé net", border.all { android.graphics.Color.alpha(it) == 0 })
        assertTrue("halo visible autour de la carte", android.graphics.Color.alpha(b.getPixel(b.width / 2, b.height / 2)) > 60)
    }

    @Test fun rebindingNixRowsKeepsTheSameCards() {
        tvMode()
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        installApp(NixTvContract.PACKAGE, "NixTV")
        installApp("org.exemple.films", "Films Plus")
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(3000)
        val before = focused(a) as TileCell
        assertNotNull(before.media)
        // Rangées reconstruites (réglage d'apparence, nouvelles données NixTV) : les cartes restent,
        // la carte sélectionnée ne rejoue ni son zoom ni son halo.
        a.applyAppearance()
        settle(600)
        assertTrue("même carte, pas une nouvelle", before === focused(a))
        controller.pause().stop().destroy()
    }

    /** La vue et tous ses parents sont opaques, et elle est dans l'écran. */
    private fun assertReallyVisible(a: MainActivity, v: View) {
        var cur: View? = v
        while (cur != null) {
            assertEquals("opacité de ${cur.javaClass.simpleName}", 1f, cur.alpha, 0.001f)
            assertEquals(View.VISIBLE, cur.visibility)
            cur = cur.parent as? View
        }
        val loc = IntArray(2); v.getLocationInWindow(loc)
        assertTrue("dans l'écran (y=${loc[1]})", loc[1] >= 0 && loc[1] + v.height <= a.window.decorView.height)
    }

    @Test fun homeKeyWhileStoppedOrShownNeverLeavesAnEmptyScreen() {
        tvMode()
        Robolectric.setupContentProvider(FakeNixProvider::class.java, NixTvContract.AUTHORITY)
        installApp(NixTvContract.PACKAGE, "NixTV")
        listOf("org.exemple.films" to "Films Plus", "org.exemple.musique" to "Musique").forEach { (p, l) -> installApp(p, l) }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(3000)
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

        // 1. Accueil depuis une autre appli : lanceur arrêté, puis redémarré avec l'intent Accueil.
        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        controller.pause().stop()
        settle(300)
        controller.restart().start()
        controller.newIntent(homeIntent)
        controller.resume()
        settle(1200)
        var f = focused(a) as TileCell
        assertEquals("NixTV", f.entry?.label)
        assertReallyVisible(a, f)
        capture(a, "accueil-apres-touche-accueil")

        // 2. Accueil alors que le lanceur est affiché, juste après d'autres changements de sélection
        //    (animations encore en cours) : rien ne doit finir transparent.
        a.focusTop()
        controller.newIntent(homeIntent)
        a.focusTop()
        controller.newIntent(homeIntent)
        settle(1200)
        f = focused(a) as TileCell
        assertEquals("NixTV", f.entry?.label)
        assertReallyVisible(a, f)
        controller.pause().stop().destroy()
    }

    private fun chips(v: View): List<ChipButton> = when (v) {
        is ChipButton -> listOf(v)
        is android.view.ViewGroup -> (0 until v.childCount).flatMap { chips(v.getChildAt(it)) }
        else -> emptyList()
    }

    @Suppress("DEPRECATION")
    private fun connectWifi(ssid: String, rssi: Int) {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        shadowOf(cm).setActiveNetworkInfo(org.robolectric.shadows.ShadowNetworkInfo.newInstance(
            android.net.NetworkInfo.DetailedState.CONNECTED, android.net.ConnectivityManager.TYPE_WIFI, 0, true,
            android.net.NetworkInfo.State.CONNECTED))
        val info = org.robolectric.shadows.ShadowWifiInfo.newInstance()
        shadowOf(info).setSSID(ssid)
        shadowOf(info).setRssi(rssi)
        shadowOf(ctx.getSystemService(android.net.wifi.WifiManager::class.java)).setConnectionInfo(info)
    }

    @Test fun wifiChipShowsTheNetworkNameAndRealSignalBars() {
        tvMode()
        installApp("org.exemple.films", "Films Plus")
        shadowOf(ctx).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(ctx.getSystemService(android.location.LocationManager::class.java)).setLocationEnabled(true)
        // Avant Android 11, les barres viennent de WifiManager.calculateSignalLevel(rssi, 5), que
        // Robolectric remplace par un pourcentage fixe : on lui donne le résultat d'Android 9 pour ce
        // signal (-60 dBm : 3 barres, -84 dBm : 1 barre).
        fun android9Level(bars: Int) { if (android.os.Build.VERSION.SDK_INT < 30) org.robolectric.shadows.ShadowWifiManager.setSignalLevelInPercent(bars / 4f) }
        android9Level(3)
        connectWifi("Maison", -60)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(1500)
        val chip = chips(a.window.decorView).single { it.glyph == ChipButton.ICON_WIFI }
        assertEquals("le nom du réseau au lieu de « Wi-Fi »", "Maison", chip.text)
        assertEquals("bon signal : 3 barres sur 4", 3, chip.level)
        // Android annonce un signal plus faible : les barres suivent sans attendre.
        android9Level(1)
        a.sendBroadcast(Intent(android.net.wifi.WifiManager.RSSI_CHANGED_ACTION).putExtra(android.net.wifi.WifiManager.EXTRA_NEW_RSSI, -84))
        settle(300)
        assertEquals("signal faible : 1 barre", 1, chip.level)
        controller.pause().stop().destroy()
    }

    private fun texts(v: View): List<String> = if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else listOfNotNull((v as? android.widget.TextView)?.takeIf { it.isShown }?.text?.toString())

    @Test fun withoutPermissionTheQuestionStaysUntilAnsweredAndTheChipOffersItAgain() {
        tvMode()
        installApp("org.exemple.films", "Films Plus")
        connectWifi("<unknown ssid>", -60) // ce que voit une appli sans l'autorisation
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(1500)
        val chip = chips(a.window.decorView).single { it.glyph == ChipButton.ICON_WIFI }
        assertEquals("Wi-Fi", chip.text)
        assertTrue("l'explication avant la demande d'Android", texts(a.window.decorView).contains(NetworkChip.HEADING))
        // Fermée sans réponse (Retour, touche Accueil) : elle revient à la visite suivante.
        @Suppress("DEPRECATION") a.onBackPressed(); settle(600)
        assertTrue(texts(a.window.decorView).none { it == NetworkChip.HEADING })
        controller.pause().stop()
        controller.restart().start().resume()
        settle(900)
        assertTrue("reproposée tant qu'on n'a pas répondu", texts(a.window.decorView).contains(NetworkChip.HEADING))
        // « Passer », choisi avec les vraies touches (▼ puis OK) : elle ne revient plus d'elle-même…
        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        settle(600)
        assertTrue("OK sur « Passer » ferme la carte", texts(a.window.decorView).none { it == NetworkChip.HEADING })
        controller.pause().stop()
        controller.restart().start().resume()
        settle(900)
        assertTrue(texts(a.window.decorView).none { it == NetworkChip.HEADING })
        // …mais choisir la puce la repropose, avec les réglages Wi-Fi en plus.
        chip.performClick(); settle(600)
        val shown = texts(a.window.decorView)
        assertTrue(shown.toString(), shown.contains(NetworkChip.HEADING) && shown.contains("Réglages Wi-Fi"))
        controller.pause().stop().destroy()
    }

    @Test fun aboutPageShowsTheLastCrash() {
        tvMode()
        installApp("org.exemple.films", "Films Plus")
        val boom = NullPointerException().apply {
            stackTrace = arrayOf(StackTraceElement("com.auratv.launcher.ui.TileView", "onDraw", "TileView.kt", 42))
        }
        com.auratv.launcher.update.CrashGuard.record(ctx, boom, FakeNixProvider.NOW - 3_600_000)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(1500)
        a.openSettings(); settle(900)
        views(a.window.decorView).filterIsInstance<android.widget.TextView>().single { it.text == "À propos" && it.isShown }
            .let { (it.parent as View).performClick() }
        settle(900)
        val shown = texts(a.window.decorView)
        // « le 30 nov. à 19:41 » : la date dépend du vrai jour où le test tourne.
        assertTrue(shown.toString(), shown.any {
            it.startsWith("Dernier plantage : ") &&
                it.endsWith(" à 19:41, version ${com.auratv.launcher.BuildConfig.VERSION_NAME}\nNullPointerException · ui.TileView.onDraw:42")
        })
        // La télécommande descend jusqu'à la dernière ligne, sous le bas de l'écran au départ.
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        repeat(12) { key(a, KeyEvent.KEYCODE_DPAD_DOWN) }
        val last = views(a.window.decorView).filterIsInstance<android.widget.TextView>().single { it.text == "Vie privée" }
        assertTrue("la dernière ligne est sélectionnée", (last.parent.parent as View).isFocused || (last.parent as View).isFocused)
        val loc = IntArray(2); last.getLocationInWindow(loc)
        assertTrue("et à l'écran (y=${loc[1]})", loc[1] > 0 && loc[1] + last.height <= a.window.decorView.height)
        controller.pause().stop().destroy()
    }

    @Test fun systemPageShowsTheFreeSpaceAndOpensTheTvStorage() {
        tvMode()
        installApp("org.exemple.films", "Films Plus")
        // Blocs de 4 096 octets : 5,3 Go en tout, 1,2 Go libres.
        org.robolectric.shadows.ShadowStatFs.registerStats(android.os.Environment.getDataDirectory(), 1_300_000, 310_000, 300_000)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(1500)
        a.openSettings(); settle(900)
        views(a.window.decorView).filterIsInstance<android.widget.TextView>().single { it.text == "Système" && it.isShown }
            .let { (it.parent as View).performClick() }
        settle(900)
        val row = views(a.window.decorView).filterIsInstance<MenuRow>().single { it.title.text.toString() == "Place libre" }
        assertEquals("1,2 Go sur 5,3 Go", row.value.text.toString())
        row.performClick()
        assertEquals(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS, shadowOf(a).nextStartedActivity.action)
        controller.pause().stop().destroy()
    }

    @Test fun aLongDateAndWeatherStayClearOfTheButtons() {
        tvMode()
        installApp("org.exemple.films", "Films Plus")
        com.auratv.launcher.nixtv.NixClock.now = { FakeNixProvider.NOW - 61L * 86_400_000 } // mercredi 30 septembre
        com.auratv.launcher.settings.Prefs(ctx).apply {
            weatherCity = "Lyon"; weatherResolvedCity = "Lyon"; weatherTemp = -12; weatherCode = 45
            weatherMin = -12; weatherMax = -10; weatherFetchedAt = System.currentTimeMillis()
        }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(1500)
        val all = views(a.window.decorView)
        fun left(v: View) = IntArray(2).also(v::getLocationInWindow)[0]
        val buttons = all.filterIsInstance<ChipButton>().filter { it.isShown }.minOf(::left)
        for (text in listOf("mercredi  30 septembre", "-12°  ·  Brouillard  ·  de -12° à -10°")) {
            val v = all.filterIsInstance<android.widget.TextView>().single { it.isShown && it.text.toString() == text }
            assertTrue("« $text » finit à ${left(v) + v.width}, les boutons commencent à $buttons", left(v) + v.width < buttons)
        }
        controller.pause().stop().destroy()
    }

    @Test fun appsButtonRequestOpensAllApps() {
        tvMode()
        installApp("org.exemple.films", "Films Plus")
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(1500)
        // Ce que reçoit l'écran d'accueil quand la touche « Applis » lui est adressée.
        controller.newIntent(Intent(Intent.ACTION_ALL_APPS))
        settle(900)
        assertTrue("Toutes les applis s'ouvre", a.topOverlay is AllAppsOverlay)
        controller.pause().stop().destroy()
    }

    @Test fun homeWithoutNixTvHasNoNixRows() {
        tvMode()
        listOf("org.exemple.films" to "Films Plus", "org.exemple.musique" to "Musique").forEach { (p, l) -> installApp(p, l) }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        settle(2000)
        val focused = focused(a) as? TileCell
        assertNotNull(focused)
        assertTrue("pas de carte NixTV", focused!!.media == null)
        val root = a.window.decorView
        assertTrue(texts(root).none { it.equals("Chaînes favorites", true) })
        capture(a, "accueil-sans-nixtv")
        controller.pause().stop().destroy()
    }
}
