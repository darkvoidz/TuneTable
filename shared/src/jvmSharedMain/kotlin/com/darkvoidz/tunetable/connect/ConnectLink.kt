package com.darkvoidz.tunetable.connect

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Who this device is, as it introduces itself. */
data class ConnectIdentity(val deviceId: String, val name: String, val kind: ConnectDeviceKind)

/**
 * One open, trusted connection to another device: lines of [ConnectMessage]
 * each way. Made by [ConnectLink.dial] on the side that reached out, and by
 * [ConnectServer] on the side that was reached.
 *
 * [send] may be called from any thread; [receive] from one reader at a time.
 */
class ConnectSession internal constructor(
    private val socket: Socket,
    private val reader: BufferedReader,
    private val writer: BufferedWriter,
    /** The device on the other end, as it introduced itself. */
    val peer: Hello,
    /** Whether this connection was paired just now, rather than recognised. */
    val newlyPaired: Boolean,
) : Closeable {

    val isOpen: Boolean get() = !socket.isClosed

    /** The other device's network address, to dial it again later. */
    val remoteHost: String? get() = runCatching { socket.inetAddress?.hostAddress }.getOrNull()

    /** Sends [message]; false if the connection has gone. */
    fun send(message: ConnectMessage): Boolean = synchronized(writer) {
        runCatching {
            writer.write(message.toLine())
            writer.newLine()
            writer.flush()
        }.isSuccess
    }

    /**
     * The next message, waiting for it; null once the connection is gone.
     * Lines this version can't read are skipped rather than ending it, so a
     * newer app on the other side can still be steered.
     */
    suspend fun receive(): ConnectMessage? = withContext(Dispatchers.IO) {
        while (true) {
            val line = try {
                with(ConnectLink) { reader.readBoundedLine(ConnectLink.MAX_MESSAGE_CHARS) }
            } catch (_: SocketTimeoutException) {
                // Quiet for a while: see whether it is still there.
                if (!send(Ping)) return@withContext null
                continue
            } catch (_: Exception) {
                null
            } ?: return@withContext null
            val message = connectMessageOf(line)?.sanitized() ?: continue
            if (message == Ping) {
                send(Pong)
                continue
            }
            if (message == Pong) continue
            return@withContext message
        }
        @Suppress("UNREACHABLE_CODE") null
    }

    override fun close() {
        runCatching { socket.close() }
    }
}

/** Why a connection couldn't be made, for the words shown about it. */
class ConnectFailure(val reason: RefusalReason?, message: String) : Exception(message)

object ConnectLink {

    /**
     * Opens a connection to the device at [host]:[port] and proves this one to
     * it: with the key from an earlier pairing if there is one, else with
     * [code] — the four digits the other device is showing.
     *
     * @throws ConnectFailure if the other device refuses, or if there's no key
     *   and no code to pair with.
     */
    suspend fun dial(
        host: String,
        port: Int,
        me: ConnectIdentity,
        keys: ConnectKeys,
        code: String? = null,
        timeoutMs: Int = 5_000,
    ): ConnectSession = withContext(Dispatchers.IO) {
        val socket = Socket()
        try {
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            val myNonce = ConnectPairing.newNonce()
            writer.line(Hello(me.deviceId, me.name, me.kind, nonce = myNonce))
            val peer = reader.readMessage() as? Hello
                ?: throw ConnectFailure(null, "The other device didn't answer as TuneTable.")
            if (peer.protocol != CONNECT_PROTOCOL) {
                throw ConnectFailure(RefusalReason.OLD_PROTOCOL, "The other device runs a different version of TuneTable.")
            }
            val key = keys.keyFor(peer.deviceId)
            val pairing = key == null
            when {
                key != null -> writer.line(Auth(ConnectPairing.proof(key, peer.nonce, myNonce)))
                code != null -> writer.line(PairRequest(ConnectPairing.codeProof(code, peer.nonce, myNonce)))
                else -> throw ConnectFailure(RefusalReason.NOT_PAIRED, "Not paired with this device yet.")
            }
            when (val answer = reader.readMessage()) {
                Welcome -> Unit
                is Refused -> {
                    // A key the other side no longer knows is no use; pairing again starts clean.
                    if (answer.reason == RefusalReason.NOT_PAIRED) keys.forget(peer.deviceId)
                    throw ConnectFailure(answer.reason, "Refused: ${answer.reason}")
                }
                else -> throw ConnectFailure(null, "The other device stopped answering.")
            }
            if (pairing) keys.remember(peer.deviceId, peer.name, ConnectPairing.keyFromCode(code!!, peer.nonce, myNonce))
            // Quiet from here on is normal; the session pings to tell it from gone.
            socket.soTimeout = IDLE_PING_MS
            ConnectSession(socket, reader, writer, peer, newlyPaired = pairing)
        } catch (e: Exception) {
            runCatching { socket.close() }
            if (e is ConnectFailure) throw e
            throw ConnectFailure(null, e.message ?: "Couldn't reach the other device.")
        }
    }

    /** How long a session may hear nothing before it checks the other side is still there. */
    internal const val IDLE_PING_MS = 15_000

    internal fun BufferedWriter.line(message: ConnectMessage) {
        write(message.toLine())
        newLine()
        flush()
    }

    /**
     * One handshake message. Capped, because it is read before the other side has proved
     * anything: a plain readLine would let any device on the network send one endless line
     * and fill this one's memory.
     */
    internal fun BufferedReader.readMessage(): ConnectMessage? =
        readBoundedLine(MAX_HANDSHAKE_CHARS)?.let(::connectMessageOf)

    /** The longest handshake line accepted: a Hello with a long device name fits many times over. */
    internal const val MAX_HANDSHAKE_CHARS = 4_096

    /** The longest message a paired device may send: a running order of [CONNECT_QUEUE_WINDOW] songs fits with room. */
    internal const val MAX_MESSAGE_CHARS = 512 * 1024

    /**
     * The next line, or null at the end of the stream; an [java.io.IOException] if it runs
     * past [max] characters, which ends the connection.
     */
    internal fun BufferedReader.readBoundedLine(max: Int): String? {
        val line = StringBuilder()
        while (true) {
            val c = read()
            when {
                c == -1 -> return if (line.isEmpty()) null else line.toString()
                c == '\n'.code -> return line.toString()
                c == '\r'.code -> Unit
                line.length >= max -> throw java.io.IOException("Connect message too long")
                else -> line.append(c.toChar())
            }
        }
    }
}
