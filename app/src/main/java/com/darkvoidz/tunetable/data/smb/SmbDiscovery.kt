package com.darkvoidz.tunetable.data.smb

import android.util.Log
import com.darkvoidz.tunetable.net.Lan
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ImpersonationLevel
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.PipeShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.EnumSet
import kotlin.random.Random

/**
 * Finding SMB servers on this network, and what is on them, for the setup
 * flow — and finding a server saved by name again when its address changes.
 *
 * Three sources at once: mDNS `_smb._tcp` (Macs, most NAS boxes, Samba with
 * Avahi), a NetBIOS node-status broadcast (Windows, Samba, NAS boxes, routers)
 * and a sweep of port 445, which finds what the other two miss when multicast
 * is filtered. WS-Discovery is left out: what answers it (Windows, `wsdd`)
 * also answers NetBIOS or the sweep, and naming it would need yet another
 * protocol.
 *
 * Everything here opens sessions of its own ([SmbConnection.session]) and
 * never touches the configured one.
 */
object SmbDiscovery {

    data class Host(
        val name: String,
        val address: String,
        val netbiosName: String? = null,
        val fromMdns: Boolean = false,
    ) {
        /**
         * What to save as the server. Track ids are built from it, so a name
         * that survives a new DHCP lease beats the address it has today.
         */
        val saveAs: String get() = netbiosName?.lowercase() ?: address
    }

    /**
     * Every server found so far, until cancelled. Never fails: a source that
     * cannot run here (a VPN in lockdown refusing the Wi-Fi socket, a phone
     * that forbids broadcasts) just finds nothing.
     */
    fun scan(): Flow<List<Host>> = channelFlow {
        val hits = Channel<Host>(Channel.UNLIMITED)
        launch {
            var all = emptyList<Host>()
            for (hit in hits) {
                all = merge(all, hit)
                send(all)
            }
        }
        try {
            Lan.withMulticast {
                coroutineScope {
                    launch {
                        Lan.quietly {
                            Lan.browse("_smb._tcp").collect { (name, address) ->
                                if (address !is Inet4Address) return@collect
                                val ip = address.hostAddress ?: return@collect
                                launch(Dispatchers.IO) { hits.send(Host(name, ip, nodeStatus(ip), fromMdns = true)) }
                            }
                        }
                    }
                    launch(Dispatchers.IO) {
                        Lan.quietly { nodeStatusBroadcast().forEach { (ip, name) -> hits.send(Host(name, ip, name)) } }
                    }
                    launch(Dispatchers.IO) {
                        delay(2_000)
                        Lan.quietly {
                            Lan.sweep(listOf(SmbConfig.DEFAULT_PORT)).forEach { ip ->
                                launch { hits.send(nodeStatus(ip).let { Host(it ?: ip, ip, it) }) }
                            }
                        }
                    }
                }
            }
        } finally {
            hits.close()
        }
    }

    /**
     * One more sighting folded into [hosts]. The same address, or the same
     * name (NetBIOS cuts names at 15 characters), is the same server; the
     * mDNS name is the one shown when there is one.
     */
    internal fun merge(hosts: List<Host>, hit: Host): List<Host> {
        val at = hosts.indexOfFirst { it.address == hit.address || (nameKey(it).isNotEmpty() && nameKey(it) == nameKey(hit)) }
        if (at < 0) return (hosts + hit).sortedBy { it.name.lowercase() }
        val old = hosts[at]
        val merged = old.copy(
            name = if (hit.fromMdns || old.name == old.address) hit.name else old.name,
            netbiosName = old.netbiosName ?: hit.netbiosName,
            fromMdns = old.fromMdns || hit.fromMdns,
        )
        return hosts.toMutableList().apply { set(at, merged) }.sortedBy { it.name.lowercase() }
    }

    private fun nameKey(host: Host): String =
        (host.netbiosName ?: host.name.takeIf { it != host.address }).orEmpty()
            .lowercase().removeSuffix(".").removeSuffix(".local").take(15)

    /**
     * Where [host] is now. An address or a dotted name is left to the system
     * resolver; a bare name is asked for over NetBIOS, which is where a name
     * found by [scan] came from, and handed on as is when nothing answers.
     */
    fun addressFor(host: String): String {
        if (host.any { it == '.' || it == ':' }) return host
        return runCatching { nameQuery(host) }.getOrNull() ?: host
    }

