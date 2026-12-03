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
    private var wrongGuesses = 0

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
        wrongGuesses = 0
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
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(port))
        }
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
            val myNonce = ConnectPairing.newNonce()
            writer.line(Hello(me.deviceId, me.name, me.kind, nonce = myNonce))
            if (dialer.protocol != CONNECT_PROTOCOL) {
                writer.line(Refused(RefusalReason.OLD_PROTOCOL))
                return socket.close()
            }
            val verdict: RefusalReason? = when (val ask = reader.readMessage()) {
                is Auth -> {
                    val key = keys.keyFor(dialer.deviceId)
                    if (key != null && ConnectPairing.matches(ask.proof, ConnectPairing.proof(key, myNonce, dialer.nonce))) {
                        null
                    } else {
                        RefusalReason.NOT_PAIRED
                    }
                }
                is PairRequest -> checkCode(ask, myNonce, dialer)
                else -> return socket.close()
            }
            if (verdict != null) {
                writer.line(Refused(verdict))
                return socket.close()
            }
            writer.line(Welcome)
            socket.soTimeout = ConnectLink.IDLE_PING_MS
            onSession(ConnectSession(socket, reader, writer, dialer, newlyPaired = false))
        } catch (_: Exception) {
            runCatching { socket.close() }
        }
    }

    @Synchronized
    private fun checkCode(ask: PairRequest, myNonce: String, dialer: Hello): RefusalReason? {
        val shown = codeShown ?: return RefusalReason.NO_CODE_SHOWN
        if (wrongGuesses >= MAX_WRONG_GUESSES) return RefusalReason.TOO_MANY_TRIES
        if (!ConnectPairing.matches(ask.proof, ConnectPairing.codeProof(shown, myNonce, dialer.nonce))) {
            wrongGuesses++
            return if (wrongGuesses >= MAX_WRONG_GUESSES) RefusalReason.TOO_MANY_TRIES else RefusalReason.WRONG_CODE
        }
        keys.remember(dialer.deviceId, dialer.name, ConnectPairing.keyFromCode(shown, myNonce, dialer.nonce))
        // Used: a code pairs one device.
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
