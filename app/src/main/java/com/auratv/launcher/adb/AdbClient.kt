package com.auratv.launcher.adb

import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Connexion de NixTV Home au débogage de sa propre télé (« Débogage USB », qui écoute aussi sur le port 5555 de la
 * télé) : ce que fait `adb` depuis un ordinateur, sans ordinateur. Protocole d'adb : connexion (CNXN), signature du jeton
 * de la télé (AUTH), sinon envoi de la clé publique, qui fait afficher « Autoriser le débogage USB ? » ; puis une commande
 * par flux « shell: » (OPEN, WRTE, OKAY, CLSE).
 *
 * Tout est bloquant : à appeler hors du fil principal. [close] interrompt une attente (bouton « Annuler »).
 */
class AdbClient(
    private val key: AdbKey,
    private val host: String = "127.0.0.1",
    private val port: Int = 5555,
    /** Nom montré par la télé avec la clé. */
    private val name: String = "NixTV Home",
    private val connectTimeoutMs: Int = 3_000,
    private val readTimeoutMs: Int = 10_000,
    /** Temps laissé pour répondre à la question de la télé. */
    private val authTimeoutMs: Int = 90_000,
) : Closeable {

    /** Pourquoi la connexion n'a pas abouti. */
    class Failure(val reason: Reason, message: String? = null, cause: Throwable? = null) : IOException(message ?: reason.name, cause)

    enum class Reason {
        /** Rien n'écoute : le débogage n'est pas activé (ou pas sur le réseau). */
        NOT_ENABLED,
        /** La télé n'a pas autorisé la clé (refus, ou pas de réponse à temps). */
        NOT_AUTHORIZED,
        /** La télé demande une connexion chiffrée (débogage sans fil avec association) : pas prise en charge. */
        TLS_REQUIRED,
        /** Connexion coupée ou réponse inattendue. */
        BROKEN,
    }

    /** Résultat d'une commande : sa sortie et son code de fin (`null` s'il n'a pas pu être lu). */
    data class Result(val output: String, val exitCode: Int?) {
        val ok: Boolean get() = exitCode == 0
    }

    @Volatile private var socket: Socket? = null
    private lateinit var input: DataInputStream
    private lateinit var output: OutputStream
    private var nextLocalId = 1

    /**
     * Se connecte et s'authentifie. [onAuthorizationAsked] : la télé va afficher « Autoriser le débogage USB ? »
     * (première fois, ou clé pas gardée).
     */
    fun connect(onAuthorizationAsked: () -> Unit = {}) {
        val s = Socket()
        socket = s
        try {
            s.connect(InetSocketAddress(host, port), connectTimeoutMs)
        } catch (e: ConnectException) {
            throw Failure(Reason.NOT_ENABLED, cause = e)
        } catch (e: SocketTimeoutException) {
            throw Failure(Reason.NOT_ENABLED, cause = e)
        } catch (e: IOException) {
            if (socket == null) throw Failure(Reason.BROKEN, "annulé", e)
            throw Failure(Reason.NOT_ENABLED, cause = e)
        }
        s.tcpNoDelay = true
        s.soTimeout = readTimeoutMs
        input = DataInputStream(s.getInputStream().buffered())
        output = s.getOutputStream()
        send(AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, AdbMessage.MAX_PAYLOAD, "host::\u0000".toByteArray()))
        var signed = false
        var keySent = false
        while (true) {
            val m = try {
                read()
            } catch (e: SocketTimeoutException) {
                throw Failure(if (keySent) Reason.NOT_AUTHORIZED else Reason.BROKEN, cause = e)
            } catch (e: IOException) {
                // La télé ferme la connexion quand la question est refusée.
                throw Failure(if (keySent) Reason.NOT_AUTHORIZED else Reason.BROKEN, cause = e)
            }
            when (m.command) {
                AdbMessage.CNXN -> return
                AdbMessage.STLS -> throw Failure(Reason.TLS_REQUIRED)
                AdbMessage.AUTH -> {
                    if (m.arg0 != AdbMessage.AUTH_TOKEN) throw Failure(Reason.BROKEN, "AUTH ${m.arg0}")
                    when {
                        !signed -> {
                            signed = true
                            send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_SIGNATURE, 0, key.sign(m.data)))
                        }
                        !keySent -> {
                            keySent = true
                            send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_RSAPUBLICKEY, 0, key.androidPublicKey(name)))
                            s.soTimeout = authTimeoutMs
                            onAuthorizationAsked()
                        }
                        else -> throw Failure(Reason.NOT_AUTHORIZED)
                    }
                }
                else -> Unit // rien d'autre n'est attendu avant la connexion
            }
        }
    }

    /**
     * Lance [command] dans le shell de la télé et rend sa sortie et son code de fin (ajouté par un `echo` après la
     * commande : le shell d'adb sans « shell_v2 » ne le donne pas).
     */
    fun shell(command: String): Result {
        socket?.soTimeout = readTimeoutMs
        val local = nextLocalId++
        send(AdbMessage(AdbMessage.OPEN, local, 0, "shell:$command; echo $EXIT_MARK\$?\u0000".toByteArray(Charsets.UTF_8)))
        var remote = 0
        val text = StringBuilder()
        while (true) {
            val m = try { read() } catch (e: IOException) { throw Failure(Reason.BROKEN, cause = e) }
            if (m.arg1 != local) continue
            when (m.command) {
                AdbMessage.OKAY -> remote = m.arg0
                AdbMessage.WRTE -> {
                    text.append(String(m.data, Charsets.UTF_8))
                    send(AdbMessage(AdbMessage.OKAY, local, m.arg0))
                }
                AdbMessage.CLSE -> {
                    if (remote != 0) runCatching { send(AdbMessage(AdbMessage.CLSE, local, remote)) }
                    break
                }
            }
        }
        val all = text.toString()
        val at = all.lastIndexOf(EXIT_MARK)
        if (at < 0) return Result(all.trim(), null)
        val code = all.substring(at + EXIT_MARK.length).trim().takeWhile { it.isDigit() }.toIntOrNull()
        return Result(all.substring(0, at).trim(), code)
    }

    override fun close() {
        val s = socket
        socket = null
        runCatching { s?.close() }
    }

    private fun send(m: AdbMessage) {
        output.write(m.encode())
        output.flush()
    }

    private fun read(): AdbMessage = AdbMessage.read(input)

    private companion object {
        const val EXIT_MARK = "NIXTV_FIN:"
    }
}

