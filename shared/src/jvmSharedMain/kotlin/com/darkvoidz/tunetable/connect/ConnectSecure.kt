package com.darkvoidz.tunetable.connect

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The cryptography under Connect (protocol 2).
 *
 * - **Pairing** is SPAKE2 over P-256 ([Spake2]): the four-digit code is mixed
 *   into a Diffie-Hellman exchange, so someone who records the whole pairing
 *   learns nothing they could test codes against afterwards, and someone in the
 *   middle gets one guess per attempt, which [ConnectServer] limits.
 * - **Reconnecting** is an ephemeral Diffie-Hellman exchange authenticated with
 *   the key pairing left behind ([ReturnHandshake]): both sides prove the key,
 *   and a key recorded later can't decrypt earlier sessions.
 * - **Every message after the handshake** is sealed with AES-GCM
 *   ([ConnectCipher]), one key each way, with a counter as the nonce, so a
 *   message can't be read, changed, replayed or reordered.
 *
 * Plain BigInteger arithmetic for the curve, so the phone, the watch and the
 * PC run the same code whatever their crypto providers offer. Checked against
 * the platform's own P-256 in ConnectSecureTest.
 */
internal object P256 {
    val p = BigInteger("FFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFF", 16)
    val n = BigInteger("FFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551", 16)
    private val a = p - BigInteger.valueOf(3)
    private val b = BigInteger("5AC635D8AA3A93E7B3EBBD55769886BC651D06B0CC53B0F63BCE3C3E27D2604B", 16)
    val G = Point(
        BigInteger("6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296", 16),
        BigInteger("4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5", 16),
    )

    /** A point on the curve; the point at infinity is null throughout. */
    data class Point(val x: BigInteger, val y: BigInteger)

    private val random = SecureRandom()

    fun onCurve(point: Point): Boolean {
        if (point.x.signum() < 0 || point.x >= p || point.y.signum() < 0 || point.y >= p) return false
        return point.y.pow(2).mod(p) == rhs(point.x)
    }

    private fun rhs(x: BigInteger): BigInteger = (x.pow(3) + a * x + b).mod(p)

    fun negate(point: Point?): Point? = point?.let { Point(it.x, (p - it.y).mod(p)) }

    fun add(left: Point?, right: Point?): Point? {
        if (left == null) return right
        if (right == null) return left
        val slope = if (left.x == right.x) {
            if ((left.y + right.y).mod(p).signum() == 0) return null
            (BigInteger.valueOf(3) * left.x.pow(2) + a) * (BigInteger.valueOf(2) * left.y).modInverse(p)
        } else {
            (right.y - left.y) * (right.x - left.x).modInverse(p)
        }.mod(p)
        val x = (slope.pow(2) - left.x - right.x).mod(p)
        val y = (slope * (left.x - x) - left.y).mod(p)
        return Point(x, y)
    }

    fun multiply(scalar: BigInteger, point: Point?): Point? {
        var k = scalar.mod(n)
        var result: Point? = null
        var addend = point
        while (k.signum() > 0) {
            if (k.testBit(0)) result = add(result, addend)
            addend = add(addend, addend)
            k = k.shiftRight(1)
        }
        return result
    }

    /** A secret scalar in 1 until n. */
    fun randomScalar(): BigInteger {
        while (true) {
            val k = BigInteger(256, random)
            if (k.signum() > 0 && k < n) return k
        }
    }

    /**
     * A point nobody knows the discrete log of, found by hashing [label] until
     * the hash is an x on the curve. How SPAKE2's M and N are made.
     */
    fun hashToPoint(label: String): Point {
        var counter = 0
        while (true) {
            val x = BigInteger(1, sha256("$label|${counter++}".toByteArray())).mod(p)
            val y2 = rhs(x)
            // p ≡ 3 (mod 4), so a square root, when there is one, is this power.
            val y = y2.modPow(p.add(BigInteger.ONE).shiftRight(2), p)
            if (y.pow(2).mod(p) != y2) continue
            return Point(x, if (y.testBit(0)) p - y else y)
        }
    }

    /** 65 bytes, uncompressed, base64. */
    fun encode(point: Point): String =
        ConnectPairing.encode(byteArrayOf(4) + fixed(point.x) + fixed(point.y))

    /** A point the other side sent, or null unless it is a real point on the curve. */
    fun decode(text: String): Point? {
        val bytes = ConnectPairing.decode(text) ?: return null
        if (bytes.size != 65 || bytes[0] != 4.toByte()) return null
        val point = Point(BigInteger(1, bytes.copyOfRange(1, 33)), BigInteger(1, bytes.copyOfRange(33, 65)))
        return point.takeIf(::onCurve)
    }

    fun fixed(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }
}

internal fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

internal fun hmac(key: ByteArray, message: ByteArray): ByteArray =
    Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(message)
    }

/** HKDF-SHA256 (RFC 5869), for outputs of up to 32 bytes. */
internal object Hkdf {
    fun extract(salt: ByteArray, secret: ByteArray): ByteArray = hmac(salt, secret)
    fun expand(prk: ByteArray, info: String): ByteArray = hmac(prk, info.toByteArray() + byteArrayOf(1))
}

