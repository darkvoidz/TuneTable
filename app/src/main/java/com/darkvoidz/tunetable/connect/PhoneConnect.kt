package com.darkvoidz.tunetable.connect

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.playback.toMediaItem
import com.darkvoidz.tunetable.playback.toSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * TuneTable Connect, on the phone: the PCs on this Wi-Fi with TuneTable open,
 * pairing with one by the four-digit code it shows, and moving the music there
 * and back.
 *
 * Moving the music to a PC makes it the speaker — [PcSpeaker], the watch's and
 * Cast's model — so the phone's own player, mini player, notification and lock
 * screen are the remote. The other way round, a paired PC can send its music
 * here ([TakeOver]) and steer the phone's player while it plays here.
 *
 * Started by [TuneTableApplication]. The server that lets a paired PC reach
 * this phone listens for as long as the app runs, which costs nothing while no
 * one connects. Finding PCs is another matter: beacons out every two seconds,
 * and a Wi-Fi multicast lock so theirs get through the radio's filter, which
 * also lets every other broadcast on the network wake the phone. So that runs
 * only while TuneTable is on screen, music plays here, or a device is connected, and stops
 * [DISCOVERY_LINGER_MS] after neither is true.
 */
object PhoneConnect {

    /** One row of the output sheet's "Play on" section. */
    data class Peer(
        val deviceId: String,
        val name: String,
        val kind: ConnectDeviceKind,
        val nearby: Boolean,
        val paired: Boolean,
        /** The music is on it. */
        val active: Boolean,
        /** Heard, but on another Connect version: which side has to update first. */
        val update: ConnectUpdate = ConnectUpdate.NONE,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context
    private var started = false

    private val me: ConnectIdentity by lazy {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_DEVICE_ID, null) ?: ConnectPairing.newDeviceId().also {
            prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }
        ConnectIdentity(id, deviceName(), ConnectDeviceKind.PHONE)
    }

    private val keys: StoredConnectKeys by lazy { StoredConnectKeys(app) }
    private val server by lazy { ConnectServer(me, keys, CONNECT_PORT) { adopt(it) } }
    // Made after the server has started, so it advertises the port really listened on.
    private val discovery by lazy { ConnectDiscovery(me, server.localPort) }
    private var multicastLock: WifiManager.MulticastLock? = null

    /** TuneTable is on screen. */
    private val onScreen = MutableStateFlow(false)

    /** Music is playing out of this phone, so another device may want to steer it. */
    private val playingHere = MutableStateFlow(false)

    /** From the playback service's player. */
    fun setPlayingHere(playing: Boolean) {
        playingHere.value = playing
    }

    private val sessions = MutableStateFlow<Map<String, ConnectSession>>(emptyMap())
    private val _peers = MutableStateFlow<List<Peer>>(emptyList())

    /** This phone's name, as other devices list it. */
    val name: String get() = me.name

