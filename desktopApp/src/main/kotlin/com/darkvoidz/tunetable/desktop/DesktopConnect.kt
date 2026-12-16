package com.darkvoidz.tunetable.desktop

import com.darkvoidz.tunetable.connect.Command
import com.darkvoidz.tunetable.connect.ConnectDevice
import com.darkvoidz.tunetable.connect.ConnectDeviceKind
import com.darkvoidz.tunetable.connect.ConnectDiscovery
import com.darkvoidz.tunetable.connect.ConnectFailure
import com.darkvoidz.tunetable.connect.ConnectIdentity
import com.darkvoidz.tunetable.connect.ConnectKeys
import com.darkvoidz.tunetable.connect.ConnectLink
import com.darkvoidz.tunetable.connect.ConnectMessage
import com.darkvoidz.tunetable.connect.ConnectPairing
import com.darkvoidz.tunetable.connect.ConnectServer
import com.darkvoidz.tunetable.connect.ConnectSession
import com.darkvoidz.tunetable.connect.HandBack
import com.darkvoidz.tunetable.connect.QueueUpdate
import com.darkvoidz.tunetable.connect.NowPlaying
import com.darkvoidz.tunetable.connect.TakeOver
import com.darkvoidz.tunetable.connect.CONNECT_PORT
import java.net.InetAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.darkvoidz.tunetable.connect.RefusalReason
import com.darkvoidz.tunetable.connect.ConnectSong
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * TuneTable Connect, on the PC: the phones on this Wi-Fi, which of them are
 * paired, and — when the music has been moved to one — which, and what it is
 * playing there.
 *
 * The window hands this a [Player] — its own play, pause, skip, seek and
 * "play these" — and calls [publish] whenever what it plays changes. In
 * return, a paired phone can steer this PC, and this PC can steer the phone
 * while the music is there ([remote] not null): the window's controls send
 * [command] instead of acting here.
 *
 * Pairing starts on the phone: this PC shows the code ([showCode]) and the
 * phone dials in with it. After that either side can reach the other.
 */
internal object DesktopConnect {

    /** What the window does when a phone asks. */
    interface Player {
        fun command(command: Command)
        /** Start playing [takeOver]'s queue here, from its song and position. */
        fun takeOver(takeOver: TakeOver)
        /** What plays here now, to hand to another device; null if nothing does. */
        fun snapshot(): TakeOver?
        /** The music has gone to another device: stop it here. */
        fun stopHere()
        /** The phone steering this PC changed the queue: take [order] after the playing song. */
        fun followOrder(order: List<ConnectSong>)
        /** What the phone the music is on reports: this PC's queue follows it. */
        fun followRemote(state: NowPlaying)
    }

