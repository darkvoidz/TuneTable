package com.darkvoidz.tunetable.connect

import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConnectSecureTest {

    @Test
    fun ourCurveMatchesThePlatformsP256() {
        assertTrue(P256.onCurve(P256.G))
        assertNull(P256.multiply(P256.n, P256.G), "n·G is the point at infinity")
        // A key pair from the platform: its public point must be its secret times our G.
        val generator = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        repeat(3) {
            val pair = generator.generateKeyPair()
            val secret = (pair.private as java.security.interfaces.ECPrivateKey).s
            val public = (pair.public as ECPublicKey).w
            val ours = assertNotNull(P256.multiply(secret, P256.G))
            assertEquals(public.affineX, ours.x)
            assertEquals(public.affineY, ours.y)
        }
    }

    @Test
    fun pointsThatAreNotOnTheCurveAreRefused() {
        val good = P256.encode(P256.G)
        assertEquals(P256.G, P256.decode(good))
        val bad = P256.Point(P256.G.x, P256.G.y + BigInteger.ONE)
        assertNull(P256.decode(P256.encode(bad)))
        assertNull(P256.decode("not a point"))
        assertTrue(P256.onCurve(Spake2.M) && P256.onCurve(Spake2.N) && Spake2.M != Spake2.N)
    }

    @Test
    fun spake2AgreesOnlyWithTheSameCode() {
        val context = "ctx".toByteArray()
        val dialer = Spake2("1234", dialer = true, context = context)
        val listener = Spake2("1234", dialer = false, context = context)
        val a = assertNotNull(dialer.finish(listener.share))
        val b = assertNotNull(listener.finish(dialer.share))
        assertEquals(a.dialerConfirm, b.dialerConfirm)
        assertEquals(a.listenerConfirm, b.listenerConfirm)
        assertContentEquals(a.agreed.pairingKey, b.agreed.pairingKey)

        val wrong = Spake2("1235", dialer = true, context = context)
        val listener2 = Spake2("1234", dialer = false, context = context)
        val c = assertNotNull(wrong.finish(listener2.share))
        val d = assertNotNull(listener2.finish(wrong.share))
        assertNotEquals(c.dialerConfirm, d.dialerConfirm)
    }

    @Test
    fun aRecordedPairingCantBeCheckedAgainstCodes() {
        // Everything an eavesdropper sees is the two shares. Unmasking one with every
        // possible code gives a valid point each time: none stands out as the code.
        val context = "ctx".toByteArray()
        val dialer = Spake2("0420", dialer = true, context = context)
        val unmasked = (0 until 10_000 step 997).map { guess ->
            val w = BigInteger(1, sha256("TuneTable Connect pairing code|${"%04d".format(guess)}".toByteArray())).mod(P256.n)
            P256.add(dialer.share, P256.negate(P256.multiply(w, Spake2.M)))
        }
        assertTrue(unmasked.all { it != null && P256.onCurve(it) })
    }

    @Test
    fun sealedLinesOpenOnlyOnceAndInOrder() {
        val secret = ByteArray(32) { it.toByte() }
        val dialer = ConnectCipher(secret, dialer = true)
        val listener = ConnectCipher(secret, dialer = false)
        val first = dialer.seal("one")
        val second = dialer.seal("two")
        assertFalse("one" in first)
        assertEquals("one", listener.open(first))
        // Replaying a line, or one out of order, fails.
        assertFailsWith<Exception> { listener.open(first) }
        val listener2 = ConnectCipher(secret, dialer = false)
        assertFailsWith<Exception> { listener2.open(second) }
        // A changed line fails.
        val listener3 = ConnectCipher(secret, dialer = false)
        val flipped = first.toCharArray().also { it[0] = if (it[0] == 'A') 'B' else 'A' }.concatToString()
        assertFailsWith<Exception> { listener3.open(flipped) }
        // And the other direction has its own key.
        assertEquals("back", dialer.open(listener.seal("back")))
    }

    @Test
    fun pairingKeysFromProtocolOneAreNotUsed() {
        val key = ByteArray(32) { 7 }
        assertNull(ConnectPairing.keyIn(key), "a bare 32-byte key is from protocol 1")
        assertContentEquals(key, ConnectPairing.keyIn(ConnectPairing.stored(key)))
        assertNull(ConnectPairing.keyIn(null))
    }
}
