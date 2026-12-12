package com.auratv.launcher.adb

import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAKeyGenParameterSpec

/**
 * Clé RSA de NixTV Home auprès du débogage de la télé (comme la clé d'un ordinateur pour `adb`). Créée une fois, gardée
 * dans [file] (hors sauvegarde) : avec « Toujours autoriser », la télé ne repose plus la question.
 *
 * Seuls le module, l'exposant public et l'exposant privé servent, gardés tels quels : le système ne rend pas toujours la
 * clé sous la même forme (Mi Box 4, Android 9 : clé sans les valeurs « CRT », refusée par la 1.0.22 et la 1.0.23).
 */
class AdbKey private constructor(
    val modulus: BigInteger,
    private val publicExponent: BigInteger,
    private val privateExponent: BigInteger,
) {

    /**
     * Signe le jeton envoyé par la télé comme `adb` : RSA PKCS#1 v1.5, le jeton tenant lieu d'empreinte SHA-1
     * (préfixe DigestInfo de SHA-1, puis les 20 octets du jeton).
     */
    fun sign(token: ByteArray): ByteArray {
        val size = (modulus.bitLength() + 7) / 8
        val payload = SHA1_DIGEST_INFO + token
        require(payload.size <= size - 11) { "jeton trop long" }
        val block = ByteArray(size)
        block[1] = 1
        val padEnd = size - payload.size - 1
        for (i in 2 until padEnd) block[i] = 0xff.toByte()
        block[padEnd] = 0
        payload.copyInto(block, padEnd + 1)
        val signature = BigInteger(1, block).modPow(privateExponent, modulus)
        return fixed(signature, size)
    }

    /**
     * Clé publique au format d'Android (`RSAPublicKey` de mincrypt : taille en mots de 32 bits, n0inv, module et R² mod n
     * en petit-boutiste, exposant), en base64, suivie de [name] et d'un octet nul : ce qu'attend la télé après un refus de
     * signature, pour afficher « Autoriser le débogage USB ? ».
     */
    fun androidPublicKey(name: String): ByteArray =
        (Base64.encode(androidPublicKeyBytes(modulus, publicExponent)) + " " + name).toByteArray(Charsets.UTF_8) + 0.toByte()

    /** Les trois nombres vont ensemble (un message chiffré puis déchiffré revient tel quel). */
    private fun consistent(): Boolean = runCatching {
        modulus.bitLength() == BITS && publicExponent.signum() > 0 && privateExponent.signum() > 0 &&
            listOf(BigInteger.valueOf(2), BigInteger.valueOf(0x4e495854)).all { m ->
                m.modPow(publicExponent, modulus).modPow(privateExponent, modulus) == m
            }
    }.getOrDefault(false)

    private fun text(): String = HEADER + "\n" + listOf(modulus, publicExponent, privateExponent).joinToString("\n") { it.toString(16) } + "\n"

    companion object {
        private const val BITS = 2048
        private const val HEADER = "nixtvhome-adb-1"
        private val F4: BigInteger = RSAKeyGenParameterSpec.F4

        /** Préfixe DigestInfo d'une empreinte SHA-1 (RFC 8017). */
        private val SHA1_DIGEST_INFO = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
        )

        /**
         * Clé gardée dans [file], créée la première fois (quelques secondes sur une petite télé : hors du fil principal).
         * Lit aussi l'ancien fichier (PKCS#8, 1.0.22 et 1.0.23) : la même clé reste, la télé ne repose pas la question.
         */
        fun loadOrCreate(file: File): AdbKey {
            read(file)?.let { return it }
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(RSAKeyGenParameterSpec(BITS, F4)) }.generateKeyPair()
            val public = pair.public as RSAPublicKey
            val key = AdbKey(public.modulus, public.publicExponent, (pair.private as RSAPrivateKey).privateExponent)
            check(key.consistent()) { "clé créée incohérente" }
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(key.text())
            if (!tmp.renameTo(file)) { file.writeText(key.text()); tmp.delete() }
            return key
        }

        /** Clé d'essai (tests). */
        fun of(key: RSAPrivateCrtKey) = AdbKey(key.modulus, key.publicExponent, key.privateExponent)

        /** Clé d'essai, telle que le système peut la rendre : sans exposant public ([fromPrivate]). */
        internal fun ofPrivate(key: RSAPrivateKey) = fromPrivate(key)

        private fun read(file: File): AdbKey? {
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
            val key = if (String(bytes, 0, minOf(bytes.size, HEADER.length), Charsets.ISO_8859_1) == HEADER) {
                runCatching {
                    val (n, e, d) = String(bytes, Charsets.ISO_8859_1).lines().drop(1).filter { it.isNotBlank() }.map { BigInteger(it.trim(), 16) }
                    AdbKey(n, e, d)
                }.getOrNull()
            } else {
                // Ancien fichier : clé privée PKCS#8.
                runCatching { fromPrivate(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes)) as RSAPrivateKey) }.getOrNull()
            }
            return key?.takeIf { it.consistent() }
        }

        /** Exposant public : celui de la clé quand le système le donne, sinon 65537 (celui des clés créées ici). */
        private fun fromPrivate(key: RSAPrivateKey): AdbKey =
            AdbKey(key.modulus, (key as? RSAPrivateCrtKey)?.publicExponent ?: F4, key.privateExponent)

        /** Les 524 octets de la structure `RSAPublicKey` d'Android pour une clé de 2048 bits. */
        fun androidPublicKeyBytes(modulus: BigInteger, exponent: BigInteger): ByteArray {
            val bytes = (modulus.bitLength() + 7) / 8
            val words = bytes / 4
            val r32 = BigInteger.ONE.shiftLeft(32)
            val n0inv = r32.subtract(modulus.mod(r32).modInverse(r32)).mod(r32)
            val rr = BigInteger.ONE.shiftLeft(bytes * 8 * 2).mod(modulus)
            val out = java.io.ByteArrayOutputStream()
            fun int(v: Long) { for (i in 0 until 4) out.write(((v shr (8 * i)) and 0xff).toInt()) }
            int(words.toLong())
            int(n0inv.toLong())
            out.write(fixed(modulus, bytes).reversedArray())
            out.write(fixed(rr, bytes).reversedArray())
            int(exponent.toLong())
            return out.toByteArray()
        }

        /** [v] sur exactement [size] octets, gros-boutiste. */
        internal fun fixed(v: BigInteger, size: Int): ByteArray {
            val raw = v.toByteArray()
            return when {
                raw.size == size -> raw
                raw.size > size -> raw.copyOfRange(raw.size - size, raw.size)
                else -> ByteArray(size - raw.size) + raw
            }
        }
    }
}

/** Base64 standard sans retour à la ligne (android.util.Base64 n'existe pas hors d'Android, java.util.Base64 avant Android 8). */
internal object Base64 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encode(data: ByteArray): String {
        val out = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xff
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xff else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xff else 0
            out.append(ALPHABET[b0 shr 2])
            out.append(ALPHABET[((b0 and 3) shl 4) or (b1 shr 4)])
            out.append(if (i + 1 < data.size) ALPHABET[((b1 and 15) shl 2) or (b2 shr 6)] else '=')
            out.append(if (i + 2 < data.size) ALPHABET[b2 and 63] else '=')
            i += 3
        }
        return out.toString()
    }
}
