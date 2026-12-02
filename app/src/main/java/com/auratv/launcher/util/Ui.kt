package com.auratv.launcher.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.TypedValue
import android.widget.TextView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

/** Display density, initialised once in [com.auratv.launcher.AuraApp]. */
object Dp {
    var density = 2f
    fun init(ctx: Context) {
        density = ctx.resources.displayMetrics.density
    }
}

val Int.dp: Int get() = (this * Dp.density + 0.5f).toInt()
val Float.dp: Float get() = this * Dp.density

/**
 * "mercredi 2 décembre": NixTV Home is in French whatever the TV's language. TextClock follows the
 * system language (Android resets the app's default locale), so dates are formatted here instead.
 */
fun frenchDate(pattern: String, now: Long = System.currentTimeMillis()): String =
    java.text.SimpleDateFormat(pattern, java.util.Locale.FRANCE).format(java.util.Date(now))

/** Calendar days from [now] to [ms] in the TV's time zone: 0 = today, 1 = tomorrow, -1 = yesterday. */
fun calendarDaysBetween(now: Long, ms: Long): Int {
    fun noon(t: Long) = java.util.Calendar.getInstance().apply {
        timeInMillis = t
        set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    return Math.round((noon(ms) - noon(now)) / 86_400_000.0).toInt()
}

/** "aujourd'hui à 08:12", "hier à 08:12" or "le 28 nov. à 08:12". */
fun frenchWhen(ms: Long, now: Long = System.currentTimeMillis()): String {
    val time = frenchDate("HH:mm", ms)
    return when (calendarDaysBetween(now, ms)) {
        0 -> "aujourd’hui à $time"
        -1 -> "hier à $time"
        else -> "le ${frenchDate("d MMM", ms)} à $time"
    }
}

/** TV text is laid out in dp (not sp) so a large system font scale can't break the 10-foot layout. */
fun TextView.sizeDp(v: Float) = setTextSize(TypedValue.COMPLEX_UNIT_DIP, v)

/**
 * Background work. Two single-thread executors at background priority so that disk/package
 * work can never compete with the UI thread or the RenderThread for the Fire TV's small CPU.
 */
object Bg {
    val main = Handler(Looper.getMainLooper())

    /** Package scans, tile rendering, settings backup. */
    val apps: ExecutorService = Executors.newSingleThreadExecutor(factory("aura-apps"))

    /** Wallpaper decoding (kept separate so a slow tile render never delays a wallpaper). */
    val decode: ExecutorService = Executors.newSingleThreadExecutor(factory("aura-decode"))

    /** Network (weather, updates): a slow connection never holds up tiles or wallpapers. */
    val net: ExecutorService = Executors.newSingleThreadExecutor(factory("aura-net"))

    /**
     * NixTV's rows: read beside the app scan and the tiles, not after them, so the channels are the
     * first thing on screen even while NixTV (or the tile cache) is still starting up.
     */
    val nix: ExecutorService = Executors.newSingleThreadExecutor(factory("aura-nixtv"))

    private fun factory(name: String) = ThreadFactory { r ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }, name)
    }
}
