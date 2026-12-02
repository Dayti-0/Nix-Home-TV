package com.auratv.launcher.nixtv

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/** Faux NixTV dont les chaînes changent pendant le test (favori retiré, nouveau programme). */
class MutableNixProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        val c = NixTvContract
        return when (uri.lastPathSegment) {
            c.PATH_INFO -> MatrixCursor(arrayOf(c.COL_VERSION)).apply { addRow(arrayOf<Any>(2)) }
            c.PATH_CHANNELS -> {
                reads++
                MatrixCursor(arrayOf(c.COL_ID, c.COL_KIND, c.COL_TITLE, c.COL_SUBTITLE, c.COL_START, c.COL_END, c.COL_TARGET))
                    .apply { channels.forEach { addRow(it) } }
            }
            else -> MatrixCursor(arrayOf(c.COL_TITLE, c.COL_TARGET))
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        @Volatile var channels: List<Array<Any?>> = emptyList()
        /** Lectures de la rangée des chaînes. */
        @Volatile var reads = 0

        fun channel(name: String, programme: String, start: Long, end: Long): Array<Any?> =
            arrayOf(1L, NixTvContract.KIND_CHANNEL, name, programme, start, end, "chaine:1")
    }
}
