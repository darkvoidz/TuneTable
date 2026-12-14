package com.darkvoidz.tunetable.connect

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * How two devices come to trust each other, and prove it after.
 *
 * Pairing: the device being joined (the PC) shows a four-digit code; the one
 * joining (the phone) is typed it. Neither sends the code, nor anything that
 * could be tested against it later: the two run SPAKE2 with it (see
 * [Spake2]), which leaves both with the same key only if both used the same
 * code, and gives anyone in the middle one guess per attempt. The PC shows a
 * code only when asked to, for two minutes, and takes a few tries at most —
 * see [ConnectServer].
 *
 * After that, every connection opens with a fresh key exchange that both
 * sides prove the pairing key over (see [ReturnHandshake]), and everything
 * sent on it is encrypted (see [ConnectCipher]).
 */
object ConnectPairing {
    private val random = SecureRandom()

    /** A fresh four-digit code, 0000–9999. */
    fun newCode(): String = "%04d".format(random.nextInt(10_000))

    /** A fresh connection nonce. */
    fun newNonce(): String = encode(ByteArray(16).also(random::nextBytes))

    /** A new device id, kept for good once made. */
    fun newDeviceId(): String = encode(ByteArray(12).also(random::nextBytes))

    /**
     * A pairing key as [ConnectKeys] keeps it: marked with the protocol that
     * made it, so a key from protocol 1 — derived from the four digits alone,
     * and so recoverable by anyone who recorded that pairing — is never used.
     */
    internal fun stored(key: ByteArray): ByteArray = byteArrayOf(STORED_VERSION) + key

    /** The usable key in [stored], or null if it is missing or from protocol 1. */
    internal fun keyIn(stored: ByteArray?): ByteArray? =
        stored?.takeIf { it.size == 33 && it[0] == STORED_VERSION }?.copyOfRange(1, 33)

    private const val STORED_VERSION: Byte = 2

    /** Equal, in a time that doesn't say how much of it matched. */
    fun matches(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun encode(bytes: ByteArray): String = Base64.getEncoder().withoutPadding().encodeToString(bytes)
    fun decode(text: String): ByteArray? = runCatching { Base64.getDecoder().decode(text) }.getOrNull()

    /** What both sides' proofs are bound to: who is talking, and this connection's nonces. */
    internal fun context(dialer: Hello, listener: Hello): ByteArray = transcript(
        "tunetable-connect-2",
        dialer.deviceId, dialer.kind.name, dialer.nonce,
        listener.deviceId, listener.kind.name, listener.nonce,
    )
}

/** The devices this one has paired with, and their keys. The app keeps them on disk. */
interface ConnectKeys {
    fun keyFor(deviceId: String): ByteArray?
    fun remember(deviceId: String, name: String, key: ByteArray)
    fun forget(deviceId: String)
}

/** Keys held in memory only — for tests, and as a starting point. */
class InMemoryConnectKeys : ConnectKeys {
    private val keys = HashMap<String, ByteArray>()
    val names = HashMap<String, String>()
    @Synchronized override fun keyFor(deviceId: String) = keys[deviceId]
    @Synchronized override fun remember(deviceId: String, name: String, key: ByteArray) {
        keys[deviceId] = key
        names[deviceId] = name
    }
    @Synchronized override fun forget(deviceId: String) {
        keys.remove(deviceId)
        names.remove(deviceId)
    }
}
