package com.darkvoidz.tunetable.playback.wiim

import android.content.Context
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.net.Lan
import com.darkvoidz.tunetable.playback.DirectSourceGate
import com.darkvoidz.tunetable.playback.cast.CastSink
import com.darkvoidz.tunetable.playback.cast.RemoteSpeaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * What plays on a WiiM (LinkPlay) speaker while it is the output. The same
 * model as Cast and the watch: the phone's player keeps the queue and is held
 * idle, the speaker owns the clock, and the session player reports it.
 *
 * The speaker is handed a short URL on this phone, not the track's own: the
 * phone reads the track through the player's own source chain — files, SMB,
 * addons, YouTube with the headers it needs — and relays it, with Range, so
 * every kind of track plays and the speaker can seek. YouTube tracks are
 * fetched as AAC-in-MP4 rather than the Opus the phone plays, which LinkPlay
 * firmware (the original Mini's above all) cannot decode.
 *
 * LinkPlay's HTTP API has no "play this next", so the phone moves the queue
 * on: a track the speaker has played that it reports stopped has ended, and
 * the next one is loaded. There is a short gap between tracks.
 *
 * Main thread, except the relay's own threads.
 */
class WiimPlayback(
    private val app: Context,
    private val scope: CoroutineScope,
    private val localPlayer: () -> ExoPlayer?,
    /** What to relay for an item, or null when it cannot be. IO thread. */
    private val source: suspend (MediaItem) -> Source?,
    /** The player's own source chain, uncached. */
    private val streams: () -> DataSource.Factory?,
    private val say: (Int) -> Unit,
    /**
     * Lets go of whichever other receiver is the speaker; for one that cannot
     * hand back to the phone at once (Cast), what it was doing: (playing, position).
     */
    private val takeOver: () -> Pair<Boolean, Long>?,
) : RemoteSpeaker {

    class Source(val spec: DataSpec, val mimeType: String)

    override var sink: CastSink? = null

    override var active = false
        private set

    private var device: WiimController.Device? = null
    private var status: WiimController.PlayerStatus? = null
    private var statusAt = 0L
    private var wantsPlay = false
    private var loading = false
    private var loadStartedAt = 0L
    private var finished = false
    /** The loaded track has been heard; its next stop is its end. */
    private var played = false
    private var loadedId: String? = null
    private var pendingSeekMs = 0L
    private var pendingPause = false
    private var requestedPositionMs = 0L
    private var requestedAt = 0L
    private var generation = 0
    private var failures = 0
    private var pollJob: Job? = null
    private var loadJob: Job? = null
    private var volumeJob: Job? = null
    private var volumeSetAt = 0L
    private val relay = Relay()

    override val playWhenReady: Boolean get() = wantsPlay
    override val isPlaying: Boolean get() = active && !loading && status?.state == "play"

    override val playbackState: Int
        get() = when {
            loading || status?.state == "load" -> Player.STATE_BUFFERING
            finished -> Player.STATE_ENDED
            else -> Player.STATE_READY
        }

    override val positionMs: Long
        get() {
            val s = status
            if (s == null || loading || SystemClock.elapsedRealtime() - requestedAt < SEEK_GRACE_MS) return requestedPositionMs
            if (s.state != "play") return s.positionMs
            val ran = s.positionMs + SystemClock.elapsedRealtime() - statusAt
            return if (s.durationMs > 0) ran.coerceAtMost(s.durationMs) else ran
        }

    override val durationMs: Long get() = status?.durationMs?.takeIf { it > 0 && !loading } ?: C.TIME_UNSET

    override val deviceVolume: Int get() = (WiimController.volume.value * 100f).toInt()

    // ---- start / stop -------------------------------------------------------

    fun start(target: WiimController.Device) {
        val player = localPlayer()
        if (player == null || player.mediaItemCount == 0) {
            WiimController.onSession(null)
            return
        }
        val handed = if (active) null else takeOver()
        val wasPlaying = when {
            active -> wantsPlay
            handed != null -> handed.first
            else -> player.playWhenReady && player.playbackState != Player.STATE_ENDED
        }
        val position = if (active) positionMs else handed?.second ?: player.currentPosition.coerceAtLeast(0L)
        device?.let { old -> send(old, "setPlayerCmd:stop") }
        device = target
        active = true
        failures = 0
        hold(true)
        // Quiet, and idle rather than paused, so the phone is not buffering
        // each track alongside the speaker.
        player.pause()
        player.stop()
        WiimController.onSession(target)
        load(player.currentMediaItem, position, wasPlaying)
        poll()
        sink?.onRemoteRouteChanged()
        sink?.onRemotePlaybackChanged()
    }

    /** Hands the music back to the phone at the speaker's place; [resumeHere] plays on there. */
    fun stop(resumeHere: Boolean, tellSpeaker: Boolean = true) {
        if (!active) return
        val wasPlaying = wantsPlay
        val position = positionMs
        val id = loadedId
        release(tellSpeaker)
        localPlayer()?.let { player ->
            val index = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == id }
            if (index != null) player.seekTo(index, position) else player.seekTo(position)
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
            if (resumeHere && wasPlaying) player.play()
        }
        sink?.onRemoteRouteChanged()
        sink?.onRemotePlaybackChanged()
    }

    /** Lets go of the speaker without touching the phone's player. */
    fun release(tellSpeaker: Boolean = true) {
        if (active && tellSpeaker) device?.let { send(it, "setPlayerCmd:stop") }
        active = false
        pollJob?.cancel()
        loadJob?.cancel()
        relay.close()
        hold(false)
        device = null
        status = null
        loading = false
        finished = false
        wantsPlay = false
        WiimController.onSession(null)
    }

    // ---- transport ----------------------------------------------------------

    override fun play() {
        if (!active) return
        wantsPlay = true
        if (finished) {
            localPlayer()?.currentMediaItem?.let { load(it, 0L, play = true) }
            return
        }
        // Mid-load the speaker is not playing yet: what it does once it is is decided in onStatus.
        if (loading) pendingPause = false else device?.let { send(it, "setPlayerCmd:resume") }
        sink?.onRemotePlaybackChanged()
    }

    override fun pause() {
        if (!active) return
        wantsPlay = false
        if (loading) pendingPause = true else device?.let { send(it, "setPlayerCmd:pause") }
        sink?.onRemotePlaybackChanged()
    }

    override fun seekTo(positionMs: Long) {
        if (!active) return
        requestedPositionMs = positionMs.coerceAtLeast(0L)
        requestedAt = SystemClock.elapsedRealtime()
        if (loading) pendingSeekMs = requestedPositionMs else command("setPlayerCmd:seek:${requestedPositionMs / 1000}")
    }

    override fun setVolume(fraction: Float) {
        val level = fraction.coerceIn(0f, 1f)
        WiimController.onVolume(level)
        volumeSetAt = SystemClock.elapsedRealtime()
        sink?.onRemoteVolumeChanged()
        volumeJob?.cancel()
        volumeJob = scope.launch {
            delay(100)
            device?.let { send(it, "setPlayerCmd:vol:${(level * 100).toInt()}") }
        }
    }

    // ---- the phone's player moved -------------------------------------------

    override fun onLocalTransition(item: MediaItem?, reason: Int) {
        if (!active || item == null) return
        if (item.mediaId == loadedId && !finished) return
        load(item, 0L, play = wantsPlay || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
    }

    override fun onLocalQueueChanged() = Unit

    /** Repeat is the phone's to do; see [onFinished]. */
    override fun onLocalRepeatChanged(repeatMode: Int) = Unit

    override fun onLocalStartedPlaying(player: Player) {
        if (!active) return
        player.pause()
        play()
    }

    // ---- the speaker --------------------------------------------------------

    private fun load(item: MediaItem?, positionMs: Long, play: Boolean) {
        val target = device ?: return
        loadJob?.cancel()
        val loadGeneration = ++generation
        wantsPlay = play
        loading = item != null
        loadStartedAt = SystemClock.elapsedRealtime()
        finished = false
        played = false
        loadedId = item?.mediaId
        requestedPositionMs = positionMs
        requestedAt = loadStartedAt
        pendingSeekMs = positionMs
        pendingPause = !play
        // Whatever the speaker reads or reports from here on is not this track yet.
        relay.forget()
        sink?.onRemotePlaybackChanged()
        if (item == null) return
        loadJob = scope.launch {
            val url = withContext(Dispatchers.IO) {
                runCatching { source(item)?.let { relay.serve(it, target.address) } }
                    .onFailure { Log.w(TAG, "could not prepare ${item.mediaId}", it) }
                    .getOrNull()
            }
            if (loadGeneration != generation || !active) return@launch
            val sent = url != null && withContext(Dispatchers.IO) { WiimController.command(target, "setPlayerCmd:play:$url") } != null
            if (loadGeneration != generation || !active) return@launch
            // The wait for it to start runs from here, not from before the track was resolved.
            loadStartedAt = SystemClock.elapsedRealtime()
            if (!sent) {
                loading = false
                wantsPlay = false
                say(if (url == null) R.string.cast_track_unsupported else R.string.cast_connect_failed)
                sink?.onRemotePlaybackChanged()
            }
        }
    }

    private fun poll() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (active) {
                val target = device ?: break
                val s = withContext(Dispatchers.IO) {
                    WiimController.command(target, "getPlayerStatus")?.let(WiimController::parsePlayer)
                }
                if (!active) break
                if (s == null) {
                    if (++failures >= 3) {
                        // Gone: switched off, or off the network. The phone stays quiet.
                        say(R.string.cast_connect_failed)
                        stop(resumeHere = false, tellSpeaker = false)
                        break
                    }
                } else {
                    failures = 0
                    onStatus(s)
                }
                delay(if (s?.state == "play") 1_000 else 2_000)
            }
        }
    }

    private fun onStatus(s: WiimController.PlayerStatus) {
        val now = SystemClock.elapsedRealtime()
        if (s.volume in 0..100 && (s.volume / 100f) != WiimController.volume.value && now - volumeSetAt > SEEK_GRACE_MS) {
            WiimController.onVolume(s.volume / 100f)
            sink?.onRemoteVolumeChanged()
        }
        // Only what the speaker says after it has fetched this track is about
        // this track: until then it may still be reporting the last one.
        val ours = relay.fetched
        status = s
        statusAt = now
        if (loading) {
            if (ours && s.state == "play") {
                loading = false
                played = true
                requestedAt = 0L
                if (pendingSeekMs > 1_000) {
                    command("setPlayerCmd:seek:${pendingSeekMs / 1000}")
                    requestedPositionMs = pendingSeekMs
                    requestedAt = now
                }
                if (pendingPause) command("setPlayerCmd:pause")
                pendingSeekMs = 0L
                pendingPause = false
            } else if (now - loadStartedAt > LOAD_TIMEOUT_MS && s.state != "load") {
                // It never started: a format it cannot play.
                loading = false
                wantsPlay = false
                say(R.string.cast_track_unsupported)
            }
        } else if (ours) {
            when (s.state) {
                "play" -> { played = true; wantsPlay = true }
                "pause" -> wantsPlay = false
                "stop", "none" -> if (played) onFinished()
            }
        }
        sink?.onRemotePlaybackChanged()
    }

    /** The speaker reached the end of the track; the phone's queue goes on. */
    private fun onFinished() {
        played = false
        val player = localPlayer() ?: return
        when {
            player.repeatMode == Player.REPEAT_MODE_ONE -> load(player.currentMediaItem, 0L, play = true)
            player.hasNextMediaItem() -> {
                wantsPlay = true
                player.seekToNextMediaItem()
            }
            player.repeatMode == Player.REPEAT_MODE_ALL && player.mediaItemCount > 0 -> {
                if (player.currentMediaItemIndex == 0) load(player.currentMediaItem, 0L, play = true) else {
                    wantsPlay = true
                    player.seekTo(0, 0L)
                }
            }
            else -> {
                finished = true
                wantsPlay = false
            }
        }
    }

    private fun command(command: String) {
        device?.let { send(it, command) }
        sink?.onRemotePlaybackChanged()
    }

    private fun send(target: WiimController.Device, command: String) {
        scope.launch(Dispatchers.IO) { WiimController.command(target, command) }
    }

    // The phone is the speaker's source: Wi-Fi and CPU stay up for the session.
    @Suppress("DEPRECATION")
    private val wifiLock by lazy {
        app.getSystemService(WifiManager::class.java)
            ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "tunetable:wiim")
            ?.apply { setReferenceCounted(false) }
    }
    private val wakeLock by lazy {
        app.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tunetable:wiim")
            ?.apply { setReferenceCounted(false) }
    }

    private fun hold(on: Boolean) {
        runCatching {
            if (on) {
                wifiLock?.acquire()
                wakeLock?.acquire(SESSION_LOCK_MS)
            } else {
                wifiLock?.release()
                wakeLock?.release()
            }
        }
    }

    /**
     * The phone-side HTTP server the speaker reads from: one track at a time,
     * an unguessable path, and only the speaker's own address let in.
     */
    private inner class Relay {
        private var server: ServerSocket? = null
        @Volatile private var current: Pair<String, Source>? = null
        @Volatile private var allowed: String? = null
        /** The speaker has read some of the current track. */
        @Volatile var fetched = false
        private val pool = Executors.newCachedThreadPool()
        private val random = SecureRandom()

        /** The URL the speaker is to open for [source]. IO thread. */
        @Synchronized
        fun serve(source: Source, deviceAddress: String): String? {
            val link = Lan.link() ?: return null
            val socket = server?.takeIf { !it.isClosed && it.inetAddress == link.address }
                ?: ServerSocket(0, 8, link.address).also { fresh ->
                    runCatching { server?.close() }
                    server = fresh
                    pool.execute { accept(fresh) }
                }
            val token = ByteArray(12).also(random::nextBytes).joinToString("") { "%02x".format(it) }
            current = token to source
            allowed = deviceAddress
            fetched = false
            return "http://${link.address.hostAddress}:${socket.localPort}/s/$token.${extensionFor(source.mimeType)}"
        }

        fun forget() {
            current = null
            fetched = false
        }

        @Synchronized
        fun close() {
            current = null
            runCatching { server?.close() }
            server = null
        }

        private fun accept(server: ServerSocket) {
            while (!server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                if (client.inetAddress.hostAddress != allowed) {
                    runCatching { client.close() }
                    continue
                }
                pool.execute { handle(client) }
            }
        }

        private fun handle(client: Socket): Unit = client.use {
            client.soTimeout = 30_000
            val reader = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val request = reader.readLine()?.split(' ') ?: return
            val headers = generateSequence { reader.readLine()?.takeIf { it.isNotEmpty() } }.toList()
            val out = BufferedOutputStream(client.getOutputStream(), BUFFER)
            val entry = current?.takeIf { it.first == request.getOrNull(1)?.substringAfter("/s/", "")?.substringBefore('.') }
            val factory = streams()
            if (entry == null || factory == null) return out.reply("404 Not Found")
            val source = entry.second
            val range = headers.firstOrNull { it.startsWith("range:", ignoreCase = true) }
                ?.let { parseRange(it.substringAfter(':')) }
            val start = range?.first ?: 0L
            val ds = factory.createDataSource()
            try {
                val opened = DirectSourceGate.ungated {
                    ds.open(source.spec.buildUpon().setPosition(source.spec.position + start).setLength(C.LENGTH_UNSET.toLong()).build())
                }
                val total = if (opened == C.LENGTH_UNSET.toLong()) -1L else start + opened
                if (start > 0 && (total < 0 || start >= total)) return out.reply("416 Range Not Satisfiable")
                val end = if (total < 0) -1L else minOf(range?.second ?: (total - 1), total - 1)
                val head = StringBuilder()
                    .append(if (range != null && total >= 0) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    .append("Content-Type: ${source.mimeType}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n")
                if (total >= 0) {
                    head.append("Content-Length: ${end - start + 1}\r\n")
                    if (range != null) head.append("Content-Range: bytes $start-$end/$total\r\n")
                }
                out.write(head.append("\r\n").toString().toByteArray())
                if (request.firstOrNull() == "HEAD") return out.flush()
                var left = if (total >= 0) end - start + 1 else Long.MAX_VALUE
                val buffer = ByteArray(BUFFER)
                while (left > 0) {
                    val read = ds.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (read == C.RESULT_END_OF_INPUT) break
                    out.write(buffer, 0, read)
                    left -= read
                    if (current === entry) fetched = true
                }
                out.flush()
            } catch (e: Exception) {
                // A seek on the speaker drops its connection; that is the normal end of most reads.
                Log.d(TAG, "relay ended: ${e.javaClass.simpleName} ${e.message}")
            } finally {
                runCatching { ds.close() }
            }
        }

        private fun BufferedOutputStream.reply(status: String) {
            write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            flush()
        }
    }

    companion object {
        private const val TAG = "TuneTableWiim"
        private const val SEEK_GRACE_MS = 2_500L
        private const val LOAD_TIMEOUT_MS = 12_000L
        private const val SESSION_LOCK_MS = 6 * 60 * 60 * 1000L
        private const val BUFFER = 64 * 1024

        /** `bytes=a-` or `bytes=a-b` as (a, b); null for anything else, which is served whole. */
        internal fun parseRange(value: String): Pair<Long, Long?>? {
            val spec = value.trim().takeIf { it.startsWith("bytes=") }?.removePrefix("bytes=") ?: return null
            if (',' in spec) return null
            val start = spec.substringBefore('-').trim().toLongOrNull() ?: return null
            val end = spec.substringAfter('-').trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
            return if (end != null && end < start) null else start to end
        }

        internal fun extensionFor(mimeType: String): String = when {
            "flac" in mimeType -> "flac"
            "mpeg" in mimeType || "mp3" in mimeType -> "mp3"
            "wav" in mimeType -> "wav"
            "ogg" in mimeType -> "ogg"
            "aac" in mimeType -> "aac"
            else -> "m4a"
        }
    }
}
