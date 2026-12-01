package com.auratv.launcher.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import com.auratv.launcher.settings.BackupFiles
import com.auratv.launcher.util.Bg
import org.json.JSONObject
import java.io.File

/** Settings backup and restore: a USB drive, the system file picker, or a file on this TV. */
internal class BackupFlow(private val a: MainActivity) {
    private var pendingPermission: (() -> Unit)? = null

    /** Only the backup in /sdcard/AuraTV needs storage access, on Android 9 and older. */
    private fun storagePermissions() = arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)

    private fun hasStorage(): Boolean = Build.VERSION.SDK_INT < 23 ||
        storagePermissions().all { a.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun withStoragePermission(then: () -> Unit) {
        if (hasStorage()) { then(); return }
        pendingPermission = then
        if (Build.VERSION.SDK_INT >= 23) a.requestPermissions(storagePermissions(), REQ_STORAGE)
    }

    /** The activity forwards its permission results; false when [requestCode] isn't this flow's. */
    fun onPermissionResult(requestCode: Int, grantResults: IntArray): Boolean {
        if (requestCode != REQ_STORAGE) return false
        val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        val p = pendingPermission
        pendingPermission = null
        if (ok) p?.invoke() else a.toast("L’accès au stockage est nécessaire pour la sauvegarde")
        return true
    }

    fun backupFile(): File {
        if (Build.VERSION.SDK_INT <= 28) {
            @Suppress("DEPRECATION")
            return File(File(Environment.getExternalStorageDirectory(), "AuraTV"), "aura-backup.json")
        }
        return File(a.getExternalFilesDir(null) ?: a.filesDir, "aura-backup.json")
    }

    fun transfer(file: File, export: Boolean) {
        val transfer = {
            if (export) write(file.path) { BackupFiles.write(file, it) }
            else read { android.util.AtomicFile(file).openRead().use(BackupFiles::read) }
        }
        if (file == backupFile() && Build.VERSION.SDK_INT <= 28) withStoragePermission(transfer)
        else transfer()
    }

    /** The system file picker for a backup, or null when this TV has none. */
    fun documentIntent(export: Boolean): Intent? {
        val intent = Intent(if (export) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
        if (export) {
            intent.type = "application/json"
            intent.putExtra(Intent.EXTRA_TITLE, BackupFiles.NAME)
        } else intent.type = "*/*"
        val handlers = a.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.distinct().filterNot { it == "com.google.android.tv.frameworkpackagestubs" }
        if (handlers.isEmpty()) return null
        return if (handlers.size == 1) intent.setPackage(handlers.first()) else intent
    }

    fun pickDocument(intent: Intent, export: Boolean) {
        try {
            @Suppress("DEPRECATION")
            a.startActivityForResult(intent, if (export) REQ_EXPORT else REQ_IMPORT)
        } catch (_: RuntimeException) { a.toast("Sélecteur de fichiers indisponible. Utilisez une clé USB branchée.") }
    }

    /** The file picker's answer, forwarded by the activity. */
    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK || requestCode !in setOf(REQ_EXPORT, REQ_IMPORT) || a.family.active) return
        val uri = data?.data?.takeIf { it.scheme == "content" } ?: return
        if (requestCode == REQ_EXPORT) write("selected file") { json ->
            val output = a.contentResolver.openOutputStream(uri, "wt") ?: error("Impossible d’ouvrir le fichier")
            output.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        } else a.withSettingsAccess {
            read { a.contentResolver.openInputStream(uri)?.use(BackupFiles::read) ?: error("Impossible d’ouvrir le fichier") }
        }
    }

    private fun write(destination: String, write: (String) -> Unit) {
        val json = a.prefs.toJson().toString(2)
        Bg.apps.execute {
            val result = runCatching { write(json) }
            Bg.main.post { a.toast(if (result.isSuccess) "Enregistré dans $destination" else "Échec de la sauvegarde : ${result.exceptionOrNull()?.message}") }
        }
    }

    private fun read(read: () -> JSONObject) {
        Bg.apps.execute {
            val result = runCatching { read() }
            Bg.main.post {
                if (a.isFinishing || a.isDestroyed || a.family.active) return@post
                try {
                    val json = result.getOrThrow()
                    require(json.optString("format") == "aura-tv-backup" && json.has("values")) { "Sauvegarde NixTV Home invalide" }
                    a.openOverlay(ConfirmOverlay(a, "Restaurer les réglages ?", "Remplacer les réglages actuels du lanceur par cette sauvegarde ?",
                        listOf("Restaurer" to {
                            try {
                                val count = a.prefs.restoreJson(json)
                                a.reloadEverything()
                                a.toast("$count réglages restaurés")
                            } catch (e: Exception) { a.toast(e.message ?: "Sauvegarde invalide") }
                        }, "Annuler" to {})))
                } catch (e: Exception) { a.toast(e.message ?: "Impossible de lire la sauvegarde") }
            }
        }
    }

    private companion object {
        const val REQ_STORAGE = 7
        const val REQ_EXPORT = 10
        const val REQ_IMPORT = 11
    }
}
