package com.auratv.launcher.adb

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.DataInputStream
import java.math.BigInteger
import java.net.ServerSocket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPrivateKey
import java.security.spec.RSAPublicKeySpec
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Le client adb de NixTV Home face à une fausse télé : signature du jeton, envoi de la clé quand elle n'est pas connue
 * (question « Autoriser le débogage USB ? »), commandes du shell, et chaque façon d'échouer.
 */
class AdbClientTest {
    private val key = AdbKey.of(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private as RSAPrivateCrtKey)
    private val server = ServerSocket(0)
    private val commands = CopyOnWriteArrayList<String>()

    @After fun stop() { server.close() }

    private fun Int.le() = ByteArray(4) { i -> (this ushr (8 * i)).toByte() }

    /** Clé publique lue au format d'Android, comme le fait adbd. */
    private fun parseAndroidKey(text: ByteArray): Pair<BigInteger, BigInteger> {
        val s = String(text, Charsets.UTF_8).trimEnd('\u0000')
        val raw = java.util.Base64.getDecoder().decode(s.substringBefore(' '))
        assertEquals(524, raw.size)
        fun int(at: Int) = (0 until 4).fold(0L) { acc, i -> acc or ((raw[at + i].toLong() and 0xff) shl (8 * i)) }
        assertEquals(64L, int(0))
        val n = BigInteger(1, raw.copyOfRange(8, 264).reversedArray())
        val rr = BigInteger(1, raw.copyOfRange(264, 520).reversedArray())
        val n0inv = int(4)
        // n0inv = -1/n mod 2^32, rr = 2^4096 mod n : ce que vérifie adbd (mincrypt).
        assertEquals(BigInteger.ONE.shiftLeft(32).subtract(BigInteger.ONE), BigInteger.valueOf(n0inv).multiply(n).mod(BigInteger.ONE.shiftLeft(32)))
        assertEquals(BigInteger.ONE.shiftLeft(4096).mod(n), rr)
        assertEquals("NixTV Home", s.substringAfter(' '))
        return n to BigInteger.valueOf(int(520))
    }

