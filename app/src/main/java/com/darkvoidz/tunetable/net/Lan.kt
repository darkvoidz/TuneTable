package com.darkvoidz.tunetable.net

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume

/**
 * The local network, for the things on it the app talks to directly: WiiM
 * speakers and SMB servers being looked for.
 *
 * The app refuses cleartext HTTP (`usesCleartextTraffic="false"`), and that
 * stays so. Devices on a home network often speak nothing else, so [get] is a
 * small HTTP/1.1 client on a plain socket, which that flag does not govern, and
 * it refuses every address that is not on the LAN — see [isPrivate]. Its TLS
 * mode trusts any certificate for the same reason: a speaker's is self-signed,
 * and only a LAN address is ever reached that way.
 *
 * Sockets are bound to the Wi-Fi network rather than the default one, so a
 * VPN on the phone does not swallow them.
 */
object Lan {
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
    }

    /** RFC 1918 and link-local IPv4, link-local and unique-local IPv6. Never the internet, never loopback. */
    fun isPrivate(address: InetAddress): Boolean = when (address) {
        is Inet4Address -> address.isSiteLocalAddress || address.isLinkLocalAddress
        is Inet6Address -> address.isLinkLocalAddress || (address.address[0].toInt() and 0xFE) == 0xFC
        else -> false
    }

    /** Only for address literals: a name is never looked up here. */
    fun isPrivate(host: String): Boolean {
        val literal = IPV4.matches(host) || ':' in host
        return literal && runCatching { isPrivate(InetAddress.getByName(host)) }.getOrDefault(false)
    }

    private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

    /** The Wi-Fi or Ethernet network this phone is on, with its IPv4 address. */
    class Link(val network: Network?, val address: Inet4Address, val prefix: Int) {
        val broadcast: InetAddress get() = toAddress(toInt(address) or ((1L shl (32 - prefix)) - 1).toInt())

        /** Every other host worth knocking on: the subnet, or the phone's /24 of a bigger one. */
        fun hosts(): List<InetAddress> = sweepRange(toInt(address), prefix)
            .filter { it != toInt(address) }
            .map(::toAddress)
    }

    @Suppress("DEPRECATION")
    fun link(): Link? {
        if (!::app.isInitialized) return null
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return null
        for (network in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            // A VPN reports the transports of the network under it as well as its own.
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            ) continue
            val linkAddress = cm.getLinkProperties(network)?.linkAddresses
                ?.firstOrNull { it.address is Inet4Address } ?: continue
            return Link(network, linkAddress.address as Inet4Address, linkAddress.prefixLength)
        }
        return null
    }

    /** Runs [block] with Wi-Fi multicast reception on, which some phones filter otherwise. */
    suspend fun <T> withMulticast(block: suspend () -> T): T {
        val lock = if (!::app.isInitialized) null else app.getSystemService(WifiManager::class.java)
            ?.createMulticastLock("tunetable-lan")
            ?.apply { setReferenceCounted(true) }
        runCatching { lock?.acquire() }
        try {
            return block()
        } finally {
            runCatching { lock?.release() }
        }
    }

    // ---- HTTP ---------------------------------------------------------------

    class Response(val code: Int, val body: String)

    /** One GET to a LAN [host] (an address literal), or an exception. */
    fun get(host: String, port: Int, path: String, tls: Boolean, timeoutMs: Int = 2_500): Response {
        require(isPrivate(host)) { "$host is not on the local network" }
        val address = InetAddress.getByName(host)
        val raw = link()?.network?.socketFactory?.createSocket() ?: Socket()
        raw.use {
            raw.connect(InetSocketAddress(address, port), timeoutMs)
            raw.soTimeout = timeoutMs
            val socket = if (tls) {
                (TRUST_ANY.socketFactory.createSocket(raw, host, port, true) as SSLSocket).apply { startHandshake() }
            } else {
                raw
            }
            socket.use {
                val hostHeader = if (':' in host) "[$host]" else host
                socket.getOutputStream().apply {
                    write("GET $path HTTP/1.1\r\nHost: $hostHeader\r\nConnection: close\r\nAccept: */*\r\n\r\n".toByteArray())
                    flush()
                }
                val out = ByteArrayOutputStream()
                val input = socket.getInputStream()
                val buffer = ByteArray(8192)
                // Until the server closes, or the reply is whole: not every
                // device's server honours Connection: close.
                while (out.size() < MAX_BODY && !isComplete(out.toByteArray())) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
                return parseResponse(out.toByteArray())
            }
        }
    }

    /** Whether [bytes] hold a whole reply by its Content-Length or final chunk. */
    internal fun isComplete(bytes: ByteArray): Boolean {
        val text = String(bytes, Charsets.ISO_8859_1)
        val split = text.indexOf("\r\n\r\n").takeIf { it >= 0 } ?: return false
        val head = text.substring(0, split).lowercase().split("\r\n")
        if (head.any { it.startsWith("transfer-encoding:") && "chunked" in it }) return text.endsWith("0\r\n\r\n")
        val length = head.firstOrNull { it.startsWith("content-length:") }?.substringAfter(':')?.trim()?.toIntOrNull() ?: return false
        return bytes.size - split - 4 >= length
    }

    internal fun parseResponse(bytes: ByteArray): Response {
        val text = String(bytes, Charsets.ISO_8859_1)
        val split = text.indexOf("\r\n\r\n").takeIf { it >= 0 } ?: throw java.io.IOException("Malformed HTTP reply")
        val head = text.substring(0, split).split("\r\n")
        val code = head.first().split(' ').getOrNull(1)?.toIntOrNull() ?: throw java.io.IOException("Malformed HTTP reply")
        val chunked = head.drop(1).any {
            it.substringBefore(':').trim().equals("transfer-encoding", true) && "chunked" in it.lowercase()
        }
        var body = bytes.copyOfRange(split + 4, bytes.size)
        if (chunked) {
            val decoded = ByteArrayOutputStream()
            var at = 0
            while (at < body.size) {
                val lineEnd = (at until body.size - 1).firstOrNull { body[it] == '\r'.code.toByte() && body[it + 1] == '\n'.code.toByte() } ?: break
                val size = String(body, at, lineEnd - at, Charsets.ISO_8859_1).substringBefore(';').trim().toIntOrNull(16) ?: break
                if (size <= 0) break
                val start = lineEnd + 2
                decoded.write(body, start, minOf(size, body.size - start))
                at = start + size + 2
            }
            body = decoded.toByteArray()
        }
        return Response(code, String(body, Charsets.UTF_8))
    }

    private const val MAX_BODY = 256 * 1024

    @delegate:SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private val TRUST_ANY: SSLContext by lazy {
        SSLContext.getInstance("TLS").apply {
            init(
                null,
                arrayOf(object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                }),
                null,
            )
        }
    }

    // ---- Finding things -----------------------------------------------------

    /**
     * Runs one discovery source, and false instead of an exception when it
     * failed — a VPN in lockdown refusing the Wi-Fi socket, a phone that
     * forbids broadcasts. Discovery runs from UI scopes, where anything thrown
     * would end the app.
     */
    suspend fun quietly(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Lan", "Discovery source failed: $e")
        false
    }

    /** Every [type] service announced over mDNS, as (instance name, address), until cancelled. */
    fun browse(type: String): Flow<Pair<String, InetAddress>> = callbackFlow {
        val nsd = (if (::app.isInitialized) app.getSystemService(NsdManager::class.java) else null)
            ?: run { close(); return@callbackFlow }
        val found = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) { found.trySend(info) }
            override fun onServiceLost(info: NsdServiceInfo) = Unit
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        // One resolve at a time: older Android fails a second one while the first is running.
        launch {
            for (info in found) {
                resolve(nsd, info)?.let { trySend(info.serviceName to it) }
            }
        }
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }
        awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): InetAddress? = withTimeoutOrNull(3_000) {
        suspendCancellableCoroutine { cont ->
            runCatching {
                nsd.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        if (cont.isActive) cont.resume(info.host)
                    }
                })
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    }

    /** Addresses of whatever answers an SSDP M-SEARCH for [target] within [waitMs]; throws when it cannot be sent. */
    suspend fun ssdp(target: String, waitMs: Int = 2_500): Set<String> = withContext(Dispatchers.IO) {
        val found = mutableSetOf<String>()
        DatagramSocket().use { socket ->
            link()?.network?.bindSocket(socket)
            val message = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\n" +
                "MX: 2\r\nST: $target\r\n\r\n").toByteArray()
            val group = InetSocketAddress("239.255.255.250", 1900)
            repeat(2) { socket.send(DatagramPacket(message, message.size, group)) }
            val deadline = System.currentTimeMillis() + waitMs
            val buffer = ByteArray(2048)
            while (true) {
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) break
                socket.soTimeout = left.toInt()
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    break
                }
                val headers = ssdpHeaders(String(packet.data, 0, packet.length, Charsets.UTF_8)) ?: continue
                found += locationHost(headers["location"]) ?: packet.address.hostAddress ?: continue
            }
        }
        found
    }

    /** A 200 reply's headers, keys lower-cased; null for anything else (a NOTIFY, an M-SEARCH). */
    internal fun ssdpHeaders(text: String): Map<String, String>? {
        val lines = text.split("\r\n", "\n")
        if (!lines.first().startsWith("HTTP/1.1 200")) return null
        return lines.drop(1).filter { ':' in it }.associate {
            it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim()
        }
    }

    internal fun locationHost(location: String?): String? =
        location?.let { runCatching { java.net.URI(it).host?.trim('[', ']') }.getOrNull() }

    /** The hosts on this subnet with any of [ports] open. */
    suspend fun sweep(ports: List<Int>, timeoutMs: Int = 350): List<String> = coroutineScope {
        val link = link() ?: return@coroutineScope emptyList()
        val gate = Semaphore(64)
        link.hosts().map { host ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    host.hostAddress?.takeIf { ports.any { port -> isOpen(link.network, host, port, timeoutMs) } }
                }
            }
        }.awaitAll().filterNotNull()
    }

    fun isOpen(network: Network?, host: InetAddress, port: Int, timeoutMs: Int): Boolean = runCatching {
        (network?.socketFactory?.createSocket() ?: Socket()).use { it.connect(InetSocketAddress(host, port), timeoutMs) }
    }.isSuccess

    /** The addresses to sweep, as ints: the subnet if it is a /24 or smaller, else the /24 around [address]. */
    internal fun sweepRange(address: Int, prefix: Int): List<Int> {
        val bits = 32 - prefix.coerceIn(24, 30)
        val network = address and (-1 shl bits)
        return (1 until (1 shl bits) - 1).map { network or it }
    }

    internal fun toInt(address: InetAddress): Int =
        address.address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }

    internal fun toAddress(value: Int): InetAddress =
        InetAddress.getByAddress(byteArrayOf((value ushr 24).toByte(), (value ushr 16).toByte(), (value ushr 8).toByte(), value.toByte()))
}
