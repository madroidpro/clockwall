package com.madroid.clockwall.kiosk

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The kiosk exit PIN, kept only as a salted PBKDF2-HMAC-SHA256 hash. PBKDF2 is written out here
 * because Android only ships PBKDF2WithHmacSHA256 from API 26, and minSdk is 24.
 */
object Pin {
    const val MIN = 4
    const val MAX = 8
    const val ITERATIONS = 60_000
    const val FREE_TRIES = 5
    const val FIRST_WAIT_MS = 30_000L
    /** Waits stop doubling at 30 s × 2¹⁰, about 8½ hours. */
    private const val MAX_DOUBLINGS = 10

    fun isValid(pin: String) = pin.length in MIN..MAX && pin.all { it in '0'..'9' }

    /** How long to wait after this many wrong tries in a row: nothing for the first 5, then 30 s, doubling each time. */
    fun waitAfter(failures: Int): Long =
        if (failures < FREE_TRIES) 0 else FIRST_WAIT_MS shl minOf(failures - FREE_TRIES, MAX_DOUBLINGS)

    fun create(pin: String, random: SecureRandom = SecureRandom(), iterations: Int = ITERATIONS): PinRecord {
        require(isValid(pin))
        val salt = ByteArray(16).also(random::nextBytes)
        return PinRecord(iterations, pin.length, salt, pbkdf2(pin.toByteArray(), salt, iterations, 32))
    }

    fun matches(record: PinRecord, pin: String): Boolean =
        pin.length == record.length &&
            MessageDigest.isEqual(record.hash, pbkdf2(pin.toByteArray(), record.salt, record.iterations, record.hash.size))

    fun pbkdf2(password: ByteArray, salt: ByteArray, iterations: Int, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password, "HmacSHA256")) }
        val out = ByteArray(length)
        var block = 1
        var off = 0
        while (off < length) {
            mac.update(salt)
            mac.update(byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            var u = mac.doFinal()
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            val n = minOf(t.size, length - off)
            System.arraycopy(t, 0, out, off, n)
            off += n
            block++
        }
        return out
    }
}

/** A saved PIN: "1:iterations:length:salt-hex:hash-hex". The length lets the pad check as soon as the last digit is typed. */
class PinRecord(val iterations: Int, val length: Int, val salt: ByteArray, val hash: ByteArray) {
    fun encode() = "1:$iterations:$length:${salt.hex()}:${hash.hex()}"

    override fun toString() = "PinRecord(length=$length)"

    companion object {
        fun decode(s: String?): PinRecord? {
            val p = s?.split(':') ?: return null
            if (p.size != 5 || p[0] != "1") return null
            val it = p[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
            val len = p[2].toIntOrNull()?.takeIf { it in Pin.MIN..Pin.MAX } ?: return null
            val salt = p[3].unhex() ?: return null
            val hash = p[4].unhex()?.takeIf { it.isNotEmpty() } ?: return null
            return PinRecord(it, len, salt, hash)
        }

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
        private fun String.unhex(): ByteArray? =
            if (length % 2 != 0 || any { it !in "0123456789abcdef" }) null
            else ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }
}
