package com.darkvoidz.tunetable.data.smb

import com.hierynomus.protocol.transport.TransportException
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The one open session to the configured server. Single-server, like the rest
 * of this app's remote libraries: [SmbAuth] publishes the parameters and
 * drops this pool on every edit, so a changed credential can never keep
 * reading on the old session.
 *
 * All share access funnels through [withShare], which reconnects once when
 * the wire died mid-flight. Only transport failures ([IOException]) retry —
 * a status answer from the server (bad password, no such share) is final and
 * fails fast instead of authenticating twice against a lockout counter.
 */
object SmbConnection {

    private var client: SMBClient? = null
    private var connection: Connection? = null
    private var share: DiskShare? = null

    @Synchronized
    fun invalidate() {
        runCatching { share?.close() }
        runCatching { connection?.close() }
        runCatching { client?.close() }
        share = null
        connection = null
        client = null
    }

    fun <T> withShare(block: (DiskShare) -> T): T {
        return try {
            block(open())
        } catch (e: IOException) {
            invalidate()
            block(open())
        }
    }

    @Synchronized
    private fun open(): DiskShare {
        val live = share
        if (live != null && connection?.isConnected == true) return live
        invalidate()
        val host = SmbAuth.host
        val shareName = SmbAuth.share
        require(host.isNotBlank() && shareName.isNotBlank()) { "SMB is not configured" }
        val (newClient, session) = session(host, SmbAuth.port, SmbAuth.username, SmbAuth.password)
        try {
            val diskShare = session.connectShare(shareName) as? DiskShare
                ?: throw SmbException("\"$shareName\" is not a file share")
            client = newClient
            connection = session.connection
            share = diskShare
            return diskShare
        } catch (e: Throwable) {
            runCatching { newClient.close() }
            throw e
        }
    }

    /**
     * A signed-in session on a server, of the caller's own: closing the client
     * ends it. Nothing here touches the pooled one, so trying a server out
     * never disturbs the library that is playing. A host saved by name is
     * found where it is now — see [SmbDiscovery.addressFor].
     */
    fun session(host: String, port: Int, username: String, password: String, timeoutSeconds: Long = 30): Pair<SMBClient, Session> {
        // Read, write and transact (negotiate, sign-in, RPC) alike; the TCP
        // connect itself is smbj's 5 s.
        val config = SmbConfig.builder()
            .withTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .build()
        val newClient = SMBClient(config)
        try {
            val address = SmbDiscovery.addressFor(host)
            val newConnection = try {
                newClient.connect(address, port)
            } catch (e: TransportException) {
                // smbj speaks SMB2 and up; an SMB1-only server takes the
                // connection, then fails the negotiate. A refused or timed-out
                // connect is not that, and is not worth a second knock.
                if (SmbDiscovery.isSmb1Only(address, port)) throw Smb1OnlyException()
                throw e
            }
            return newClient to newConnection.authenticate(authFor(username, password))
        } catch (e: Throwable) {
            runCatching { newClient.close() }
            throw e
        }
    }

    /**
     * Never anonymous(): smbj 0.15 derives SMB3 keys from a session key an
     * anonymous login has none of, and crashes on servers that do not flag
     * the session as null (Samba) - hierynomus/smbj#872. Guest sends a real
     * NTLMv2 exchange and lands on the guest path smbj handles.
     */
    internal fun authFor(username: String, password: String): AuthenticationContext {
        if (username.isBlank() && password.isBlank()) return AuthenticationContext.guest()
        // DOMAIN\user names an account in a domain. user@domain is left whole:
        // NTLM takes it as is, and a Microsoft account signs in that way.
        val user = username.trim()
        val domain = user.substringBefore('\\', "")
        return AuthenticationContext(user.substringAfter('\\'), password.toCharArray(), domain)
    }

    open class SmbException(message: String) : IOException(message)

    /** The server speaks only SMB1, which smbj (and so this app) cannot. */
    class Smb1OnlyException : SmbException("This server only supports SMB1")
}
