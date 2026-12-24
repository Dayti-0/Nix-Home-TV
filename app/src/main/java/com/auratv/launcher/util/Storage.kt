package com.auratv.launcher.util

import android.os.Environment
import android.os.StatFs

/** La place de la télé pour les applis et leurs données (mémoire interne, en octets). */
class Storage(val free: Long, val total: Long) {

    /** En dessous, Android refuse vite les mises à jour d'applis, celles de NixTV comprises. */
    val low get() = free < LOW_BYTES

    /** « 1,2 Go sur 5,1 Go » */
    val label get() = "${frenchSize(free)} sur ${frenchSize(total)}"

    companion object {
        const val LOW_BYTES = 500_000_000L

        fun read(): Storage? = try {
            StatFs(Environment.getDataDirectory().path).let { Storage(it.availableBytes, it.totalBytes) }.takeIf { it.total > 0 }
        } catch (_: IllegalArgumentException) { null }
    }
}

/** « 640 Mo », « 1,2 Go », « 23 Go » : arrondi vers le bas, comme il faut pour une place qui reste. */
fun frenchSize(bytes: Long): String = when {
    bytes >= 10_000_000_000L -> "${bytes / 1_000_000_000L} Go"
    bytes >= 1_000_000_000L -> "${bytes / 1_000_000_000L},${bytes / 100_000_000L % 10} Go"
    else -> "${bytes.coerceAtLeast(0L) / 1_000_000L} Mo"
}
