package com.auratv.launcher.util

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

/** Suffixe du fichier provisoire de [replaceSafely]. */
const val PARTIAL_SUFFIX = ".part"

/**
 * Remplace le contenu du fichier d'un seul coup : tout est écrit à côté, puis renommé. Une télé éteinte à la prise
 * au milieu garde l'ancien fichier entier, jamais une moitié du nouveau. Lève une exception si l'écriture échoue.
 */
fun File.replaceSafely(write: (OutputStream) -> Unit) {
    val part = File(path + PARTIAL_SUFFIX)
    try {
        FileOutputStream(part).use { out ->
            write(out)
            out.flush()
            out.fd.sync()
        }
        if (!part.renameTo(this)) throw IOException("écriture impossible : $name")
    } finally {
        part.delete() // déjà renommé si tout s'est bien passé
    }
}
