package com.auratv.launcher.ui

import android.os.Build
import android.view.KeyEvent

/**
 * The remote's "Apps" button (standard key, or the one TCL remotes send): it opens "Toutes les applis".
 *
 * On Android TV the system keeps KEYCODE_ALL_APPS for itself and sends ACTION_ALL_APPS to the *system*
 * Home app (seen on Android TV 14: `START {act=ALL_APPS pkg=com.android.tv.settings}`, refused there
 * once Google's launcher is disabled). That key only reaches NixTV Home where the firmware passes it
 * on; TCL's own key (4082) always does, and an ACTION_ALL_APPS sent to NixTV Home opens its list.
 */
internal object AppsKey {
    private const val TCL_APPS = 4082

    // KEYCODE_ALL_APPS (API 28) is a compile-time constant: older TVs simply never send it.
    @android.annotation.SuppressLint("InlinedApi")
    fun matches(code: Int): Boolean = code == KeyEvent.KEYCODE_ALL_APPS ||
        (code == TCL_APPS && Build.MODEL == "UnionTV" && Build.MANUFACTURER.equals("TCL", true))
}
