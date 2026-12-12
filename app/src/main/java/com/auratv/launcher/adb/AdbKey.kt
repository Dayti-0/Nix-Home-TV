package com.auratv.launcher.adb

import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec

/**
 * Clé RSA de NixTV Home auprès du débogage de la télé (comme la clé d'un ordinateur pour `adb`). Créée une fois, gardée
 * dans [file] (hors sauvegarde) : avec « Toujours autoriser », la télé ne repose plus la question.
 */
class AdbKey private constructor(private val key: RSAPrivateCrtKey) {

    val modulus: BigInteger get() = key.modulus

    /**
     * Signe le jeton envoyé par la télé comme `adb` : RSA PKCS#1 v1.5, le jeton tenant lieu d'empreinte SHA-1
     * (préfixe DigestInfo de SHA-1, puis les 20 octets du jeton).
     */
    fun sign(token: ByteArray): ByteArray {
        val size = (key.modulus.bitLength() + 7) / 8
        val payload = SHA1_DIGEST_INFO + token
        require(payload.size <= size - 11) { "jeton trop long" }
        val block = ByteArray(size)
        block[1] = 1
        val padEnd = size - payload.size - 1
        for (i in 2 until padEnd) block[i] = 0xff.toByte()
        block[padEnd] = 0
        payload.copyInto(block, padEnd + 1)
        val signature = BigInteger(1, block).modPow(key.privateExponent, key.modulus)
        return fixed(signature, size)
    }

    /**
     * Clé publique au format d'Android (`RSAPublicKey` de mincrypt : taille en mots de 32 bits, n0inv, module et R² mod n
     * en petit-boutiste, exposant), en base64, suivie de [name] et d'un octet nul : ce qu'attend la télé après un refus de
     * signature, pour afficher « Autoriser le débogage USB ? ».
     */
    fun androidPublicKey(name: String): ByteArray =
        (Base64.encode(androidPublicKeyBytes(key.modulus, key.publicExponent)) + " " + name).toByteArray(Charsets.UTF_8) + 0.toByte()

    companion object {
        private const val BITS = 2048

        /** Préfixe DigestInfo d'une empreinte SHA-1 (RFC 8017). */
        private val SHA1_DIGEST_INFO = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
        )

        /** Clé gardée dans [file], créée la première fois (quelques secondes sur une petite télé : hors du fil principal). */
        fun loadOrCreate(file: File): AdbKey {
            runCatching { return AdbKey(read(file.readBytes())) }
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(BITS) }.generateKeyPair()
            val encoded = pair.private.encoded
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeBytes(encoded)
            if (!tmp.renameTo(file)) { file.writeBytes(encoded); tmp.delete() }
            return AdbKey(read(encoded))
        }

        /** Clé d'essai (tests). */
        fun of(key: RSAPrivateCrtKey) = AdbKey(key)

        private fun read(pkcs8: ByteArray): RSAPrivateCrtKey =
            KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8)) as RSAPrivateCrtKey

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
