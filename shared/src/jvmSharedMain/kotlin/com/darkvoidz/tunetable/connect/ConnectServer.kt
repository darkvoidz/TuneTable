package com.darkvoidz.tunetable.connect

import com.darkvoidz.tunetable.connect.ConnectLink.line
import com.darkvoidz.tunetable.connect.ConnectLink.readMessage
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Listens for other devices reaching this one, and lets in the ones that
 * prove they're paired — or that know the code this one is showing.
 *
 * [onSession] gets every connection that got in, on an IO thread.
 */
class ConnectServer(
    private val me: ConnectIdentity,
    private val keys: ConnectKeys,
    private val port: Int = CONNECT_PORT,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onSession: (ConnectSession) -> Unit,
) {
    private var server: ServerSocket? = null
    private var job: Job? = null

    private val handshakes = java.util.concurrent.Semaphore(MAX_PENDING_HANDSHAKES)

    private var code: String? = null
    private var codeUntil = 0L
    /** Pairing attempts made against the code on show, right or wrong. */
    private var tries = 0

    /** The port actually listened on: [port], or one the system chose if that was 0. */
    val localPort: Int get() = server?.localPort ?: port

    /**
     * Shows a new pairing code: the four digits another device has to be given
     * to pair with this one. Good for [CODE_LIFETIME_MS], and for
     * [MAX_WRONG_GUESSES] wrong tries.
     */
    @Synchronized
    fun showCode(): String {
        val fresh = ConnectPairing.newCode()
        code = fresh
        codeUntil = clock() + CODE_LIFETIME_MS
        tries = 0
        return fresh
    }

    /** Takes the code down: nothing can pair until another is shown. */
    @Synchronized
    fun hideCode() {
        code = null
    }

    /** The code still on show, if any. */
    @get:Synchronized
    val codeShown: String? get() = code?.takeIf { clock() < codeUntil }

    fun start(scope: CoroutineScope) {
        if (job != null) return
        // The usual port, or one the system picks if something already holds
        // it (another TuneTable build on this phone, say), so Connect still
        // starts instead of failing quietly. [localPort] says which.
        val socket = listOf(port, 0).distinct().firstNotNullOfOrNull { candidate ->
            runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(candidate))
                }
            }.getOrNull()
        } ?: error("Connect couldn't listen on any port")
        server = socket
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                // A device that hasn't proved itself yet gets a few seconds and one of a few
                // places; more than that at once is turned away, so a flood from the network
                // can't run this one out of threads or memory.
                if (!handshakes.tryAcquire()) {
                    runCatching { client.close() }
                    continue
                }
                launch {
                    try {
                        admit(client)
                    } finally {
                        handshakes.release()
                    }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        runCatching { server?.close() }
        server = null
    }

    private fun admit(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            val dialer = reader.readMessage() as? Hello ?: return socket.close()
            val myHello = Hello(me.deviceId, me.name, me.kind, nonce = ConnectPairing.newNonce())
            writer.line(myHello)
            if (dialer.protocol != CONNECT_PROTOCOL) {
                writer.line(Refused(RefusalReason.OLD_PROTOCOL))
                return socket.close()
            }
            val context = ConnectPairing.context(dialer = dialer, listener = myHello)
            val agreed = when (val ask = reader.readMessage()) {
                is Auth -> welcomeBack(ask, dialer, context, writer)
                is PairRequest -> pair(ask, dialer, context, reader, writer)
                else -> null
            } ?: return socket.close()
            socket.soTimeout = ConnectLink.IDLE_PING_MS
            onSession(ConnectSession(socket, reader, writer, dialer, newlyPaired = false, ConnectCipher(agreed.sessionSecret, dialer = false)))
        } catch (_: Exception) {
            runCatching { socket.close() }
        }
    }

    /** A paired device coming back: checks its proof, and answers with this side's. */
    private fun welcomeBack(ask: Auth, dialer: Hello, context: ByteArray, writer: BufferedWriter): Agreed? {
        val key = ConnectPairing.keyIn(keys.keyFor(dialer.deviceId))
        val theirs = P256.decode(ask.share)
        if (key == null || theirs == null) {
            writer.line(Refused(RefusalReason.NOT_PAIRED))
            return null
        }
        val exchange = ReturnHandshake(key, context)
        if (!ConnectPairing.matches(ask.proof, exchange.dialerProof(theirs))) {
            writer.line(Refused(RefusalReason.NOT_PAIRED))
            return null
        }
        val agreed = exchange.agree(theirs, exchange.share, theirs) ?: return null
        writer.line(Accepted(P256.encode(exchange.share), exchange.listenerProof(theirs, exchange.share)))
        return agreed
    }

    /** A device pairing with the code on show: SPAKE2 with it, then both sides' proofs. */
    private fun pair(ask: PairRequest, dialer: Hello, context: ByteArray, reader: BufferedReader, writer: BufferedWriter): Agreed? {
        val shown = when (val attempt = beginAttempt()) {
            is Attempt.Refuse -> {
                writer.line(Refused(attempt.reason))
                return null
            }
            is Attempt.Go -> attempt.code
        }
        val theirs = P256.decode(ask.share) ?: return null
        val spake = Spake2(shown, dialer = false, context = context)
        val result = spake.finish(theirs) ?: return null
        writer.line(PairChallenge(P256.encode(spake.share), result.listenerConfirm))
        val confirm = reader.readMessage() as? PairConfirm ?: return null
        val verdict = endAttempt(shown, ConnectPairing.matches(confirm.confirm, result.dialerConfirm))
        if (verdict != null) {
            writer.line(Refused(verdict))
            return null
        }
        keys.remember(dialer.deviceId, dialer.name, ConnectPairing.stored(result.agreed.pairingKey!!))
        writer.line(Welcome)
        return result.agreed
    }

    private sealed interface Attempt {
        data class Go(val code: String) : Attempt
        data class Refuse(val reason: RefusalReason) : Attempt
    }

    /**
     * Counts a try against the code on show before anything is computed, so
     * several attempts at once still get no more than [MAX_WRONG_GUESSES] between them.
     */
    @Synchronized
    private fun beginAttempt(): Attempt {
        val shown = codeShown ?: return Attempt.Refuse(RefusalReason.NO_CODE_SHOWN)
        if (tries >= MAX_WRONG_GUESSES) return Attempt.Refuse(RefusalReason.TOO_MANY_TRIES)
        tries++
        return Attempt.Go(shown)
    }

    /** The refusal for a finished attempt, or null if it paired; a code pairs one device. */
    @Synchronized
    private fun endAttempt(shown: String, right: Boolean): RefusalReason? {
        // Taken down or replaced while this attempt ran: it no longer counts.
        if (codeShown != shown) return RefusalReason.NO_CODE_SHOWN
        if (!right) return if (tries >= MAX_WRONG_GUESSES) RefusalReason.TOO_MANY_TRIES else RefusalReason.WRONG_CODE
        code = null
        return null
    }

    companion object {
        const val CODE_LIFETIME_MS = 120_000L
        const val MAX_WRONG_GUESSES = 5
        private const val HANDSHAKE_TIMEOUT_MS = 5_000
        private const val MAX_PENDING_HANDSHAKES = 8
    }
}
