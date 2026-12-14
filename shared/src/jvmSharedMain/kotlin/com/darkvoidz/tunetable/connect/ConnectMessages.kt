package com.darkvoidz.tunetable.connect

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * TuneTable Connect: a phone and a PC on the same Wi-Fi, each able to see and
 * steer what the other is playing, and to move the music from one to the
 * other.
 *
 * Everything the two say to each other is one of these, sent as a line of
 * JSON over a TCP connection between them, encrypted once the two have
 * proved who they are (see [ConnectLink] and [ConnectCipher]). No
 * server and no account: the two find each other with [ConnectDiscovery]'s
 * beacons, and trust each other once paired with a four-digit code (see
 * [ConnectPairing]).
 */
@Serializable
sealed interface ConnectMessage

/** What kind of TuneTable is on the other end, for its icon and wording. */
@Serializable
enum class ConnectDeviceKind { PHONE, DESKTOP, TV }

/** Opens every connection, both ways: who this is, and what it speaks. */
@Serializable
@SerialName("hello")
data class Hello(
    val deviceId: String,
    val name: String,
    val kind: ConnectDeviceKind,
    val protocol: Int = CONNECT_PROTOCOL,
    /** Random, fresh for this connection; the other side's proof is made over it. */
    val nonce: String,
) : ConnectMessage

/**
 * A device already paired, coming back: its half of a fresh key exchange
 * ([share]), and [proof] that it holds the pairing key, made over that and
 * both [Hello]s. The key itself never crosses the network.
 */
@Serializable
@SerialName("auth")
data class Auth(val proof: String, val share: String) : ConnectMessage

/** The other side knew the key too: its half of the exchange, and its own proof. */
@Serializable
@SerialName("accepted")
data class Accepted(val share: String, val proof: String) : ConnectMessage

/**
 * A device not paired yet, starting SPAKE2 with the code it was given: its
 * share, with the code mixed in. Nothing in it can be tested against a code.
 */
@Serializable
@SerialName("pair")
data class PairRequest(val share: String) : ConnectMessage

/** The listener's SPAKE2 share, and its proof of the key it arrived at. */
@Serializable
@SerialName("pair-challenge")
data class PairChallenge(val share: String, val confirm: String) : ConnectMessage

/** The dialer's proof of the key it arrived at: matches only if both used the same code. */
@Serializable
@SerialName("pair-confirm")
data class PairConfirm(val confirm: String) : ConnectMessage

/** Pairing worked: both now hold the same key. Encrypted messages follow. */
@Serializable
@SerialName("welcome")
data object Welcome : ConnectMessage

/** The other side refused: wrong proof, wrong code, or too many tries. */
@Serializable
@SerialName("refused")
data class Refused(val reason: RefusalReason) : ConnectMessage

@Serializable
enum class RefusalReason { NOT_PAIRED, WRONG_CODE, TOO_MANY_TRIES, NO_CODE_SHOWN, OLD_PROTOCOL }

/** A song as Connect carries it: enough to play it from YouTube Music on the other side. */
@Serializable
data class ConnectSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0,
    /** "3:42", as the song's own row shows it. */
    val durationText: String? = null,
)

/**
 * What a device is playing, sent whenever it changes and every few seconds
 * while it plays. [positionMs] was the playhead at [sampledAtMs] on the
 * sender's wall clock; the receiver runs it on from there.
 */
@Serializable
@SerialName("state")
data class NowPlaying(
    val song: ConnectSong? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val sampledAtMs: Long = 0,
    val volume: Float = 1f,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    /**
     * The playing song and what is lined up after it, sent when the song changes, so a remote
     * that has none of it in its own queue can show the same running order. Null between changes.
     */
    val upNext: List<ConnectSong>? = null,
) : ConnectMessage

/** Steer the other device's player. */
@Serializable
@SerialName("command")
data class Command(val action: Action, val value: Long = 0, val level: Float = 0f) : ConnectMessage {
    @Serializable
    enum class Action { PLAY, PAUSE, TOGGLE, NEXT, PREVIOUS, SEEK, VOLUME, STOP }
}

/**
 * "Play this there": the sender hands its queue over, at [index] and
 * [positionMs], and stops playing itself. The receiver starts playing it and
 * from then on reports [NowPlaying].
 */
@Serializable
@SerialName("take_over")
data class TakeOver(
    val queue: List<ConnectSong>,
    val index: Int,
    val positionMs: Long,
    val play: Boolean = true,
) : ConnectMessage

/**
 * The queue changed on one side while the music plays on the other: [queue] is the playing
 * song and what follows it (at most [CONNECT_QUEUE_WINDOW] songs: all of it, as a rule), [index] the playing one.
 * The device playing the music keeps the song going and takes the rest as what comes next
 * (see [spliceAfterPlaying]). Sent by the remote; the player answers with [NowPlaying.upNext],
 * so both end up showing the same running order. Older versions don't know this message and
 * skip it.
 */
