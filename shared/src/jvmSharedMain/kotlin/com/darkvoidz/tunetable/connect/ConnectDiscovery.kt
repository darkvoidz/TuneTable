package com.darkvoidz.tunetable.connect

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** Another TuneTable on the network, as its beacon describes it. */
data class ConnectDevice(
    val deviceId: String,
    val name: String,
    val kind: ConnectDeviceKind,
    val host: String,
    val port: Int,
    val lastSeenMs: Long,
    /** The Connect version its beacon gave. Only the same one as this device's can be connected to. */
    val protocol: Int = CONNECT_PROTOCOL,
) {
    /** Whether this device or that one needs a newer TuneTable before the two can connect. */
    val update: ConnectUpdate get() = when {
        protocol < CONNECT_PROTOCOL -> ConnectUpdate.THEIRS
        protocol > CONNECT_PROTOCOL -> ConnectUpdate.OURS
        else -> ConnectUpdate.NONE
    }
}

/** Which side, if either, has to update TuneTable before two devices can connect. */
enum class ConnectUpdate {
    NONE,
    /** The other device has an older TuneTable. */
    THEIRS,
    /** This device has the older TuneTable. */
    OURS,
}

/** What a beacon carries. */
@Serializable
internal data class Beacon(
    val app: String = BEACON_APP,
    val protocol: Int = CONNECT_PROTOCOL,
    val deviceId: String,
    val name: String,
    val kind: ConnectDeviceKind,
    val port: Int,
)

internal const val BEACON_APP = "tunetable-connect"

/**
 * Finding the other TuneTables on the same network: every [BEACON_EVERY_MS]
 * this one broadcasts a small UDP beacon saying who it is and which port it
 * takes connections on, and it listens for everyone else's. A device not heard
 * from for [FORGET_AFTER_MS] drops off [devices].
 *
 * A broadcast rather than mDNS, because the same few lines then run on the
 * phone and on the PC with nothing to install. Nothing leaves the local
 * network: a broadcast never crosses a router. On Android the app holds a
 * Wi-Fi multicast lock while this runs, or the radio may filter what arrives.
 */
class ConnectDiscovery(
    private val me: ConnectIdentity,
    /** The port this device's [ConnectServer] listens on, announced in the beacon. */
    private val servicePort: Int = CONNECT_PORT,
    private val beaconPort: Int = CONNECT_BEACON_PORT,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _devices = MutableStateFlow<List<ConnectDevice>>(emptyList())

    /** The other devices heard from lately, nearest-in-time first. */
    val devices: StateFlow<List<ConnectDevice>> = _devices.asStateFlow()

    private var socket: DatagramSocket? = null
    private var jobs = emptyList<Job>()
    private var beacon: ByteArray? = null
    /** When each device was last answered directly, so a chatty one isn't answered every time. */
    private val answered = HashMap<String, Long>()

    fun start(scope: CoroutineScope) {
        if (jobs.isNotEmpty()) return
        val udp = DatagramSocket(null).apply {
            reuseAddress = true
            broadcast = true
            bind(InetSocketAddress(beaconPort))
        }
        socket = udp
        val beacon = ConnectJson.encodeToString(
            Beacon.serializer(),
            Beacon(deviceId = me.deviceId, name = me.name, kind = me.kind, port = servicePort),
        ).toByteArray()
        this.beacon = beacon
        jobs = listOf(
            scope.launch(Dispatchers.IO) {
                while (isActive) {
                    for (target in broadcastAddresses()) {
                        runCatching { udp.send(DatagramPacket(beacon, beacon.size, target, beaconPort)) }
                    }
                    forgetStale()
                    delay(BEACON_EVERY_MS)
                }
            },
            scope.launch(Dispatchers.IO) {
                val buffer = ByteArray(1024)
                while (isActive) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    if (runCatching { udp.receive(packet) }.isFailure) break
                    heard(String(packet.data, 0, packet.length, Charsets.UTF_8), packet.address.hostAddress ?: continue)
                }
            },
        )
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        runCatching { socket?.close() }
        socket = null
        _devices.value = emptyList()
    }

    /** A beacon arrived from [host]. Public for tests. */
    fun heard(text: String, host: String) {
        val beacon = runCatching { ConnectJson.decodeFromString(Beacon.serializer(), text) }.getOrNull() ?: return
        if (beacon.app != BEACON_APP || beacon.protocol < 1 || beacon.deviceId == me.deviceId) return
        // Kept even from another Connect version, so the list can say which side needs
        // an update rather than leave the device out; nothing dials it until they match.
        val seen = ConnectDevice(beacon.deviceId, beacon.name, beacon.kind, host, beacon.port, clock(), beacon.protocol)
        _devices.value = (listOf(seen) + _devices.value.filter { it.deviceId != beacon.deviceId })
            .filter { clock() - it.lastSeenMs < FORGET_AFTER_MS }
        if (seen.update == ConnectUpdate.NONE) answer(beacon.deviceId, host)
    }

    /**
     * Sends this device's beacon straight back to one that was just heard.
     * Some routers and phones drop broadcasts in one direction (a phone's
     * Wi-Fi asleep between packets, a router that won't pass them from cable
     * to Wi-Fi); a reply addressed to the device itself still arrives, so
     * hearing either way is enough for both to find each other.
     */
    private fun answer(deviceId: String, host: String) {
        val udp = socket ?: return
        val bytes = beacon ?: return
        val now = clock()
        synchronized(answered) {
            if (now - (answered[deviceId] ?: 0L) < BEACON_EVERY_MS) return
            answered[deviceId] = now
        }
        runCatching { udp.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(host), beaconPort)) }
    }

    private fun forgetStale() {
        val now = clock()
        val kept = _devices.value.filter { now - it.lastSeenMs < FORGET_AFTER_MS }
        if (kept.size != _devices.value.size) _devices.value = kept
    }

    /** Every IPv4 network this device is on, as its broadcast address; the global one as a fallback. */
    private fun broadcastAddresses(): List<InetAddress> {
        val found = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.interfaceAddresses }
                .filter { it.address is Inet4Address }
                .mapNotNull { it.broadcast }
        }.getOrDefault(emptyList())
        return found.ifEmpty { listOf(InetAddress.getByName("255.255.255.255")) }.distinct()
    }

    companion object {
        const val BEACON_EVERY_MS = 2_000L
        const val FORGET_AFTER_MS = 8_000L
    }
}
