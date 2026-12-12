package com.auratv.launcher.ui

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.TextView
import com.auratv.launcher.adb.AdbMessage
import com.auratv.launcher.redirect.DefaultHome
import com.auratv.launcher.redirect.DefaultHomePolicy
import com.auratv.launcher.settings.Prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.net.ServerSocket
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Mi Box S (Android TV 9) : l'accueil de Google passe devant tout. NixTV Home propose au démarrage de le remplacer par
 * le débogage USB, se connecte à une fausse télé, et l'accueil de Google est mis en pause ; « Remettre l'accueil de la
 * télé » le rallume.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w960dp-h540dp-land-xhdpi")
class HomeTakeoverUiTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val tvLauncher = "com.google.android.tvlauncher"
    private val server = ServerSocket(0)
    private val commands = CopyOnWriteArrayList<String>()

    @After fun stop() {
        server.close()
        HomeTakeoverFlow.adbPort = 5555
    }

    private fun settle(ms: Long = 1500) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat((ms / 50).toInt()) { Thread.sleep(25); looper.idleFor(Duration.ofMillis(50)) }
    }

    private fun texts(v: View): List<String> = if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else listOfNotNull((v as? TextView)?.text?.toString())

    private fun click(a: MainActivity, label: String) {
        fun find(v: View): View? = when {
            v is MenuRow && v.title.text.toString() == label -> v
            v is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
            else -> null
        }
        val row = find(a.window.decorView) ?: error("« $label » absent : ${texts(a.window.decorView)}")
        row.performClick()
        settle(600)
    }

    /** L'accueil de Google, avec son filtre Accueil de priorité 2 (il passe devant NixTV Home). */
    private fun installGoogleHome() {
        val pm = shadowOf(ctx.packageManager)
        val app = ApplicationInfo().apply { packageName = tvLauncher; enabled = true; flags = ApplicationInfo.FLAG_SYSTEM }
        val act = ActivityInfo().apply { packageName = tvLauncher; name = "$tvLauncher.MainActivity"; applicationInfo = app; enabled = true; exported = true }
        pm.installPackage(PackageInfo().apply { packageName = tvLauncher; applicationInfo = app })
        pm.addOrUpdateActivity(act)
        pm.addIntentFilterForActivity(ComponentName(tvLauncher, act.name), IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME); addCategory(Intent.CATEGORY_DEFAULT); priority = 2
        })
    }

    /** Fausse télé : accepte la clé de NixTV Home (après la question), applique `pm disable-user` / `pm enable`. */
    private fun fakeTv() {
        HomeTakeoverFlow.adbPort = server.localPort
        Thread {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                runCatching {
                    s.use {
                        val input = DataInputStream(s.getInputStream())
                        val out = s.getOutputStream()
                        fun send(m: AdbMessage) { out.write(m.encode()); out.flush() }
                        AdbMessage.read(input) // CNXN
                        send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, ByteArray(20)))
                        AdbMessage.read(input) // signature (clé inconnue)
                        send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, ByteArray(20) { 1 }))
                        val key = AdbMessage.read(input)
                        assertEquals(AdbMessage.AUTH_RSAPUBLICKEY, key.arg0)
                        send(AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, 4096, "device::\u0000".toByteArray()))
                        var id = 10
                        while (true) {
                            val m = runCatching { AdbMessage.read(input) }.getOrNull() ?: break
                            if (m.command != AdbMessage.OPEN) continue
                            val cmd = String(m.data).trimEnd('\u0000').removePrefix("shell:").substringBefore("; echo ")
                            commands += cmd
                            val answer = when {
                                cmd.startsWith("cmd package set-home-activity") -> "Success"
                                cmd == "pm disable-user --user 0 $tvLauncher" -> {
                                    ctx.packageManager.setApplicationEnabledSetting(tvLauncher, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER, 0)
                                    "Package $tvLauncher new state: disabled-user"
                                }
                                cmd == "pm enable $tvLauncher" -> {
                                    ctx.packageManager.setApplicationEnabledSetting(tvLauncher, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, 0)
                                    "Package $tvLauncher new state: enabled"
                                }
                                else -> "Error: inconnu"
                            }
                            val remote = id++
                            send(AdbMessage(AdbMessage.OKAY, remote, m.arg0))
                            send(AdbMessage(AdbMessage.WRTE, remote, m.arg0, "$answer\nNIXTV_FIN:0\n".toByteArray()))
                            AdbMessage.read(input) // OKAY
                            send(AdbMessage(AdbMessage.CLSE, remote, m.arg0))
                            AdbMessage.read(input) // CLSE
                        }
                    }
                }
            }
        }.start()
    }

    @Test fun aTvThatHangsUpIsTriedThreeTimesThenTheScreenSaysWhere() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        installGoogleHome()
        Prefs(ctx).homePromptAnswered = true
        Prefs(ctx).homePromptAdbOffered = true
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 1)
        HomeTakeoverFlow.adbPort = server.localPort
        var calls = 0
        Thread { while (!server.isClosed) runCatching { server.accept().use { DataInputStream(it.getInputStream()).let(AdbMessage::read) }; calls++ } }.start()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        controller.windowFocusChanged(true)
        settle(600)
        a.homePrompt.offer()
        settle(600)
        click(a, "Continuer")
        settle(12_000)
        val shown = texts(a.window.decorView).joinToString("\n")
        assertEquals(3, calls)
        assertTrue(shown, shown.contains("La connexion a été coupée"))
        assertTrue(shown, shown.contains("Détail : la télé a fermé la connexion (étape : attente de la télé ; aucune réponse)"))
        assertTrue(shown, shown.contains("Android "))
        controller.pause().stop().destroy()
    }

    @Test fun aGoogleHomePausedWithoutBeingNotedCanStillBeRestored() {
        installGoogleHome()
        assertTrue(DefaultHome.pausedHomes(ctx, emptyList()).isEmpty())
        ctx.packageManager.setApplicationEnabledSetting(tvLauncher, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER, 0)
        assertEquals(listOf(tvLauncher), DefaultHome.pausedHomes(ctx, emptyList()))
        assertEquals(listOf(tvLauncher), DefaultHome.pausedHomes(ctx, listOf(tvLauncher)))
        // Désactivé par le fabricant : jamais proposé.
        ctx.packageManager.setApplicationEnabledSetting(tvLauncher, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, 0)
        assertTrue(DefaultHome.pausedHomes(ctx, emptyList()).isEmpty())
    }

    @Test fun miBoxHomeIsTakenOverWithoutAComputerAndCanBeRestored() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        installGoogleHome()
        // NixTV Home avait déjà montré les commandes pour ordinateur (avant 1.0.22).
        Prefs(ctx).homePromptAnswered = true
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        assertEquals(tvLauncher, DefaultHome.resolvedHomePackage(a))
        assertEquals(DefaultHomePolicy.Route.ADB, DefaultHome.route(a))
        controller.windowFocusChanged(true)
        settle(3000)

        // Reproposé une fois au démarrage, avec les étapes depuis le début (options pour les développeurs encore cachées).
        var shown = texts(a.window.decorView).joinToString("\n")
        assertTrue(shown, shown.contains("Faire de NixTV Home l’écran d’accueil") && shown.contains("7 fois") && shown.contains("Débogage USB"))
        assertTrue(shown, shown.contains("Ouvrir les réglages de la télé"))

        // « Continuer » alors que rien n'écoute : le débogage n'est pas actif.
        HomeTakeoverFlow.adbPort = ServerSocket(0).use { it.localPort }
        click(a, "Continuer")
        settle(4000)
        shown = texts(a.window.decorView).joinToString("\n")
        assertTrue(shown, shown.contains("Le débogage USB n’est pas actif"))
        click(a, "Fermer")

        // Débogage activé : plus d'étapes, la télé pose la question, l'accueil de Google est mis en pause.
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 1)
        fakeTv()
        a.homePrompt.offer()
        settle(600)
        shown = texts(a.window.decorView).joinToString("\n")
        assertTrue(shown, shown.contains("Le débogage USB est activé") && !shown.contains("7 fois"))
        click(a, "Continuer")
        settle(6000)
        shown = texts(a.window.decorView).joinToString("\n")
        assertTrue(shown, shown.contains("C’est fait"))
        assertEquals(a.packageName, DefaultHome.resolvedHomePackage(a))
        assertEquals(listOf(tvLauncher), Prefs(ctx).pausedHomes)
        assertTrue(commands.toString(), commands.first().startsWith("cmd package set-home-activity ${a.packageName}/com.auratv.launcher.ui.MainActivity"))
        click(a, "OK")

        // Plus jamais reproposé au démarrage.
        controller.pause().stop()
        controller.restart().start().resume()
        controller.windowFocusChanged(true)
        settle(3000)
        assertTrue(texts(a.window.decorView).none { it.contains("Faire de NixTV Home l’écran d’accueil") })

        // Paramètres → Système → « Remettre l'accueil de la télé ».
        a.homePrompt.takeover.explainRestore()
        settle(600)
        click(a, "Continuer")
        settle(6000)
        shown = texts(a.window.decorView).joinToString("\n")
        assertTrue(shown, shown.contains("L’accueil de la télé est rallumé"))
        assertEquals(tvLauncher, DefaultHome.resolvedHomePackage(a))
        assertTrue(Prefs(ctx).pausedHomes.isEmpty())
        controller.pause().stop().destroy()
    }
}
