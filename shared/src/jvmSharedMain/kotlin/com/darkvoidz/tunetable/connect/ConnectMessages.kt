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
 * JSON over a plain TCP connection between them (see [ConnectLink]). No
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
 * A device already paired, proving it: [ConnectPairing.proof] of the pairing's
 * key over both [Hello.nonce]s. The key itself never crosses the network.
 */
@Serializable
@SerialName("auth")
data class Auth(val proof: String) : ConnectMessage

/**
 * A device not paired yet, proving it knows the code shown on the other one:
 * [ConnectPairing.codeProof] over both nonces. The code itself never crosses
 * the network either.
 */
@Serializable
@SerialName("pair")
data class PairRequest(val proof: String) : ConnectMessage

/** The other side accepted: both now hold the same key, derived from the code. */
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
const val CONNECT_PROTOCOL = 1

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
 * [this], with what a paired device may not ask for taken out: a [TakeOver] keeps only the
 * songs with YouTube ids, its position moved to match.
 */
fun ConnectMessage.sanitized(): ConnectMessage? = when (this) {
    is TakeOver -> {
        val kept = queue.withIndex().filter { it.value.isYouTubeId }
        if (kept.isEmpty()) {
            null
        } else {
            val at = kept.indexOfFirst { it.index >= index }.let { if (it < 0) kept.lastIndex else it }
            val samePlace = kept[at].index == index
            copy(queue = kept.map { it.value }, index = at, positionMs = if (samePlace) positionMs else 0L)
        }
    }
    else -> this
}