    private fun verifies(n: BigInteger, e: BigInteger, token: ByteArray, signature: ByteArray): Boolean {
        val pub = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n, e))
        val prefix = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)
        return Signature.getInstance("NONEwithRSA").run { initVerify(pub); update(prefix + token); verify(signature) }
    }

    /**
     * Fausse télé : [known] clés déjà autorisées ; [accept] réponse à la question ; [tls] demande le chiffrement.
     */
    private fun fakeTv(known: MutableList<BigInteger>, accept: Boolean = true, tls: Boolean = false, answer: (String) -> String = { "" }) {
        Thread {
            runCatching {
                server.accept().use { s ->
                    val input = DataInputStream(s.getInputStream())
                    val out = s.getOutputStream()
                    fun send(m: AdbMessage) { out.write(m.encode()); out.flush() }
                    val cnxn = AdbMessage.read(input)
                    assertEquals(AdbMessage.CNXN, cnxn.command)
                    if (tls) { send(AdbMessage(AdbMessage.STLS, 0x01000000, 0)); return@use }
                    var token = ByteArray(20) { (it * 7).toByte() }
                    send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, token))
                    while (true) {
                        val m = AdbMessage.read(input)
                        assertEquals(AdbMessage.AUTH, m.command)
                        if (m.arg0 == AdbMessage.AUTH_SIGNATURE) {
                            if (known.any { verifies(it, BigInteger.valueOf(65537), token, m.data) }) break
                            token = ByteArray(20) { (it * 13 + 1).toByte() }
                            send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, token))
                        } else {
                            assertEquals(AdbMessage.AUTH_RSAPUBLICKEY, m.arg0)
                            val (n, _) = parseAndroidKey(m.data)
                            if (!accept) return@use // la télé ferme la connexion
                            known += n
                            break
                        }
                    }
                    send(AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, 4096, "device::\u0000".toByteArray()))
                    var remote = 100
                    while (true) {
                        val m = runCatching { AdbMessage.read(input) }.getOrNull() ?: break
                        if (m.command != AdbMessage.OPEN) continue
                        val cmd = String(m.data, Charsets.UTF_8).trimEnd('\u0000').removePrefix("shell:")
                        commands += cmd
                        val id = remote++
                        send(AdbMessage(AdbMessage.OKAY, id, m.arg0))
                        val real = cmd.substringBefore("; echo NIXTV_FIN:")
                        val text = answer(real)
                        // Sortie en deux morceaux, comme une vraie télé peut le faire.
                        val bytes = (text + "\nNIXTV_FIN:" + (if (text.startsWith("Error")) 1 else 0) + "\n").toByteArray()
                        for (part in listOf(bytes.copyOfRange(0, bytes.size / 2), bytes.copyOfRange(bytes.size / 2, bytes.size))) {
                            send(AdbMessage(AdbMessage.WRTE, id, m.arg0, part))
                            val ok = AdbMessage.read(input)
                            assertEquals(AdbMessage.OKAY, ok.command)
                        }
                        send(AdbMessage(AdbMessage.CLSE, id, m.arg0))
                        assertEquals(AdbMessage.CLSE, AdbMessage.read(input).command)
                    }
                }
            }
        }.start()
    }

    private fun client(authTimeoutMs: Int = 5_000) = AdbClient(key, port = server.localPort, authTimeoutMs = authTimeoutMs)

    @Test fun anUnknownKeyIsSentForTheTvToAskThenCommandsRun() {
        val known = CopyOnWriteArrayList<BigInteger>()
        fakeTv(known) { cmd -> if (cmd.startsWith("cmd package set-home-activity")) "Success" else "Error: inconnu" }
        var asked = false
        client().use { c ->
            c.connect { asked = true }
            assertTrue("la télé a posé la question", asked)
            val r = c.shell("cmd package set-home-activity tv.nixtv.launcher/com.auratv.launcher.ui.MainActivity")
            assertEquals("Success", r.output)
            assertEquals(0, r.exitCode)
            val bad = c.shell("pm nimporte")
            assertEquals(1, bad.exitCode)
        }
        assertEquals(key.modulus, known.single())
        assertEquals(listOf("cmd package set-home-activity tv.nixtv.launcher/com.auratv.launcher.ui.MainActivity", "pm nimporte"),
            commands.map { it.substringBefore("; echo NIXTV_FIN:") })
    }

    @Test fun aKnownKeyConnectsWithoutAsking() {
        fakeTv(CopyOnWriteArrayList(listOf(key.modulus)))
        var asked = false
        client().use { c -> c.connect { asked = true } }
        assertTrue("pas de question pour une clé déjà autorisée", !asked)
    }

    @Test fun aRefusedQuestionIsReported() {
        fakeTv(CopyOnWriteArrayList(), accept = false)
        try {
            client().use { it.connect() }
            fail("connexion acceptée")
        } catch (e: AdbClient.Failure) {
            assertEquals(AdbClient.Reason.NOT_AUTHORIZED, e.reason)
        }
    }

    @Test fun debuggingOffMeansNothingListens() {
        val port = server.localPort
        server.close()
        try {
            AdbClient(key, port = port).use { it.connect() }
            fail("connexion acceptée")
        } catch (e: AdbClient.Failure) {
            assertEquals(AdbClient.Reason.NOT_ENABLED, e.reason)
        }
    }

    @Test fun anEncryptedOnlyTvIsReported() {
        fakeTv(CopyOnWriteArrayList(), tls = true)
        try {
            client().use { it.connect() }
            fail("connexion acceptée")
        } catch (e: AdbClient.Failure) {
            assertEquals(AdbClient.Reason.TLS_REQUIRED, e.reason)
        }
    }

    /** Fausse télé qui accepte la connexion et fait [then] (fermer, se taire…). */
    private fun oddTv(then: (DataInputStream, (AdbMessage) -> Unit) -> Unit) {
        Thread {
            runCatching {
                server.accept().use { s ->
                    val input = DataInputStream(s.getInputStream())
                    val out = s.getOutputStream()
                    then(input) { m -> out.write(m.encode()); out.flush() }
                }
            }
        }.start()
    }

    @Test fun aTvThatHangsUpAtOnceSaysSoAndMayBeTriedAgain() {
        oddTv { input, _ -> AdbMessage.read(input) } // lit la demande de connexion, puis raccroche
        try {
            client().use { it.connect() }
            fail("connexion acceptée")
        } catch (e: AdbClient.Failure) {
            assertEquals(AdbClient.Reason.BROKEN, e.reason)
            assertTrue(e.beforeAnswer)
            assertEquals("la télé a fermé la connexion (étape : attente de la télé ; aucune réponse)", e.message)
        }
    }

    @Test fun aTvThatGoesQuietAfterTheSignatureSaysWhere() {
        oddTv { input, send ->
            AdbMessage.read(input)
            send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, ByteArray(20)))
            AdbMessage.read(input) // signature
            Thread.sleep(3_000)
        }
        try {
            AdbClient(key, port = server.localPort, readTimeoutMs = 500).use { it.connect() }
            fail("connexion acceptée")
        } catch (e: AdbClient.Failure) {
            assertEquals(AdbClient.Reason.BROKEN, e.reason)
            assertFalse(e.beforeAnswer)
            assertEquals("la télé n’a plus rien répondu (étape : signature ; 1 réponse : AUTH 1)", e.message)
        }
    }

    @Test fun aCommandCutHalfwaySaysWhichOne() {
        oddTv { input, send ->
            AdbMessage.read(input)
            send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, ByteArray(20)))
            AdbMessage.read(input)
            send(AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, 4096, "device::\u0000".toByteArray()))
            val open = AdbMessage.read(input)
            send(AdbMessage(AdbMessage.OKAY, 7, open.arg0)) // puis raccroche
        }
        client().use { c ->
            c.connect()
            try {
                c.shell("pm disable-user --user 0 com.google.android.tvlauncher")
                fail("commande finie")
            } catch (e: AdbClient.Failure) {
                assertEquals(AdbClient.Reason.BROKEN, e.reason)
                assertEquals("la télé a fermé la connexion (étape : commande « pm disable-user --user » ; 3 réponses, la dernière OKAY)", e.message)
            }
        }
    }

    @Test fun commandNamesAreReadable() {
        assertEquals("CNXN", AdbMessage.name(AdbMessage.CNXN))
        assertEquals("WRTE", AdbMessage.name(AdbMessage.WRTE))
        assertEquals("0x1234", AdbMessage.name(0x1234))
    }

    @Test fun messagesAndBase64MatchTheReferences() {
        val m = AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, 4096, "host::\u0000".toByteArray())
        val back = AdbMessage.read(DataInputStream(m.encode().inputStream()))
        assertEquals(AdbMessage.CNXN, back.command)
        assertArrayEquals("host::\u0000".toByteArray(), back.data)
        // En-tête : « CNXN » en petit-boutiste, magie = commande inversée.
        assertArrayEquals("CNXN".toByteArray(), m.encode().copyOfRange(0, 4))
        assertArrayEquals(AdbMessage.CNXN.inv().le(), m.encode().copyOfRange(20, 24))
        for (size in 0..10) {
            val data = ByteArray(size) { (it * 37 + 5).toByte() }
            assertEquals(java.util.Base64.getEncoder().encodeToString(data), Base64.encode(data))
        }
    }

    /** Clé privée comme la rend le système de la Mi Box 4 (Android 9) : sans les valeurs « CRT » ni l'exposant public. */
    private fun withoutCrt(k: RSAPrivateCrtKey): RSAPrivateKey = object : RSAPrivateKey {
        override fun getModulus(): BigInteger = k.modulus
        override fun getPrivateExponent(): BigInteger = k.privateExponent
        override fun getAlgorithm() = "RSA"
        override fun getFormat(): String? = null
        override fun getEncoded(): ByteArray? = null
    }

    @Test fun aKeyWithoutCrtValuesSignsAndGivesTheRightPublicKey() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val crt = pair.private as RSAPrivateCrtKey
        val k = AdbKey.ofPrivate(withoutCrt(crt))
        val token = ByteArray(20) { (it * 3).toByte() }
        assertTrue(verifies(crt.modulus, crt.publicExponent, token, k.sign(token)))
        assertEquals(crt.modulus to crt.publicExponent, parseAndroidKey(k.androidPublicKey("NixTV Home")))
    }

    @Test fun theOldKeyFileIsStillReadSoTheTvNeedNotAskAgain() {
        val file = java.io.File.createTempFile("adb", ".key")
        try {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            file.writeBytes(pair.private.encoded) // fichier de la 1.0.22 / 1.0.23
            assertEquals((pair.private as RSAPrivateCrtKey).modulus, AdbKey.loadOrCreate(file).modulus)
        } finally {
            file.delete()
        }
    }

    @Test fun aDamagedKeyFileIsReplaced() {
        val file = java.io.File.createTempFile("adb", ".key")
        try {
            file.writeText("nixtvhome-adb-1\n12\n3\n")
            val k = AdbKey.loadOrCreate(file)
            assertEquals(2048, k.modulus.bitLength())
            assertTrue(file.readText().startsWith("nixtvhome-adb-1\n"))
            assertEquals(k.modulus, AdbKey.loadOrCreate(file).modulus)
        } finally {
            file.delete()
        }
    }

    @Test fun theKeyIsKeptBetweenStarts() {
        val file = java.io.File.createTempFile("adb", ".key").apply { delete() }
        try {
            val first = AdbKey.loadOrCreate(file)
            val second = AdbKey.loadOrCreate(file)
            assertEquals(first.modulus, second.modulus)
            assertEquals(2048, first.modulus.bitLength())
        } finally {
            file.delete()
        }
    }
}
