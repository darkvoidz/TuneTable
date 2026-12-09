package com.darkvoidz.tunetable.connect

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.darkvoidz.tunetable.playback.cast.CastSink
import com.darkvoidz.tunetable.playback.cast.RemoteSpeaker
import com.darkvoidz.tunetable.playback.toMediaItem
import com.darkvoidz.tunetable.playback.toSong
import kotlin.math.roundToInt

/**
 * A PC running TuneTable as the speaker — the watch's and Cast's model, with
 * TuneTable Connect as the link.
 *
 * The phone's player keeps the queue and is held idle; the PC plays it and
 * owns the clock, which the session player reports, so the mini player, the
 * notification and the lock screen show and steer what the PC plays. The
 * phone moving to a track sends the queue from there; the PC moving on by
 * itself moves the phone's player to the same one. Main thread throughout.
 */
class PcSpeaker internal constructor(
    private val localPlayer: () -> ExoPlayer?,
    private val onChanged: () -> Unit,
) : RemoteSpeaker {

    override var sink: CastSink? = null

    override var active = false
        private set

    /** The PC the music is on, while [active]. */
    var deviceId: String? = null
        private set
    var deviceName: String? = null
        private set

    private var status: NowPlaying? = null
    /** When [status] arrived, on this phone's clock, to run the playhead on from. */
    private var statusAt = 0L
    private var wantsPlay = false
    private var loading = false
    private var requestedPositionMs = 0L
    private var requestedAt = 0L
    /** The song the PC was last sent to play. */
    private var sentId: String? = null
    /**
     * The running order (ids, the playing song first) the PC and this phone last agreed on:
     * what was last sent, or last heard back. A queue change here that comes to the same is
     * this phone following the PC, not news for it.
     */
    private var agreedOrder: List<String> = emptyList()
    private val main = Handler(Looper.getMainLooper())
    private val sendQueue = Runnable { sendQueue() }

    override val playWhenReady: Boolean get() = wantsPlay
    override val isPlaying: Boolean get() = active && !loading && status?.isPlaying == true

    override val playbackState: Int
        get() = if (loading) Player.STATE_BUFFERING else Player.STATE_READY

    override val positionMs: Long
        get() {
            val s = status
            if (s == null || loading || SystemClock.elapsedRealtime() - requestedAt < SEEK_GRACE_MS) return requestedPositionMs
            if (!s.isPlaying) return s.positionMs
            val run = s.positionMs + (SystemClock.elapsedRealtime() - statusAt)
            val duration = s.song?.durationMs ?: 0L
            return if (duration > 0) run.coerceAtMost(duration) else run
        }

    override val durationMs: Long get() = status?.song?.durationMs?.takeIf { it > 0 } ?: C.TIME_UNSET

    override val deviceVolume: Int get() = ((status?.volume ?: 1f) * 100).roundToInt()

    // ---- start / stop -----------------------------------------------------------

    /** Moves the music to the PC [id]. */
    fun start(id: String, name: String) {
        val player = localPlayer() ?: return
        if (player.mediaItemCount == 0) return
        if (active && deviceId == id) return
        if (active) stop(resumeHere = false)
        active = true
        deviceId = id
        deviceName = name
        val wasPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        val position = player.currentPosition.coerceAtLeast(0L)
        // Quiet and idle here first, so the two are never both audible, and the
        // phone isn't fetching the song alongside the PC.
        player.pause()
        player.stop()
        load(player.currentMediaItemIndex, position, play = wasPlaying)
        sink?.onRemoteRouteChanged()
        changed()
    }

    /** Brings the music back to the phone at the PC's place. [resumeHere]: play on here if it was. */
    fun stop(resumeHere: Boolean) {
        if (!active) return
        val id = deviceId
        val playingId = status?.song?.videoId
        val wasPlaying = wantsPlay
        val position = positionMs
        id?.let { PhoneConnect.send(it, Command(Command.Action.PAUSE)) }
        active = false
        deviceId = null
        deviceName = null
        status = null
        loading = false
        sentId = null
        agreedOrder = emptyList()
        main.removeCallbacks(sendQueue)
        localPlayer()?.let { player ->
            val index = playingId?.let { indexOf(player, it) }
            if (index != null) player.seekTo(index, position) else player.seekTo(position)
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
            if (resumeHere && wasPlaying) player.play()
        }
        wantsPlay = false
        sink?.onRemoteRouteChanged()
        changed()
    }

    // ---- transport ------------------------------------------------------------------

    override fun play() {
        if (!active) return
        wantsPlay = true
        // A song still on its way there: send it again to play, rather than a Play that could
        // overtake it and be undone by its "start paused".
        if (loading) {
            localPlayer()?.let { load(it.currentMediaItemIndex, requestedPositionMs, play = true) }
            return
        }
        command(Command(Command.Action.PLAY))
    }

    override fun pause() {
        if (!active) return
        wantsPlay = false
        command(Command(Command.Action.PAUSE))
    }

    override fun seekTo(positionMs: Long) {
        if (!active) return
        requestedPositionMs = positionMs.coerceAtLeast(0L)
        requestedAt = SystemClock.elapsedRealtime()
        // Believed until the PC says otherwise: a paused PC has no reason to report again.
        status = status?.copy(positionMs = requestedPositionMs)
        statusAt = requestedAt
        command(Command(Command.Action.SEEK, value = requestedPositionMs))
    }

    override fun setVolume(fraction: Float) {
        if (!active) return
        command(Command(Command.Action.VOLUME, level = fraction.coerceIn(0f, 1f)))
    }

    // ---- the phone's player moved -------------------------------------------------

    override fun onLocalTransition(item: MediaItem?, reason: Int) {
        if (!active || item == null) return
        // Already there: the PC moved first and this is the phone catching up.
        if (item.mediaId == status?.song?.videoId || item.mediaId == sentId) return
        val player = localPlayer() ?: return
        load(player.currentMediaItemIndex, 0L, play = wantsPlay || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
    }

    /**
     * Play next, Add to queue, a removal or a reorder here while the music is on the PC: the
     * PC's queue takes it too. A moment's wait first, so a burst of edits (adding an album)
     * goes as one message.
     */
    override fun onLocalQueueChanged() {
        if (!active) return
        main.removeCallbacks(sendQueue)
        main.postDelayed(sendQueue, QUEUE_SEND_DELAY_MS)
    }

    /** The playing song and what follows it here, to the PC: [QueueUpdate]. */
    private fun sendQueue() {
        if (!active) return
        val player = localPlayer() ?: return
        val id = deviceId ?: return
        val playing = status?.song?.videoId ?: sentId ?: return
        // Out of step with the PC (a song change on its way one way or the other): the
        // TakeOver or report that comes with it carries the queue.
        if (player.currentMediaItem?.mediaId != playing) return
        val order = runningOrder(player).filter { it.isYouTubeId }
        val ids = order.map { it.videoId }
        if (ids == agreedOrder || ids.firstOrNull() != playing) return
        agreedOrder = ids
        PhoneConnect.send(id, QueueUpdate(queue = order, index = 0))
    }

    override fun onLocalRepeatChanged(repeatMode: Int) = Unit

    override fun onLocalStartedPlaying(player: Player) {
        if (!active) return
        player.pause()
        play()
    }

    // ---- the PC moved ---------------------------------------------------------------

    /** What the PC says it is playing. */
    fun onStatus(state: NowPlaying) {
        if (!active) return
        val songId = state.song?.videoId
        // Still loading what was sent: an earlier song's report is stale.
        if (loading && songId != sentId) return
        status = state
        statusAt = SystemClock.elapsedRealtime()
        requestedAt = 0L
        loading = false
        wantsPlay = state.isPlaying
        val player = localPlayer()
        val reported = state.upNext
        if (player != null && songId != null && reported != null && player.currentMediaItem?.mediaId == songId) {
            // The same song, a new running order: Play next, Add to queue and the like on the PC.
            val order = reported.filter { it.isYouTubeId }
            agreedOrder = order.map { it.videoId }
            player.applyRunningOrder(songId, order)
        }
        if (player != null && songId != null && player.currentMediaItem?.mediaId != songId) {
            // The PC moved on by itself, or someone picked another song on it: the phone's queue
            // follows — to that song in the queue, or with it put in next and moved to.
            sentId = songId
            val at = indexOf(player, songId)
            // Only YouTube songs are taken into this phone's queue: see [isYouTubeId].
            val upNext = state.upNext?.filter { it.isYouTubeId }?.takeIf { it.firstOrNull()?.videoId == songId }
            if (upNext != null) agreedOrder = upNext.map { it.videoId }
            when {
                at != null -> {
                    player.seekTo(at, 0L)
                    // And what follows it, if the PC's order has changed since.
                    if (upNext != null) player.applyRunningOrder(songId, upNext)
                }
                // A song picked on the PC: the phone's queue takes the PC's running order from it,
                // after what has played here, so both show the same songs coming up.
                upNext != null -> {
                    val next = (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount)
                    if (next < player.mediaItemCount) player.removeMediaItems(next, player.mediaItemCount)
                    player.addMediaItems(next, upNext.map { it.toSong().toMediaItem() })
                    player.seekTo(next, 0L)
                }
                else -> {
                    val next = (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount)
                    val song = state.song?.takeIf { it.isYouTubeId } ?: return
                    player.addMediaItem(next, song.toSong().toMediaItem())
                    player.seekTo(next, 0L)
                }
            }
        }
        sink?.onRemotePlaybackChanged()
        sink?.onRemoteVolumeChanged()
        changed()
    }

    // ---- loading ---------------------------------------------------------------------

    /** Sends the phone's queue from [index] on to the PC, to play from [positionMs]. */
    private fun load(index: Int, positionMs: Long, play: Boolean) {
        val player = localPlayer() ?: return
        val id = deviceId ?: return
        if (index !in 0 until player.mediaItemCount) return
        val queue = runningOrder(player, index)
        wantsPlay = play
        loading = true
        sentId = queue.first().videoId
        agreedOrder = queue.filter { it.isYouTubeId }.map { it.videoId }
        main.removeCallbacks(sendQueue)
        requestedPositionMs = positionMs
        requestedAt = SystemClock.elapsedRealtime()
        PhoneConnect.send(id, TakeOver(queue = queue, index = 0, positionMs = positionMs, play = play)) { delivered ->
            if (!delivered && active) stop(resumeHere = false)
        }
        changed()
    }

    private fun command(command: Command) {
        val id = deviceId ?: return
        PhoneConnect.send(id, command) { delivered ->
            // A PC that can't be reached isn't the speaker any more: the music
            // comes back here, paused, rather than going silent.
            if (!delivered && active) stop(resumeHere = false)
        }
        sink?.onRemotePlaybackChanged()
        changed()
    }

    private fun indexOf(player: Player, mediaId: String): Int? {
        val from = player.currentMediaItemIndex.coerceAtLeast(0)
        return (from until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == mediaId }
            ?: (0 until from).firstOrNull { player.getMediaItemAt(it).mediaId == mediaId }
    }

    private fun changed() {
        PhoneConnect.onSpeakerChanged()
        onChanged()
    }

    private companion object {
        /** How long a queue edit waits for more before it goes to the PC. */
        const val QUEUE_SEND_DELAY_MS = 300L

        /** How long a seek is believed over the PC's last report. */
        const val SEEK_GRACE_MS = 1_500L
    }
}