    // ---- Shares and folders --------------------------------------------------

    /**
     * The disk shares on [host], admin and hidden ones left out. Signs in as
     * guest with blank credentials. A refused sign-in is the server's
     * [SMBApiException]; anything that goes wrong after it, listing included,
     * is an [SmbConnection.SmbException] — the share can still be typed.
     */
    suspend fun listShares(host: String, username: String, password: String): List<String> = withContext(Dispatchers.IO) {
        val (name, port) = SmbConfig.splitHostPort(host)
        val (client, session) = SmbConnection.session(name, port, username, password, timeoutSeconds = 8)
        client.use {
            try {
                (session.connectShare("IPC$") as PipeShare).use { ipc ->
                    ipc.open(
                        "srvsvc",
                        SMB2ImpersonationLevel.Impersonation,
                        EnumSet.of(AccessMask.MAXIMUM_ALLOWED),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null,
                    ).use { pipe ->
                        pipe.transact(RPC_BIND)
                        var reply = pipe.transact(SHARE_ENUM_REQUEST)
                        var stub = rpcStub(reply)
                        while (stub == null) {
                            val more = ByteArray(65_536)
                            val read = pipe.read(more)
                            if (read <= 0) break
                            reply += more.copyOf(read)
                            stub = rpcStub(reply)
                        }
                        parseShareEnum(stub ?: throw SmbConnection.SmbException("The server did not list its shares"))
                    }
                }
            } catch (e: SMBApiException) {
                throw SmbConnection.SmbException("The server did not list its shares (${e.status})")
            }
        }
    }

    /** The folders directly inside [path] of [share]. */
    suspend fun listFolders(host: String, share: String, path: String, username: String, password: String): List<String> =
        withContext(Dispatchers.IO) {
            val (name, port) = SmbConfig.splitHostPort(host)
            val (client, session) = SmbConnection.session(name, port, username, password, timeoutSeconds = 8)
            client.use {
                val disk = session.connectShare(share) as? DiskShare
                    ?: throw SmbConnection.SmbException("\"$share\" is not a file share")
                disk.use {
                    SmbClient.listDir(disk, path)
                        .filter { it.isDirectory && !it.path.startsWith(".") && !it.path.startsWith("$") }
                        .map { it.path }
                        .sortedBy { it.lowercase() }
                }
            }
        }

    /**
     * MS-SRVS NetrShareEnum, level 1, over the `srvsvc` pipe: a DCE/RPC bind
     * and one request. smbj has no RPC client, and the library that adds one
     * brings Guava and two Commons jars for what is these two packets.
     */
    private val RPC_BIND = hex(
        "05000b03100000004800000001000000b810b81000000000010000000000010" +
            "0c84f324b7016d30112785a47bf6ee18803000000045d888aeb1cc9119fe808002b10486002000000",
    )

    private val SHARE_ENUM_REQUEST = hex(
        "05000003100000003800000002000000200000000000" + "0f00" +
            // ServerName NULL; level 1; union arm 1; container pointer;
            // EntriesRead 0, Buffer NULL; no length limit; ResumeHandle NULL.
            "00000000" + "01000000" + "01000000" + "04000200" + "00000000" + "00000000" + "ffffffff" + "00000000",
    )

    /** The stub of a response, its fragments joined; null until the last fragment is in. */
    internal fun rpcStub(pdus: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream()
        var at = 0
        while (at + 24 <= pdus.size) {
            if (pdus[at + 2].toInt() == 3) throw SmbConnection.SmbException("The server refused to list its shares")
            val length = (pdus[at + 8].toInt() and 0xFF) or ((pdus[at + 9].toInt() and 0xFF) shl 8)
            if (length < 24) throw SmbConnection.SmbException("The server's share list is malformed")
            if (at + length > pdus.size) return null
            out.write(pdus, at + 24, length - 24)
            val last = pdus[at + 3].toInt() and 0x02 != 0
            at += length
            if (last) return out.toByteArray()
        }
        return null
    }

