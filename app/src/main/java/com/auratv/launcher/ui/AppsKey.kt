package com.auratv.launcher.ui

import android.os.Build
import android.view.KeyEvent

/** The remote's "Apps" button (standard key, or the one TCL remotes send): it opens "Toutes les applis". */
internal object AppsKey {
    private const val TCL_APPS = 4082

    fun matches(code: Int): Boolean = code == KeyEvent.KEYCODE_ALL_APPS ||
        (code == TCL_APPS && Build.MODEL == "UnionTV" && Build.MANUFACTURER.equals("TCL", true))
}
