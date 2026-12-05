package com.auratv.launcher

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.PersistableBundle
import com.auratv.launcher.update.AutoUpdate
import com.auratv.launcher.update.CrashGuard
import com.auratv.launcher.update.RescueStatusReceiver
import com.auratv.launcher.update.RescueUpdateJob
import com.auratv.launcher.update.UpdateReceiver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Le filet de sécurité des mises à jour : plantage noté, recherche de secours, confirmation. */
@RunWith(RobolectricTestRunner::class)
// 28 : la télé TCL UnionTV (Android TV 9) ; 34 : les télés récentes.
@Config(sdk = [28, 34], application = android.app.Application::class)
class CrashGuardTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val original = Thread.getDefaultUncaughtExceptionHandler()

    @After fun restore() = Thread.setDefaultUncaughtExceptionHandler(original)

    private fun jobs() = (ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler).allPendingJobs

    @Test fun aCrashIsWrittenDownThenAndroidHandlesItAsUsual() {
        val seen = ArrayList<Throwable>()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> seen += e }
        CrashGuard.install(ctx)
        CrashGuard.install(ctx) // un second appel ne double pas le gestionnaire
        val boom = IllegalStateException("boom")
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), boom)

        assertEquals("Android reçoit le plantage une seule fois", listOf<Throwable>(boom), seen)
        val crash = CrashGuard.last(ctx)
        assertNotNull(crash)
        assertEquals(BuildConfig.VERSION_NAME, crash!!.version)
        assertTrue(crash.cause, crash.cause.startsWith("IllegalStateException · "))
        assertTrue("noté à l'instant", System.currentTimeMillis() - crash.at in 0..60_000)
        val job = jobs().single { it.id == CrashGuard.JOB_ID }
        assertEquals(RescueUpdateJob::class.java.name, job.service.className)
    }

    @Test fun aRescueAlreadyWaitingOrRunningIsNotRestarted() {
        val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        js.schedule(JobInfo.Builder(CrashGuard.JOB_ID, ComponentName(ctx, RescueUpdateJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setExtras(PersistableBundle().apply { putString("marque", "premier plantage") })
            .build())
        CrashGuard.scheduleRescue(ctx) // plantage suivant, la recherche du premier attend ou tourne
        assertEquals("premier plantage", jobs().single { it.id == CrashGuard.JOB_ID }.extras.getString("marque"))
    }

    @Test fun theCauseIsTheOriginalErrorAndTheFirstPlaceInNixTvHome() {
        fun at(cls: String, method: String, line: Int) = StackTraceElement(cls, method, "F.kt", line)
        val root = NullPointerException().apply {
            stackTrace = arrayOf(at("android.view.View", "draw", 1), at("com.auratv.launcher.ui.TileView", "onDraw", 42))
        }
        val wrapped = RuntimeException("wrapper", root).apply { stackTrace = arrayOf(at("android.app.ActivityThread", "main", 7)) }
        assertEquals("NullPointerException · ui.TileView.onDraw:42", CrashGuard.cause(wrapped))
        // Version publiée : noms raccourcis par R8, gardés tels quels (table de correspondance).
        val shrunk = IllegalArgumentException().apply { stackTrace = arrayOf(at("java.util.ArrayList", "get", 3), at("a.b", "c", 9)) }
        assertEquals("IllegalArgumentException · a.b.c:9", CrashGuard.cause(shrunk))
    }

    @Test fun nothingWrittenMeansNoCrashToShow() {
        assertNull(CrashGuard.last(ctx))
    }

    @Test fun aCrashOfAnEarlierVersionIsNoLongerShown() {
        CrashGuard.record(ctx, IllegalStateException(), version = "1.0.18")
        assertEquals("1.0.18", CrashGuard.last(ctx)?.version)
        assertNull("version corrigée installée : l'ancien plantage n'est plus montré", CrashGuard.lastOfThisVersion(ctx))
        CrashGuard.record(ctx, IllegalStateException())
        assertEquals(BuildConfig.VERSION_NAME, CrashGuard.lastOfThisVersion(ctx)?.version)
    }

    @Test fun oneRescueSearchPerHalfHourAtMost() {
        val t = 1_800_000_000_000L
        assertTrue(CrashGuard.takeRescueTurn(ctx, t))
        assertFalse("plantages en série : GitHub n'est pas interrogé à chaque fois", CrashGuard.takeRescueTurn(ctx, t + 60_000))
        assertTrue(CrashGuard.takeRescueTurn(ctx, t + CrashGuard.RESCUE_EVERY_MS))
    }

    @Test fun rescueDoesNothingInATestBuild() {
        AutoUpdate.rescue(ctx) // version de test : jamais de réseau ni d'installation
        assertTrue(jobs().isEmpty())
    }

    @Test fun theRescueWorksOutsideTheHomeProcess() {
        val pm = ctx.packageManager
        fun process(c: Class<*>, receiver: Boolean = true) = ComponentName(ctx, c).let {
            if (receiver) pm.getReceiverInfo(it, 0).processName else pm.getServiceInfo(it, 0).processName
        }
        // L'accueil plante peut-être dès son lancement : la recherche et la réponse de l'installateur
        // (qui montre la confirmation sur Android 9) passent par le petit processus « :redirect ».
        assertEquals("${ctx.packageName}:redirect", process(RescueUpdateJob::class.java, receiver = false))
        assertEquals("${ctx.packageName}:redirect", process(RescueStatusReceiver::class.java))
        // Mise à jour ordinaire : réponse à l'accueil, qui garde la confirmation jusqu'à son affichage.
        assertEquals(ctx.packageName, process(UpdateReceiver::class.java))
    }

    private fun pendingConfirmation(rescue: Boolean): Intent {
        val confirm = Intent("android.content.pm.action.CONFIRM_INSTALL")
        AutoUpdate.onStatus(ctx, Intent()
            .putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
            .putExtra(Intent.EXTRA_INTENT, confirm)
            .putExtra(AutoUpdate.EXTRA_VERSION, "9.9.9")
            .putExtra(AutoUpdate.EXTRA_RESCUE, rescue))
        return confirm
    }

    @Test fun androidsConfirmationWaitsForHomeExceptAfterACrash() {
        AutoUpdate.onHomePaused()
        pendingConfirmation(rescue = false)
        assertNull("recherche ordinaire : la confirmation attend l'accueil", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
        AutoUpdate.onHomeResumed(ctx)
        assertEquals("android.content.pm.action.CONFIRM_INSTALL", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity?.action)
        AutoUpdate.onHomePaused()

        val confirm = pendingConfirmation(rescue = true)
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals("secours : montrée tout de suite, sans attendre l’accueil qui plante", confirm.action, started?.action)
    }
}