    /** The disk shares in a NetrShareEnum level-1 reply stub. */
    internal fun parseShareEnum(stub: ByteArray): List<String> {
        val b = ByteBuffer.wrap(stub).order(ByteOrder.LITTLE_ENDIAN)
        b.int // level
        b.int // union arm
        if (b.int == 0) return emptyList() // container
        val count = b.int
        if (b.int == 0 || count == 0) return emptyList() // buffer
        // A count or length the stub cannot hold is a broken reply, not an allocation to try.
        if (count !in 0..stub.size / 12) throw SmbConnection.SmbException("The server's share list is malformed")
        b.int // max count
        class Entry(val name: Int, val type: Int, val remark: Int)
        val entries = List(count) { Entry(b.int, b.int, b.int) }
        val shares = mutableListOf<String>()
        for (entry in entries) {
            val name = if (entry.name != 0) readString(b) else null
            if (entry.remark != 0) readString(b)
            // STYPE_DISKTREE, not flagged special (C$, ADMIN$) and not hidden.
            if (name != null && entry.type == 0 && !name.endsWith("$")) shares += name
        }
        return shares.sortedBy { it.lowercase() }
    }

    private fun readString(b: ByteBuffer): String {
        b.int // max count
        b.int // offset
        val chars = b.int
        if (chars !in 0..b.remaining() / 2) throw SmbConnection.SmbException("The server's share list is malformed")
        val bytes = ByteArray(chars * 2).also(b::get)
        if ((chars * 2) % 4 != 0) b.position(b.position() + 2)
        return String(bytes, Charsets.UTF_16LE).trimEnd('\u0000')
    }

