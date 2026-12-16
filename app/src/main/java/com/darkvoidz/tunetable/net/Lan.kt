package com.darkvoidz.tunetable.net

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
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.resume

/**
 * The local network, for the things on it the app looks for directly: SMB
 * servers.
 *
 * Sockets are bound to the Wi-Fi network rather than the default one, so a
 * VPN on the phone does not swallow them.
 */
object Lan {
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
    }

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