@Serializable
@SerialName("queue")
data class QueueUpdate(val queue: List<ConnectSong>, val index: Int = 0) : ConnectMessage

/** Ask the other side to hand its music back here: it answers with a [TakeOver]. */
@Serializable
@SerialName("hand_back")
data object HandBack : ConnectMessage

@Serializable
@SerialName("ping")
data object Ping : ConnectMessage

@Serializable
@SerialName("pong")
data object Pong : ConnectMessage

/** The version both ends must speak. Raised when a message changes in a way the other can't read. */
const val CONNECT_PROTOCOL = 2

/**
 * The most songs a running order carries, the playing one first. The whole queue travels with
 * the music up to this many, so the device playing holds the same queue as the one steering it
 * and each can take the other's order as it stands; past it, only this much of it is shared.
 * 300 songs come to well under [ConnectLink.MAX_MESSAGE_CHARS].
 */
const val CONNECT_QUEUE_WINDOW = 300

/**
 * The most songs a running order carries, the playing one first. The whole queue travels with
 * the music up to this many, so the device playing holds the same queue as the one steering it
 * and each can take the other's order as it stands; past it, only this much of it is shared.
 * 300 songs come to well under [ConnectLink.MAX_MESSAGE_CHARS].
 */
const val CONNECT_QUEUE_WINDOW = 300

/** The TCP port a device listens on, and the UDP port its beacons go out on. */
const val CONNECT_PORT = 47_700
const val CONNECT_BEACON_PORT = 47_701

internal val ConnectJson = Json {
    classDiscriminator = "type"
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** One message as the single line it travels as. */
fun ConnectMessage.toLine(): String = ConnectJson.encodeToString(ConnectMessage.serializer(), this)

/** A line back into its message, or null if it isn't one this version reads. */
fun connectMessageOf(line: String): ConnectMessage? =
    runCatching { ConnectJson.decodeFromString(ConnectMessage.serializer(), line) }.getOrNull()

/**
 * Whether [ConnectSong.videoId] is a plain YouTube video id, the only kind Connect carries.
 * Anything else (a WebDAV, local-file or addon id) is refused on arrival: those ids name a
 * file or address for this device to open, and a paired device should not get to choose one.
 */
val ConnectSong.isYouTubeId: Boolean get() = YOUTUBE_VIDEO_ID.matches(videoId)

private val YOUTUBE_VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

/**
 * [this], with what a paired device may not ask for taken out: a [TakeOver] or [QueueUpdate]
 * keeps only the songs with YouTube ids, its position moved to match.
 */
fun ConnectMessage.sanitized(): ConnectMessage? = when (this) {
    is TakeOver -> keptFrom(queue, index)?.let { (kept, at, samePlace) ->
        copy(queue = kept, index = at, positionMs = if (samePlace) positionMs else 0L)
    }
    is QueueUpdate -> keptFrom(queue, index)?.let { (kept, at, _) -> copy(queue = kept, index = at) }
    else -> this
}

/**
 * The YouTube songs of [queue], where [index] lands among them (the next kept one if that
 * song itself went), and whether it is still the same song. Null if none are left.
 */
private fun keptFrom(queue: List<ConnectSong>, index: Int): Triple<List<ConnectSong>, Int, Boolean>? {
    val kept = queue.withIndex().filter { it.value.isYouTubeId }
    if (kept.isEmpty()) return null
    val at = kept.indexOfFirst { it.index >= index }.let { if (it < 0) kept.lastIndex else it }
    return Triple(kept.map { it.value }, at, kept[at].index == index)
}

/** How to bring a queue in line with another device's running order, after the playing song. */
data class QueueSplice(
    /** How many songs straight after the playing one to take out. */
    val removeCount: Int,
    /** What goes in their place, in order. */
    val insert: List<ConnectSong>,
)

/**
 * What to change after the playing song so that what follows it matches [incoming]: another
 * device's running order, the playing song somewhere in it and what follows after. Null if
 * [playingId] isn't in it (the two are out of step; the next song change sorts that out) or
 * nothing needs to change.
 *
 * [localAfter] is every song id queued after the playing one here. A running order is capped
 * at [CONNECT_QUEUE_WINDOW]: one that fills it may have more behind it, so only as many songs
 * as it names are replaced and the rest of the queue here stays; a shorter one is all there is.
 */
fun spliceAfterPlaying(localAfter: List<String>, incoming: List<ConnectSong>, playingId: String): QueueSplice? {
    val at = incoming.indexOfFirst { it.videoId == playingId }
    if (at < 0) return null
    val wanted = incoming.drop(at + 1)
    val complete = incoming.size < CONNECT_QUEUE_WINDOW
    val removeCount = if (complete) localAfter.size else minOf(localAfter.size, wanted.size)
    if (localAfter.take(removeCount) == wanted.map { it.videoId } && removeCount == wanted.size) return null
    return QueueSplice(removeCount, wanted)
}
