package com.auratv.launcher.nixtv

import android.content.Context
import android.content.Intent
import android.util.Log

/** Ouvre une chaîne, un film ou un match directement dans NixTV (intent explicite). */
object NixTvLauncher {
    private const val TAG = "NixTvLauncher"

    fun isInstalled(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(NixTvContract.PACKAGE, 0); true
    } catch (_: Exception) { false }

    /** L'intent d'ouverture, ou null si NixTV n'est pas installé. */
    fun intentFor(ctx: Context, item: NixItem): Intent? {
        val pm = ctx.packageManager
        val base = try {
            pm.getLeanbackLaunchIntentForPackage(NixTvContract.PACKAGE) ?: pm.getLaunchIntentForPackage(NixTvContract.PACKAGE)
        } catch (_: Exception) { null } ?: return null
        return Intent(base).apply {
            `package` = NixTvContract.PACKAGE
            putExtra(NixTvContract.EXTRA_OPEN_KIND, item.kind)
            putExtra(NixTvContract.EXTRA_OPEN_TARGET, item.target)
            putExtra(NixTvContract.EXTRA_FROM, ctx.packageName)
            // NixTV déjà ouvert : la demande arrive dans onNewIntent au lieu d'être ignorée.
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
    }

    fun open(ctx: Context, item: NixItem): Boolean {
        val i = intentFor(ctx, item) ?: return false
        return try { ctx.startActivity(i); true } catch (e: Exception) {
            Log.w(TAG, "ouverture impossible: ${e.javaClass.simpleName}")
            false
        }
    }
}
