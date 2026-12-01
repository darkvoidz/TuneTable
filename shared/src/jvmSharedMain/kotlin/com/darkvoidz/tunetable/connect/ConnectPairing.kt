package com.darkvoidz.tunetable.connect

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * How two devices come to trust each other, and prove it after.
 *
 * Pairing: the device being joined (the PC) shows a four-digit code; the one
 * joining (the phone) is typed it. Neither sends the code: the phone sends
 * [codeProof], an HMAC of both connections' nonces keyed by the code, which
 * the PC checks against the code it is showing. Both then derive the same
 * 32-byte key from the code and the nonces with [keyFromCode], and keep it.
 *
 * After that, every connection is opened with [proof]: an HMAC keyed by that
 * key over the new connection's nonces. The key never crosses the network.
 *
 * Four digits can be guessed, which is why the PC shows a code only when asked
 * to, for two minutes, and stops taking guesses after a few — see
 * [ConnectServer]. It keeps a stranger on the same Wi-Fi from taking over the
 * music; it is not meant to be stronger than the Wi-Fi it runs on.
 */
object ConnectPairing {
    private val random = SecureRandom()

    /** A fresh four-digit code, 0000–9999. */
    fun newCode(): String = "%04d".format(random.nextInt(10_000))

    /** A fresh connection nonce. */
    fun newNonce(): String = encode(ByteArray(16).also(random::nextBytes))

    /** A new device id, kept for good once made. */
    fun newDeviceId(): String = encode(ByteArray(12).also(random::nextBytes))

    fun codeProof(code: String, listenerNonce: String, dialerNonce: String): String =
        encode(hmac(code.toByteArray(), "pair|$listenerNonce|$dialerNonce"))

    fun keyFromCode(code: String, listenerNonce: String, dialerNonce: String): ByteArray =
        hmac(code.toByteArray(), "key|$listenerNonce|$dialerNonce")

    fun proof(key: ByteArray, listenerNonce: String, dialerNonce: String): String =
        encode(hmac(key, "auth|$listenerNonce|$dialerNonce"))

    /** Equal, in a time that doesn't say how much of it matched. */
    fun matches(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun encode(bytes: ByteArray): String = Base64.getEncoder().withoutPadding().encodeToString(bytes)
    fun decode(text: String): ByteArray? = runCatching { Base64.getDecoder().decode(text) }.getOrNull()

    private fun hmac(key: ByteArray, message: String): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(message.toByteArray())
        }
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