    data class Peer(
        val deviceId: String,
        val name: String,
        val kind: ConnectDeviceKind,
        val nearby: Boolean,
        val paired: Boolean,
        val connected: Boolean,
        /** Heard, but on another Connect version: which side has to update first. */
        val update: com.darkvoidz.tunetable.connect.ConnectUpdate = com.darkvoidz.tunetable.connect.ConnectUpdate.NONE,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val persistence by lazy { DesktopPersistence() }
    private var started = false
    private var player: Player? = null

    private val me by lazy {
        val id = persistence.string(KEY_DEVICE_ID).ifBlank {
            ConnectPairing.newDeviceId().also { persistence.saveString(KEY_DEVICE_ID, it) }
        }
        val host = runCatching { InetAddress.getLocalHost().hostName }.getOrNull()
            ?.substringBefore('.')?.takeIf { it.isNotBlank() && it != "localhost" }
        ConnectIdentity(id, host ?: "PC", ConnectDeviceKind.DESKTOP)
    }

    private val keys: StoredKeys by lazy { StoredKeys(persistence) }
    private val addresses: StoredAddresses by lazy { StoredAddresses(persistence) }
    private val server by lazy { ConnectServer(me, keys, CONNECT_PORT) { adopt(it) } }
    private val discovery by lazy { ConnectDiscovery(me, CONNECT_PORT) }

    private val sessions = MutableStateFlow<Map<String, ConnectSession>>(emptyMap())

    /** Whether any phone is connected: nothing is reported, or watched for reporting, without one. */
    val hasSessions: StateFlow<Boolean> = sessions.map { it.isNotEmpty() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)
    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    private val _remote = MutableStateFlow<String?>(null)
    private val _remoteState = MutableStateFlow<NowPlaying?>(null)
    private val _code = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<String?>(null)

    /** Phones nearby or paired, for the Play on list. */
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    /** The device the music has been moved to, or null while it plays here. */
    val remote: StateFlow<String?> = _remote.asStateFlow()

    /** What [remote] is playing, as it last said. */
    val remoteState: StateFlow<NowPlaying?> = _remoteState.asStateFlow()

    /** The pairing code on show, or null. */
    val code: StateFlow<String?> = _code.asStateFlow()

    /** The last thing that went wrong, for a line under the list. */
    val error: StateFlow<String?> = _error.asStateFlow()

    val thisDeviceName: String get() = me.name

    /** Whether Play on is open — the window draws it over everything else. */
    val dialogOpen = MutableStateFlow(false)

    fun start(player: Player) {
        this.player = player
        if (started) return
        started = true
        runCatching { server.start(scope) }.onFailure { _error.value = "Connect couldn't open its port: ${it.message}" }
        runCatching { discovery.start(scope) }
        scope.launch { discovery.devices.collect { refreshPeers() } }
        scope.launch { keepAddressedPhones() }
    }

    /**
     * Pairs with a phone this PC can't hear on the network — one on another
     * router, as on an office network — by the address and code it shows
     * (player → audio output → Connect a PC). The phone is remembered by its
     * address and reconnected to from then on. Null when it worked, else what
     * went wrong, for the line under the form.
     */
    suspend fun addByAddress(host: String, code: String): String? {
        val address = host.trim()
        if (address.isEmpty() || code.length != 4) return "Type the phone's address and its 4-digit code."
        return try {
            val session = ConnectLink.dial(address, CONNECT_PORT, me, keys, code)
            addresses.save(session.peer.deviceId, address)
            adopt(session)
            null
        } catch (e: ConnectFailure) {
            when (e.reason) {
                RefusalReason.WRONG_CODE -> "That code didn't match. Check the phone and try again."
                RefusalReason.TOO_MANY_TRIES, RefusalReason.NO_CODE_SHOWN -> "The code ran out. Open Connect a PC on the phone again."
                else -> "Couldn't reach $address. Is TuneTable open on the phone, on the same network?"
            }
        }
    }

    /** Reconnects, quietly, to the phones paired by address whenever they are reachable and not connected. */
    private suspend fun keepAddressedPhones() {
        while (true) {
            for ((id, host) in addresses.all()) {
                if (sessions.value[id]?.isOpen == true || keys.keyFor(id) == null) continue
                runCatching { ConnectLink.dial(host, CONNECT_PORT, me, keys, timeoutMs = 2_000) }.getOrNull()?.let(::adopt)
            }
            kotlinx.coroutines.delay(RECONNECT_EVERY_MS)
        }
    }

    fun showCode(): String = server.showCode().also { _code.value = it }

    fun hideCode() {
        server.hideCode()
        _code.value = null
    }

    fun forget(deviceId: String) {
        keys.forget(deviceId)
        addresses.forget(deviceId)
        sessions.value[deviceId]?.close()
        refreshPeers()
    }

    /**
     * Moves the music to [deviceId], or back to this PC when null: sends the
     * queue there, at the same song and moment, and stops it here.
     */
    fun playOn(deviceId: String?) {
        scope.launch {
            _error.value = null
            if (deviceId == null) {
                val from = _remote.value ?: return@launch
                // Ask for it back; its TakeOver lands in [handle].
                sessionFor(from)?.send(HandBack)
                return@launch
            }
            val session = sessionFor(deviceId) ?: return@launch
            val snapshot = player?.snapshot()
            if (snapshot != null) {
                session.send(snapshot)
                player?.stopHere()
            }
            _remote.value = deviceId
            _remoteState.value = null
        }
    }

    /** Plays [queue] from its first song on the device the music is on, in place of what it plays. */
    fun sendQueue(queue: List<ConnectSong>, play: Boolean) {
        val target = _remote.value ?: return
        if (queue.isEmpty()) return
        scope.launch { sessionFor(target)?.send(TakeOver(queue = queue, index = 0, positionMs = 0L, play = play)) }
    }

    /**
     * A queue edit here while the music is on a phone: the playing song and what follows it,
     * for the phone to take after the song it plays (see [QueueUpdate]).
     */
    fun sendOrder(order: List<ConnectSong>) {
        val target = _remote.value ?: return
        if (order.isEmpty()) return
        scope.launch { sessionFor(target)?.send(QueueUpdate(queue = order, index = 0)) }
    }

    /** Steers the device the music is on. */
    fun command(command: Command) {
        val target = _remote.value ?: return
        scope.launch { sessionFor(target)?.send(command) }
    }

    /** What plays here, for every connected phone's "playing on PC" view. */
    fun publish(state: NowPlaying) {
        if (_remote.value != null) return
        for (session in sessions.value.values) scope.launch { session.send(state) }
    }

    private suspend fun sessionFor(deviceId: String): ConnectSession? {
        sessions.value[deviceId]?.takeIf { it.isOpen }?.let { return it }
        val device = discovery.devices.value.firstOrNull { it.deviceId == deviceId }
        if (device != null && device.update != com.darkvoidz.tunetable.connect.ConnectUpdate.NONE) {
            _error.value = "Update TuneTable on both devices to the same version first."
            return null
        }
        val host = device?.host ?: addresses.all()[deviceId]
        if (host == null) {
            _error.value = "That device isn't on this Wi-Fi right now."
            return null
        }
        return try {
            ConnectLink.dial(host, device?.port ?: CONNECT_PORT, me, keys).also(::adopt)
        } catch (e: ConnectFailure) {
            _error.value = "Couldn't reach ${device?.name ?: "the phone"}. Pair it again from the phone."
            null
        }
    }

    private fun adopt(session: ConnectSession) {
        val id = session.peer.deviceId
        sessions.value[id]?.takeIf { it !== session }?.close()
        sessions.value = sessions.value + (id to session)
        if (session.newlyPaired || _code.value != null) hideCode()
        refreshPeers()
        scope.launch {
            while (true) {
                val message = session.receive() ?: break
                handle(id, message)
            }
            if (sessions.value[id] === session) sessions.value = sessions.value - id
            if (_remote.value == id) {
                // Gone mid-song: the music stays there; this PC just can't see it.
                _remoteState.value = null
            }
            refreshPeers()
        }
    }

    private fun handle(from: String, message: ConnectMessage) {
        when (message) {
            is Command -> if (_remote.value == null) player?.command(message)
            // A queue edit on the phone steering this PC, while the music is here.
            is QueueUpdate -> if (_remote.value == null) player?.followOrder(message.queue)
            is TakeOver -> {
                // The music comes here.
                _remote.value = null
                _remoteState.value = null
                player?.takeOver(message)
            }
            HandBack -> {
                val snapshot = player?.snapshot() ?: return
                scope.launch { sessions.value[from]?.send(snapshot) }
                player?.stopHere()
                _remote.value = from
            }
            is NowPlaying -> if (_remote.value == from) {
                _remoteState.value = message
                player?.followRemote(message)
            }
            else -> Unit
        }
    }

    private fun refreshPeers() {
        val nearby = discovery.devices.value.associateBy { it.deviceId }
        val paired = keys.all()
        val open = sessions.value.filterValues { it.isOpen }
        val ids = (nearby.keys + paired.keys + open.keys).distinct()
        _peers.value = ids.map { id ->
            val seen: ConnectDevice? = nearby[id]
            Peer(
                deviceId = id,
                name = seen?.name ?: open[id]?.peer?.name ?: paired[id] ?: "Device",
                kind = seen?.kind ?: open[id]?.peer?.kind ?: ConnectDeviceKind.PHONE,
                // Connected by its address counts as here: the connection is the way to it.
                nearby = seen != null || id in open,
                paired = id in paired,
                connected = sessions.value[id]?.isOpen == true,
                update = seen?.update ?: com.darkvoidz.tunetable.connect.ConnectUpdate.NONE,
            )
        }.sortedWith(compareByDescending<Peer> { it.connected }.thenByDescending { it.nearby }.thenBy { it.name })
    }

    private const val KEY_DEVICE_ID = "connect_device_id"
    private const val RECONNECT_EVERY_MS = 10_000L
}

/** The paired devices and their keys, kept in the desktop's preferences. */
private class StoredKeys(private val persistence: DesktopPersistence) : ConnectKeys {
    @Serializable
    private data class Entry(val name: String, val key: String)

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), Entry.serializer())

    private fun load(): Map<String, Entry> =
        runCatching { json.decodeFromString(serializer, persistence.string(KEY, "{}")) }.getOrDefault(emptyMap())

    private fun save(entries: Map<String, Entry>) = persistence.saveString(KEY, json.encodeToString(serializer, entries))

    fun all(): Map<String, String> = load().mapValues { it.value.name }

    @Synchronized override fun keyFor(deviceId: String): ByteArray? = load()[deviceId]?.key?.let(ConnectPairing::decode)

    @Synchronized override fun remember(deviceId: String, name: String, key: ByteArray) =
        save(load() + (deviceId to Entry(name, ConnectPairing.encode(key))))

    @Synchronized override fun forget(deviceId: String) = save(load() - deviceId)

    companion object {
        private const val KEY = "connect_paired"
    }
}

/** The phones paired by address, and the address each was reached at. */
private class StoredAddresses(private val persistence: DesktopPersistence) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    @Synchronized fun all(): Map<String, String> =
        runCatching { json.decodeFromString(serializer, persistence.string(KEY, "{}")) }.getOrDefault(emptyMap())

    @Synchronized fun save(deviceId: String, host: String) =
        persistence.saveString(KEY, json.encodeToString(serializer, all() + (deviceId to host)))

    @Synchronized fun forget(deviceId: String) =
        persistence.saveString(KEY, json.encodeToString(serializer, all() - deviceId))

    companion object {
        private const val KEY = "connect_addresses"
    }
}