    /** The phones and PCs nearby or paired, for the output sheet. */
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    /** The phone's player, while the playback service has one; and the PC speaker it made. */
    @Volatile private var localPlayer: () -> ExoPlayer? = { null }
    @Volatile internal var speaker: PcSpeaker? = null
        private set

    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        runCatching {
            val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wifi.createMulticastLock("tunetable-connect").apply {
                setReferenceCounted(false)
            }
        }
        // Called from Application.onCreate, on the main thread the lifecycle wants.
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) { onScreen.value = true }
                override fun onStop(owner: LifecycleOwner) { onScreen.value = false }
            },
        )
        scope.launch {
            runCatching { server.start(scope) }
            launch { discovery.devices.collect { refreshPeers() } }
            launch {
                // A PC playing this phone's music always has a session open, so
                // an open session covers the speaker too. Music playing here keeps
                // the phone findable as well, so a phone or PC can pick it up.
                combine(onScreen, sessions, playingHere) { shown, open, playing -> shown || open.isNotEmpty() || playing }
                    .distinctUntilChanged()
                    .collectLatest { wanted ->
                        if (wanted) {
                            discover(true)
                        } else {
                            // Not for a quick trip to another app.
                            delay(DISCOVERY_LINGER_MS)
                            discover(false)
                        }
                    }
            }
            publishLoop()
        }
    }

    /** Beacons and the multicast lock, on or off together. Only from the collector above. */
    private fun discover(on: Boolean) {
        if (on) {
            runCatching { multicastLock?.takeIf { !it.isHeld }?.acquire() }
            runCatching { discovery.start(scope) }
        } else {
            runCatching { discovery.stop() }
            runCatching { multicastLock?.takeIf { it.isHeld }?.release() }
            refreshPeers()
        }
    }

    // ---- the playback service ---------------------------------------------------

    /** Built by the playback service and listed with its other speakers. */
    fun createSpeaker(localPlayer: () -> ExoPlayer?, onChanged: () -> Unit): PcSpeaker {
        this.localPlayer = localPlayer
        return PcSpeaker(localPlayer, onChanged).also { speaker = it }
    }

    fun releaseSpeaker() {
        speaker?.takeIf { it.active }?.stop(resumeHere = false)
        speaker = null
        localPlayer = { null }
    }

    // ---- the output sheet ---------------------------------------------------------

    /**
     * Moves the music to [deviceId]. False if it isn't paired yet, so the
     * sheet asks for the code; a message if it can't be reached.
     */
    suspend fun playOn(deviceId: String): PlayOnResult {
        if (keys.keyFor(deviceId) == null) return PlayOnResult.NeedsCode
        val session = sessionFor(deviceId, code = null) ?: return PlayOnResult.Unreachable
        withContext(Dispatchers.Main) { speaker?.start(deviceId, session.peer.name) }
        refreshPeers()
        return PlayOnResult.Done
    }

    /** Pairs with [deviceId] using the [code] it shows, then moves the music there. */
    suspend fun pair(deviceId: String, code: String): PlayOnResult {
        val device = discovery.devices.value.firstOrNull { it.deviceId == deviceId && it.update == ConnectUpdate.NONE }
            ?: return PlayOnResult.Unreachable
        val session = try {
            ConnectLink.dial(device.host, device.port, me, keys, code).also(::adopt)
        } catch (e: ConnectFailure) {
            return when (e.reason) {
                RefusalReason.WRONG_CODE -> PlayOnResult.WrongCode
                RefusalReason.TOO_MANY_TRIES -> PlayOnResult.TooManyTries
                RefusalReason.NO_CODE_SHOWN -> PlayOnResult.NoCodeShown
                else -> PlayOnResult.Unreachable
            }
        }
        withContext(Dispatchers.Main) { speaker?.start(deviceId, session.peer.name) }
        refreshPeers()
        return PlayOnResult.Done
    }

    /**
     * For a PC that can't hear this phone on the network — on another router,
     * say — but can reach it: this phone's address and a fresh code to type on
     * the PC (Play on → Add a phone by address). Null with no network address.
     */
    fun showAddressCode(): Pair<String, String>? {
        val address = localAddress() ?: return null
        return address to server.showCode()
    }

    fun hideAddressCode() = server.hideCode()

    /** This phone's IPv4 address on its Wi-Fi (or whatever local network it is on), for the PC to type. */
    private fun localAddress(): String? = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedByDescending { it.name.startsWith("wlan") }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<java.net.Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()

    /** Brings the music back to the phone, playing on here if it was. Main thread. */
    fun bringBack() {
        speaker?.takeIf { it.active }?.stop(resumeHere = true)
        refreshPeers()
    }

    fun forget(deviceId: String) {
        if (speaker?.deviceId == deviceId) bringBack()
        keys.forget(deviceId)
        sessions.value[deviceId]?.close()
        refreshPeers()
    }

    sealed interface PlayOnResult {
        data object Done : PlayOnResult
        data object NeedsCode : PlayOnResult
        data object WrongCode : PlayOnResult
        data object TooManyTries : PlayOnResult
        data object NoCodeShown : PlayOnResult
        data object Unreachable : PlayOnResult
    }

    // ---- talking to a PC -----------------------------------------------------------

    /** Sends [message] to [deviceId]; false if it couldn't be. */
    internal fun send(deviceId: String, message: ConnectMessage, delivered: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = sessionFor(deviceId, code = null)?.send(message) == true
            main.post { delivered(ok) }
        }
    }

    private suspend fun sessionFor(deviceId: String, code: String?): ConnectSession? {
        sessions.value[deviceId]?.takeIf { it.isOpen }?.let { return it }
        val device = discovery.devices.value.firstOrNull { it.deviceId == deviceId }
        if (device != null && device.update != ConnectUpdate.NONE) return null
        // Not beaconing (a paired phone with TuneTable in the background, say): try where it was last.
        val host = device?.host ?: keys.lastHost(deviceId) ?: return null
        val port = device?.port ?: CONNECT_PORT
        return runCatching { ConnectLink.dial(host, port, me, keys, code).also(::adopt) }.getOrNull()
    }

    private fun adopt(session: ConnectSession) {
        val id = session.peer.deviceId
        runCatching { keys.seen(id, session.peer.name, session.peer.kind, session.remoteHost) }
        sessions.value[id]?.takeIf { it !== session }?.close()
        sessions.value = sessions.value + (id to session)
        refreshPeers()
        scope.launch {
            while (true) {
                val message = session.receive() ?: break
                main.post { handle(id, message) }
            }
            if (sessions.value[id] === session) sessions.value = sessions.value - id
            if (_playingFrom.value?.deviceId == id && sessions.value[id] == null) _playingFrom.value = null
            refreshPeers()
        }
    }

    /** What a PC said. Main thread. */
    private fun handle(from: String, message: ConnectMessage) {
        val pc = speaker?.takeIf { it.active && it.deviceId == from }
        when (message) {
            // The PC playing our music: its word on what plays and where.
            is NowPlaying -> pc?.onStatus(message)
            // The PC sends its music here (or hands ours back).
            is TakeOver -> takeOverHere(from, message)
            // The PC wants the music back while it plays here.
            HandBack -> if (pc == null) startOn(from)
            // The PC steering this phone's player, while the music is here.
            is Command -> if (pc == null) obey(message)
            // A queue edit on the device steering this one, while the music is here.
            is QueueUpdate -> if (pc == null) localPlayer()?.let { player ->
                player.currentMediaItem?.mediaId?.let { player.applyRunningOrder(it, message.queue) }
            }
            else -> Unit
        }
    }

    private fun startOn(deviceId: String) {
        _playingFrom.value = null
        val name = sessions.value[deviceId]?.peer?.name ?: return
        speaker?.start(deviceId, name)
        refreshPeers()
    }

    private fun takeOverHere(from: String, takeOver: TakeOver) {
        // Our own music coming back from the device it was on: nothing to show.
        val wasOurs = speaker?.takeIf { it.active }?.deviceId == from
        speaker?.takeIf { it.active }?.stop(resumeHere = false)
        val player = localPlayer() ?: return
        val items = takeOver.queue.map { it.toSong().toMediaItem() }
        if (items.isEmpty()) return
        player.setMediaItems(items, takeOver.index.coerceIn(0, items.lastIndex), takeOver.positionMs.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = takeOver.play
        _playingFrom.value = if (wasOurs) null else sessions.value[from]?.peer?.let { peer ->
            Peer(from, peer.name, peer.kind, nearby = true, paired = true, active = false)
        }
        refreshPeers()
    }

    private val _playingFrom = MutableStateFlow<Peer?>(null)

    /**
     * The device that sent its music here and still steers it — "Playing from <name>" on this
     * phone's player, with Send back. Null when the music here is this phone's own.
     */
    val playingFrom: StateFlow<Peer?> = _playingFrom.asStateFlow()

    /**
     * Send back: the music goes back to [playingFrom], where it is now, and stops here. Main
     * thread. That device's own TakeOver handling plays it on and stops steering this one.
     */
    fun sendBack() {
        val to = _playingFrom.value ?: return
        val player = localPlayer() ?: return
        val queue = runningOrder(player).filter { it.isYouTubeId }
        if (queue.isEmpty()) return
        val message = TakeOver(
            queue = queue,
            index = 0,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            play = player.isPlaying || player.playWhenReady,
        )
        send(to.deviceId, message) { delivered ->
            if (delivered) {
                player.pause()
                _playingFrom.value = null
            }
        }
    }

    private fun obey(command: Command) {
        val player = localPlayer() ?: return
        when (command.action) {
            Command.Action.PLAY -> player.play()
            Command.Action.PAUSE, Command.Action.STOP -> player.pause()
            Command.Action.TOGGLE -> if (player.isPlaying) player.pause() else player.play()
            Command.Action.NEXT -> player.seekToNextMediaItem()
            Command.Action.PREVIOUS -> player.seekToPrevious()
            Command.Action.SEEK -> player.seekTo(command.value.coerceAtLeast(0L))
            Command.Action.VOLUME -> player.volume = command.level.coerceIn(0f, 1f)
        }
    }

    /**
     * While the music plays here, every connected PC is told what it is, every
     * few seconds and whenever it changes — for its "playing on phone" view.
     */
    private suspend fun publishLoop() {
        var last: NowPlaying? = null
        var lastSent = 0L
        var lastPeers = emptySet<String>()
        var lastOrder = emptyList<String>()
        while (true) {
            // Asleep, not checking every second, while no PC is connected.
            if (sessions.value.isEmpty()) {
                lastPeers = emptySet()
                sessions.first { it.isNotEmpty() }
            }
            delay(PUBLISH_CHECK_MS)
            if (sessions.value.isEmpty() || speaker?.active == true) continue
            // The running order's ids every check (cheap); the songs themselves only to send.
            val (snapshot, order) = withContext(Dispatchers.Main) {
                localPlayer()?.let { snapshotOf(it) to orderIdsOf(it) }
            } ?: continue
            val now = System.currentTimeMillis()
            val peers = sessions.value.keys
            val newOrder = order != lastOrder
            val changed = peers != lastPeers || newOrder ||
                last?.let { it.song != snapshot.song || it.isPlaying != snapshot.isPlaying || jumped(it, snapshot) } ?: true
            // Paused, the PC's view stands still: nothing to repeat until something changes.
            if (!changed && (!snapshot.isPlaying || now - lastSent < PUBLISH_EVERY_MS)) continue
            // The running order goes with a new song, a queue edit, or someone new to tell, so
            // the device steering this one shows the same Up next, and its queue follows.
            val tellOrder = newOrder || peers != lastPeers || last?.song?.videoId != snapshot.song?.videoId
            val state = if (!tellOrder) snapshot else {
                withContext(Dispatchers.Main) { localPlayer()?.let { snapshot.copy(upNext = runningOrder(it).filter { s -> s.isYouTubeId }) } }
                    ?: snapshot
            }
            last = state
            lastSent = now
            lastPeers = peers
            lastOrder = order
            for (session in sessions.value.values) session.send(state)
        }
    }

    /** The ids of [runningOrder], to tell when it changes. */
    private fun orderIdsOf(player: Player): List<String> {
        val from = player.currentMediaItemIndex
        if (from !in 0 until player.mediaItemCount) return emptyList()
        val last = (from + CONNECT_QUEUE_WINDOW - 1).coerceAtMost(player.mediaItemCount - 1)
        return (from..last).map { player.getMediaItemAt(it).mediaId }
    }

    /** The playhead isn't where [before] said it would be by now: a seek, or a stall. */
    private fun jumped(before: NowPlaying, now: NowPlaying): Boolean {
        val expected = before.positionMs + if (before.isPlaying) now.sampledAtMs - before.sampledAtMs else 0L
        return kotlin.math.abs(now.positionMs - expected) > SEEK_JUMP_MS
    }

    private fun snapshotOf(player: Player): NowPlaying = NowPlaying(
        song = player.currentMediaItem?.toSong()?.toConnectSong(player.duration),
        isPlaying = player.isPlaying,
        positionMs = player.currentPosition.coerceAtLeast(0L),
        sampledAtMs = System.currentTimeMillis(),
        volume = player.volume,
        hasPrevious = player.hasPreviousMediaItem(),
        hasNext = player.hasNextMediaItem(),
    )

    private fun refreshPeers() {
        val nearby = discovery.devices.value.associateBy { it.deviceId }
        val paired = keys.all()
        val on = speaker?.takeIf { it.active }?.deviceId
        val open = sessions.value.filterValues { it.isOpen }
        _peers.value = (nearby.keys + paired.keys + open.keys).distinct()
            .map { id ->
                val seen = nearby[id]
                Peer(
                    deviceId = id,
                    name = seen?.name ?: open[id]?.peer?.name ?: paired[id] ?: "Device",
                    kind = seen?.kind ?: open[id]?.peer?.kind ?: keys.kindOf(id) ?: ConnectDeviceKind.DESKTOP,
                    // A PC that reached this phone by its address is as good as
                    // heard: the connection it opened is the way to it.
                    nearby = seen != null || id in open,
                    paired = id in paired,
                    active = id == on,
                    update = seen?.update ?: ConnectUpdate.NONE,
                )
            }
            // Only what can be picked now: nearby or connected ones, or the one playing.
            .filter { it.nearby || it.active }
            .sortedWith(
                compareByDescending<Peer> { it.active }
                    .thenBy { it.update != ConnectUpdate.NONE }
                    .thenByDescending { it.paired }
                    .thenBy { it.name },
            )
    }

    private val _pcVolume = MutableStateFlow<Float?>(null)

    /** The volume of the PC the music is on, 0..1; null while the music is on this phone. */
    val pcVolume: StateFlow<Float?> = _pcVolume.asStateFlow()

    /** The phone's volume slider, while the music is on a PC: that PC's volume. */
    fun setPcVolume(level: Float) {
        val pc = speaker?.takeIf { it.active } ?: return
        _pcVolume.value = level.coerceIn(0f, 1f)
        main.post { pc.setVolume(level) }
    }

    /** Called by [PcSpeaker] when it starts, stops, or hears from the PC. */
    internal fun onSpeakerChanged() {
        // The music went from here to another device: this phone no longer plays for anyone.
        if (speaker?.active == true) _playingFrom.value = null
        _pcVolume.value = speaker?.takeIf { it.active }?.let { it.deviceVolume / 100f }
        refreshPeers()
    }

    @SuppressLint("HardwareIds")
    private fun deviceName(): String =
        runCatching { Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: Build.MODEL?.takeIf { it.isNotBlank() }
            ?: "Phone"

    private const val PREFS = "tunetable_connect"
    private const val KEY_DEVICE_ID = "device_id"
    private const val PUBLISH_CHECK_MS = 1_000L
    private const val PUBLISH_EVERY_MS = 4_000L

    /** How far off the expected playhead counts as a seek worth telling the PCs about at once. */
    private const val SEEK_JUMP_MS = 1_500L

    /** How long finding PCs keeps on after TuneTable leaves the screen with no PC connected. */
    private const val DISCOVERY_LINGER_MS = 30_000L
}

/**
 * The song at [from] and what follows it, as a running order: at most [CONNECT_QUEUE_WINDOW]
 * songs, the first with its length. Main thread.
 */
internal fun runningOrder(player: Player, from: Int = player.currentMediaItemIndex): List<ConnectSong> {
    if (from !in 0 until player.mediaItemCount) return emptyList()
    val last = (from + CONNECT_QUEUE_WINDOW - 1).coerceAtMost(player.mediaItemCount - 1)
    return (from..last).map { i ->
        player.getMediaItemAt(i).toSong().toConnectSong(if (i == from) player.duration else 0L)
    }
}

/**
 * Brings what follows the playing song in line with another device's running [order]
 * ([spliceAfterPlaying]); nothing if [playingId] isn't playing here or isn't in it. The song
 * playing carries on untouched. Only YouTube songs travel between devices, so a local or
 * WebDAV song queued here drops out once the other device's order is taken. Main thread.
 */
internal fun Player.applyRunningOrder(playingId: String, order: List<ConnectSong>) {
    if (currentMediaItem?.mediaId != playingId) return
    val next = currentMediaItemIndex + 1
    val after = (next until mediaItemCount).map { getMediaItemAt(it).mediaId }
    val splice = spliceAfterPlaying(after, order, playingId) ?: return
    if (splice.removeCount > 0) removeMediaItems(next, next + splice.removeCount)
    if (splice.insert.isNotEmpty()) addMediaItems(next, splice.insert.map { it.toSong().toMediaItem() })
}

/** A queue entry as Connect carries it. */
internal fun Song.toConnectSong(durationMs: Long = 0L): ConnectSong = ConnectSong(
    videoId = videoId,
    title = title,
    artist = artist,
    album = albumName,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs.takeIf { it > 0 } ?: 0L,
    durationText = durationText,
)

internal fun ConnectSong.toSong(): Song = Song(
    videoId = videoId,
    title = title,
    artist = artist,
    thumbnailUrl = thumbnailUrl,
    durationText = durationText,
    albumName = album,
)

/** The PCs this phone has paired with, and their keys, in the app's private preferences. */
private class StoredConnectKeys(context: Context) : ConnectKeys {
    @Serializable
    private data class Entry(
        val name: String,
        val key: String,
        val kind: ConnectDeviceKind? = null,
        /** Where it was last reached, to dial it when it isn't beaconing. */
        val host: String? = null,
    )

    private val prefs = context.getSharedPreferences("tunetable_connect", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), Entry.serializer())

    private fun load(): Map<String, Entry> =
        runCatching { json.decodeFromString(serializer, prefs.getString(KEY, null) ?: "{}") }.getOrDefault(emptyMap())

    private fun save(entries: Map<String, Entry>) = prefs.edit().putString(KEY, json.encodeToString(serializer, entries)).apply()

    fun all(): Map<String, String> = load().mapValues { it.value.name }

    @Synchronized override fun keyFor(deviceId: String): ByteArray? = load()[deviceId]?.key?.let(ConnectPairing::decode)

    @Synchronized override fun remember(deviceId: String, name: String, key: ByteArray) {
        val before = load()[deviceId]
        save(load() + (deviceId to Entry(name, ConnectPairing.encode(key), before?.kind, before?.host)))
    }

    fun kindOf(deviceId: String): ConnectDeviceKind? = load()[deviceId]?.kind

    fun lastHost(deviceId: String): String? = load()[deviceId]?.host

    /** A paired device was just reached: note its kind, name and address for next time. */
    @Synchronized fun seen(deviceId: String, name: String, kind: ConnectDeviceKind, host: String?) {
        val entries = load()
        val entry = entries[deviceId] ?: return
        val updated = entry.copy(name = name, kind = kind, host = host ?: entry.host)
        if (updated != entry) save(entries + (deviceId to updated))
    }

    @Synchronized override fun forget(deviceId: String) = save(load() - deviceId)

    companion object {
        private const val KEY = "paired"
    }
}
