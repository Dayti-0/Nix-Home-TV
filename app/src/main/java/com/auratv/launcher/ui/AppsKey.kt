package com.auratv.launcher.ui

import android.os.Build
import android.view.KeyEvent

/** The remote's "Apps" button (standard key, or the one TCL remotes send): it opens "Toutes les applis". */
internal object AppsKey {
    private const val TCL_APPS = 4082

    // KEYCODE_ALL_APPS (API 28) is a compile-time constant: older TVs simply never send it.
    @android.annotation.SuppressLint("InlinedApi")
    fun matches(code: Int): Boolean = code == KeyEvent.KEYCODE_ALL_APPS ||
        (code == TCL_APPS && Build.MODEL == "UnionTV" && Build.MANUFACTURER.equals("TCL", true))
}