    /**
     * Whether [address] answers an SMB1 negotiate that also offers SMB2 with
     * an SMB1 reply — it has nothing newer. Asked only after smbj failed.
     */
    fun isSmb1Only(address: String, port: Int): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(address, port), 3_000)
            socket.soTimeout = 3_000
            socket.getOutputStream().write(SMB1_NEGOTIATE)
            val head = ByteArray(8)
            var read = 0
            while (read < head.size) {
                val n = socket.getInputStream().read(head, read, head.size - read)
                if (n < 0) break
                read += n
            }
            read == 8 && head[4] == 0xFF.toByte() && head[5] == 'S'.code.toByte()
        }
    }.getOrDefault(false)

    private val SMB1_NEGOTIATE: ByteArray = run {
        val dialects = listOf("NT LM 0.12", "SMB 2.002", "SMB 2.???")
            .fold(ByteArrayOutputStream()) { out, d -> out.apply { write(2); write(d.toByteArray()); write(0) } }
            .toByteArray()
        val smb = hex("ff534d4272000000001853c8000000000000000000000000fffffeff00000000") +
            byteArrayOf(0, dialects.size.toByte(), (dialects.size shr 8).toByte()) + dialects
        byteArrayOf(0, 0, (smb.size shr 8).toByte(), smb.size.toByte()) + smb
    }

    // ---- NetBIOS (RFC 1002) --------------------------------------------------

    /** (address, server name) of every NetBIOS file server that answers a broadcast. */
    private fun nodeStatusBroadcast(): List<Pair<String, String>> {
        val link = Lan.link() ?: return emptyList()
        val found = mutableListOf<Pair<String, String>>()
        udp(link.broadcast, nbRequest(Random.nextInt(0xFFFF), "*", 0, NBSTAT, broadcast = true), sends = 2, waitMs = 2_500) { packet ->
            val ip = packet.address.hostAddress
            parseNodeStatus(packet.data.copyOf(packet.length))?.let { name -> if (ip != null) found += ip to name }
            false
        }
        return found.distinctBy { it.first }
    }

    /** The file-server name [ip] gives itself over NetBIOS, if it does. */
    private fun nodeStatus(ip: String): String? {
        var name: String? = null
        udp(InetAddress.getByName(ip), nbRequest(Random.nextInt(0xFFFF), "*", 0, NBSTAT, broadcast = false), sends = 1, waitMs = 1_000) {
            name = parseNodeStatus(it.data.copyOf(it.length))
            name != null
        }
        return name
    }

    /** Where the file server called [name] is, asked by broadcast. */
    private fun nameQuery(name: String): String? {
        val link = Lan.link() ?: return null
        var address: String? = null
        udp(link.broadcast, nbRequest(Random.nextInt(0xFFFF), name, 0x20, NB, broadcast = true), sends = 2, waitMs = 1_500) {
            address = parseNameQuery(it.data.copyOf(it.length))
            address != null
        }
        return address
    }

    /** Sends [payload] to port 137 and hands replies to [onReply] until it says stop. Never throws: a failed send is silence. */
    private fun udp(to: InetAddress, payload: ByteArray, sends: Int, waitMs: Int, onReply: (DatagramPacket) -> Boolean) {
        try {
            DatagramSocket().use { socket ->
                Lan.link()?.network?.bindSocket(socket)
                socket.broadcast = true
                val deadline = System.currentTimeMillis() + waitMs
                var nextSend = 0L
                var sent = 0
                val buffer = ByteArray(1500)
                while (true) {
                    val now = System.currentTimeMillis()
                    if (now >= deadline) break
                    if (sent < sends && now >= nextSend) {
                        socket.send(DatagramPacket(payload, payload.size, to, 137))
                        sent++
                        nextSend = now + 800
                    }
                    socket.soTimeout = (minOf(deadline, if (sent < sends) nextSend else deadline) - now).toInt().coerceAtLeast(1)
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    if (onReply(packet)) break
                }
            }
        } catch (e: Exception) {
            Log.w("SmbDiscovery", "NetBIOS to $to failed: $e")
        }
    }

    private const val NB = 0x20
    private const val NBSTAT = 0x21

    /** A name query or node-status request for [name] with [suffix] — `*` for "whoever you are". */
    internal fun nbRequest(id: Int, name: String, suffix: Int, type: Int, broadcast: Boolean): ByteArray {
        val pad = if (name == "*") 0 else ' '.code
        val raw = IntArray(16) { i -> if (i == 15) suffix else name.uppercase().getOrNull(i)?.code ?: pad }
        val encoded = raw.flatMap { listOf('A'.code + (it shr 4), 'A'.code + (it and 0xF)) }
        val flags = (if (type == NB) 0x0100 else 0) or (if (broadcast) 0x0010 else 0)
        return ByteBuffer.allocate(12 + 34 + 4).apply {
            putShort(id.toShort()); putShort(flags.toShort())
            putShort(1); putShort(0); putShort(0); putShort(0)
            put(0x20); encoded.forEach { put(it.toByte()) }; put(0)
            putShort(type.toShort()); putShort(1)
        }.array()
    }

    /** The answer's type and its data, or null for anything that is not one reply. */
    private fun answer(bytes: ByteArray): Pair<Int, ByteBuffer>? = runCatching {
        val b = ByteBuffer.wrap(bytes)
        if (bytes.size < 12 || bytes[2].toInt() and 0x80 == 0) return null
        if (b.getShort(6).toInt() == 0) return null
        b.position(12)
        while (true) {
            val len = b.get().toInt() and 0xFF
            if (len == 0) break
            if (len and 0xC0 == 0xC0) { b.get(); break }
            b.position(b.position() + len)
        }
        val type = b.short.toInt() and 0xFFFF
        b.short // class
        b.int // ttl
        val length = b.short.toInt() and 0xFFFF
        if (b.remaining() < length) return null
        type to ByteBuffer.wrap(bytes, b.position(), length).slice()
    }.getOrNull()

    /** The file-server (`<20>`) name in a node-status reply, else its machine (`<00>`) name. */
    internal fun parseNodeStatus(bytes: ByteArray): String? {
        val (type, data) = answer(bytes) ?: return null
        if (type != NBSTAT || data.remaining() < 1) return null
        val count = data.get().toInt() and 0xFF
        val names = (0 until count).mapNotNull {
            if (data.remaining() < 18) return@mapNotNull null
            val name = ByteArray(15).also(data::get).toString(Charsets.ISO_8859_1).trimEnd(' ', '\u0000')
            val suffix = data.get().toInt() and 0xFF
            val group = data.short.toInt() and 0x8000 != 0
            Triple(name, suffix, group)
        }
        val unique = names.filter { !it.third && it.first.isNotBlank() }
        return (unique.firstOrNull { it.second == 0x20 } ?: unique.firstOrNull { it.second == 0 })?.first
    }

    internal fun parseNameQuery(bytes: ByteArray): String? {
        val (type, data) = answer(bytes) ?: return null
        if (type != NB || data.remaining() < 6) return null
        data.short // flags
        return InetAddress.getByAddress(ByteArray(4).also(data::get)).hostAddress
    }

    private fun hex(text: String): ByteArray = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