/** Un message du protocole d'adb : en-tête de 24 octets (six entiers petit-boutistes) suivi des données. */
class AdbMessage(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray = ByteArray(0)) {

    fun encode(): ByteArray {
        val out = ByteArray(HEADER + data.size)
        fun put(at: Int, v: Int) { for (i in 0 until 4) out[at + i] = (v ushr (8 * i)).toByte() }
        put(0, command)
        put(4, arg0)
        put(8, arg1)
        put(12, data.size)
        put(16, checksum(data))
        put(20, command.inv())
        data.copyInto(out, HEADER)
        return out
    }

    companion object {
        const val CNXN = 0x4e584e43
        const val AUTH = 0x48545541
        const val OPEN = 0x4e45504f
        const val OKAY = 0x59414b4f
        const val CLSE = 0x45534c43
        const val WRTE = 0x45545257
        const val STLS = 0x534c5453

        const val AUTH_TOKEN = 1
        const val AUTH_SIGNATURE = 2
        const val AUTH_RSAPUBLICKEY = 3

        /** Version du protocole qui permet de ne plus vérifier la somme de contrôle (elle est quand même envoyée). */
        const val VERSION = 0x01000001
        const val MAX_PAYLOAD = 256 * 1024
        private const val HEADER = 24
        private const val MAX_READ = 1024 * 1024

        fun checksum(data: ByteArray): Int = data.sumOf { it.toInt() and 0xff }

        fun read(input: DataInputStream): AdbMessage {
            val head = ByteArray(HEADER)
            input.readFully(head)
            fun int(at: Int) = (0 until 4).fold(0) { acc, i -> acc or ((head[at + i].toInt() and 0xff) shl (8 * i)) }
            val command = int(0)
            val length = int(12)
            if (int(20) != command.inv()) throw IOException("en-tête adb invalide")
            if (length < 0 || length > MAX_READ) throw IOException("message adb trop long")
            val data = ByteArray(length)
            input.readFully(data)
            return AdbMessage(command, int(4), int(8), data)
        }
    }
}