/** Hashes its parts with their lengths, so no two different lists hash alike. */
internal fun transcript(vararg parts: Any): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    for (part in parts) {
        val bytes = when (part) {
            is ByteArray -> part
            is P256.Point -> P256.fixed(part.x) + P256.fixed(part.y)
            else -> part.toString().toByteArray()
        }
        digest.update(ByteBuffer.allocate(4).putInt(bytes.size).array())
        digest.update(bytes)
    }
    return digest.digest()
}

/** What a finished handshake leaves both sides with. */
internal class Agreed(
    /** Feeds [ConnectCipher]; never stored. */
    val sessionSecret: ByteArray,
    /** Kept after a pairing, to prove it on later connections; null on those. */
    val pairingKey: ByteArray? = null,
)

/**
 * SPAKE2 (RFC 9382's shape) over P-256: the dialer, who typed the code, is A;
 * the listener, who showed it, is B.
 */
internal class Spake2(code: String, private val dialer: Boolean, private val context: ByteArray) {
    private val w = BigInteger(1, sha256("TuneTable Connect pairing code|$code".toByteArray())).mod(P256.n)
    private val secret = P256.randomScalar()

    /** This side's share: x·G + w·M for the dialer, y·G + w·N for the listener. */
    val share: P256.Point = P256.add(
        P256.multiply(secret, P256.G),
        P256.multiply(w, if (dialer) M else N),
    )!!

    /**
     * Both sides' keys from the other's [otherShare], or null if it isn't a
     * usable point. With different codes the two sides arrive at unrelated
     * keys, which the confirmations then tell apart.
     */
    fun finish(otherShare: P256.Point): Keys? {
        val unmasked = P256.add(otherShare, P256.negate(P256.multiply(w, if (dialer) N else M))) ?: return null
        val shared = P256.multiply(secret, unmasked) ?: return null
        val dialerShare = if (dialer) share else otherShare
        val listenerShare = if (dialer) otherShare else share
        val salt = transcript("tunetable-connect-pair-2", context, dialerShare, listenerShare, shared, P256.fixed(w))
        val prk = Hkdf.extract(salt, P256.fixed(shared.x))
        val confirmKey = Hkdf.expand(prk, "confirm")
        return Keys(
            dialerConfirm = ConnectPairing.encode(hmac(confirmKey, "dialer".toByteArray())),
            listenerConfirm = ConnectPairing.encode(hmac(confirmKey, "listener".toByteArray())),
            agreed = Agreed(
                sessionSecret = Hkdf.expand(prk, "session"),
                pairingKey = Hkdf.expand(prk, "pairing key"),
            ),
        )
    }

    class Keys(val dialerConfirm: String, val listenerConfirm: String, val agreed: Agreed)

    companion object {
        val M: P256.Point = P256.hashToPoint("TuneTable Connect SPAKE2 M")
        val N: P256.Point = P256.hashToPoint("TuneTable Connect SPAKE2 N")
    }
}

/**
 * A paired device coming back: a fresh Diffie-Hellman exchange, each side
 * proving the pairing key over the whole of it.
 */
internal class ReturnHandshake(private val key: ByteArray, private val context: ByteArray) {
    private val secret = P256.randomScalar()
    val share: P256.Point = P256.multiply(secret, P256.G)!!

    fun dialerProof(dialerShare: P256.Point): String =
        ConnectPairing.encode(hmac(key, transcript("auth-dialer", context, dialerShare)))

    fun listenerProof(dialerShare: P256.Point, listenerShare: P256.Point): String =
        ConnectPairing.encode(hmac(key, transcript("auth-listener", context, dialerShare, listenerShare)))

    fun agree(dialerShare: P256.Point, listenerShare: P256.Point, otherShare: P256.Point): Agreed? {
        val shared = P256.multiply(secret, otherShare) ?: return null
        val salt = transcript("tunetable-connect-return-2", context, dialerShare, listenerShare)
        val prk = Hkdf.extract(salt, P256.fixed(shared.x) + key)
        return Agreed(sessionSecret = Hkdf.expand(prk, "session"))
    }
}

/**
 * Seals and opens the lines of one session: AES-256-GCM, a key for each
 * direction, and a message counter as the nonce. A line that fails to open
 * ends the session: it was changed, replayed, reordered or forged.
 */
class ConnectCipher internal constructor(secret: ByteArray, dialer: Boolean) {
    private val prk = Hkdf.extract("tunetable-connect-cipher-2".toByteArray(), secret)
    private val sendKey = SecretKeySpec(Hkdf.expand(prk, if (dialer) "dialer to listener" else "listener to dialer"), "AES")
    private val receiveKey = SecretKeySpec(Hkdf.expand(prk, if (dialer) "listener to dialer" else "dialer to listener"), "AES")
    private var sent = 0L
    private var received = 0L

    @Synchronized
    fun seal(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, sendKey, GCMParameterSpec(128, nonce(sent++)))
        return Base64.getEncoder().withoutPadding().encodeToString(cipher.doFinal(text.toByteArray(Charsets.UTF_8)))
    }

    /** The line's text; throws if it doesn't open. */
    @Synchronized
    fun open(line: String): String {
        val bytes = Base64.getDecoder().decode(line)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, receiveKey, GCMParameterSpec(128, nonce(received++)))
        return String(cipher.doFinal(bytes), Charsets.UTF_8)
    }

    // Each direction has its own key, so the two counters never share a nonce.
    private fun nonce(counter: Long): ByteArray = ByteBuffer.allocate(12).putInt(0).putLong(counter).array()
}
