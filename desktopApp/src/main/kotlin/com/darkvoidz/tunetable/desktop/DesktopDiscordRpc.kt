package com.darkvoidz.tunetable.desktop

import com.darkvoidz.tunetable.data.discord.DiscordApplication
import com.darkvoidz.tunetable.data.discord.DiscordOAuthApi
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.model.artworkAt
import com.my.kizzy.rpc.KizzyRPC
import com.my.kizzy.rpc.RpcImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.JsonObject
import java.util.Locale

/**
 * Publishes what is playing to Discord as a Rich Presence activity.
 *
 * **The local socket, preferred.** A Discord client running on this machine
 * listens on a named pipe, and an application sets a presence through it with
 * nothing but its own application id: no sign-in at all. That is Discord's
 * official Rich Presence route for desktop apps.
 *
 * **A signed-in connection, when there is no local Discord.** The user
 * authorizes TuneTable on Discord's own Authorize page ([DesktopDiscordAuth]),
 * which gives a key that can only show what's playing, the same way the phone
 * app connects. TuneTable never sees the account's own token.
 */
internal object DesktopDiscordRpc {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var rpc: KizzyRPC? = null
    private var ipc: DesktopDiscordIpc? = null
    private var lastKey: String? = null

    private val _localClient = MutableStateFlow(false)

    /** Whether a Discord on this machine is answering, so no token is needed. */
    val localClient: StateFlow<Boolean> = _localClient

    /** Looks for a local Discord. Cheap, and the answer changes when one starts. */
    fun refreshLocalClient() {
        scope.launch {
            val found = DesktopDiscordIpc.connect(APPLICATION_ID)
            if (found != null) {
                ipc?.close()
                ipc = found
                _localClient.value = true
            } else {
                _localClient.value = ipc != null
            }
        }
    }

    private val _username = MutableStateFlow(DesktopPersistence().string(KEY_USERNAME, ""))

    /** Who the stored token belongs to, for the settings row to name. */
    val username: StateFlow<String> = _username

    private val _enabled = MutableStateFlow(DesktopPersistence().boolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled

    private val _token = MutableStateFlow("")

    /** The Authorization header value for the signed-in connection, or "" when not signed in. */
    val token: StateFlow<String> = _token

    private val _reauthorize = MutableStateFlow(false)

    /** Set when an old account-token sign-in was dropped, so settings can say why. */
    val reauthorize: StateFlow<Boolean> = _reauthorize

    init {
        val persistence = DesktopPersistence()
        // Older versions kept the account's own token here. It is never used
        // again: drop it and ask the user to connect through Authorize.
        if (persistence.string(KEY_LEGACY_TOKEN, "").isNotBlank()) {
            persistence.saveString(KEY_LEGACY_TOKEN, "")
            persistence.saveString(KEY_USERNAME, "")
            _username.value = ""
            _reauthorize.value = true
        }
        scope.launch { _token.value = DesktopDiscordAuth.storedAuthorization() }
    }

    /** Sends the user to Discord's Authorize page and waits for them to come back. */
    suspend fun signIn() {
        val authorization = DesktopDiscordAuth.signIn()
        val user = KizzyRPC.getUserInfo(authorization, DiscordOAuthApi.USER_AGENT).getOrNull()
        DesktopPersistence().saveString(KEY_USERNAME, user?.name.orEmpty())
        _username.value = user?.name.orEmpty()
        _reauthorize.value = false
        useAuthorization(authorization)
        setEnabled(true)
    }

    fun signOut() {
        setEnabled(false)
        DesktopPersistence().saveString(KEY_USERNAME, "")
        _token.value = ""
        _username.value = ""
        scope.launch { DesktopDiscordAuth.signOut() }
    }

    fun dismissReauthorize() {
        _reauthorize.value = false
    }

    /** Switches to a new key, dropping a connection made with the old one. */
    private fun useAuthorization(authorization: String) {
        if (authorization == _token.value) return
        _token.value = authorization
        rpc?.closeRPC()
        rpc = null
        lastKey = null
        if (authorization.isBlank()) {
            _username.value = ""
            DesktopPersistence().saveString(KEY_USERNAME, "")
        }
    }

    fun setEnabled(value: Boolean) {
        DesktopPersistence().saveBoolean(KEY_ENABLED, value)
        _enabled.value = value
        if (!value) clear()
    }

    /**
     * Pushes the current track, or takes the presence down.
     *
     * Discord counts the progress bar down on its own clock from the start and
     * end instants, so a presence set once stays correct for the rest of the
     * track and only a real change is worth sending — which is what [lastKey]
     * decides. Playback speed is divided out of both instants: at 1.5x the
     * wall-clock time left is not the media time left, and a presence that
     * ignored that would finish its countdown mid-song.
     */
    fun onPlaybackStateChanged(state: DesktopPlaybackState, speed: Float) {
        if (!_enabled.value) return
        if (_token.value.isBlank() && ipc == null) return
        val song = state.song
        if (song == null || !state.isPlaying) {
            clear()
            return
        }
        val key = "${song.videoId}|${state.durationMs}|$speed"
        if (key == lastKey) return
        lastKey = key
        val position = state.positionMs
        val duration = state.durationMs.takeIf { it > 0 } ?: 0L
        scope.launch {
            val now = System.currentTimeMillis()
            val elapsed = (position / speed).toLong()
            val remaining = ((duration - position).coerceAtLeast(0L) / speed).toLong()
            val title = if (speed != 1.0f) {
                "${song.title} [${String.format(Locale.ROOT, "%.2fx", speed)}]"
            } else {
                song.title
            }
            // The socket first, and the gateway only if there is no socket:
            // publishing through both would put the same presence up twice.
            val local = ipc
            if (local != null) {
                val sent = runCatching {
                    local.setActivity(ipcActivity(song, title, now - elapsed, now + remaining))
                }.isSuccess
                if (sent) return@launch
                // A client that has quit takes its socket with it.
                ipc = null
                _localClient.value = false
            }
            if (_token.value.isBlank()) return@launch
            // Renewed shortly before it runs out; a new key means a new connection.
            useAuthorization(DesktopDiscordAuth.freshAuthorization())
            val authorization = _token.value
            if (authorization.isBlank()) return@launch
            runCatching {
                val client = rpc ?: KizzyRPC(
                    token = authorization,
                    os = if (DesktopPlatform.isWindows) "Windows" else "Linux",
                    browser = "TuneTable",
                    device = "TuneTable",
                    userAgent = DiscordOAuthApi.USER_AGENT,
                    onAuthFailed = {
                        // Discord turned the key down: renew it, and publish again on the next change.
                        scope.launch { useAuthorization(DesktopDiscordAuth.freshAuthorization(force = true)) }
                    },
                ).also { rpc = it }

                client.setActivity(
                    name = DesktopDiscordSettings.activityName.value
                        .ifBlank { DesktopDiscordSettings.APP_NAME },
                    details = title,
                    state = song.artist,
                    detailsUrl = watchUrl(song),
                    // Never null: an activity with no large image falls back to
                    // whatever icon the application id points at, which is not
                    // ours to set.
                    largeImage = RpcImage.ExternalImage(
                        song.artworkAt(ART_PX)?.takeIf { it.startsWith("http") } ?: FALLBACK_ART_URL,
                    ),
                    smallImage = null,
                    largeText = song.albumName,
                    buttons = buttonLabels(song).takeIf { it.isNotEmpty() },
                    type = when (DesktopDiscordSettings.activityType.value) {
                        "playing" -> KizzyRPC.Type.PLAYING
                        "watching" -> KizzyRPC.Type.WATCHING
                        "competing" -> KizzyRPC.Type.COMPETING
                        else -> KizzyRPC.Type.LISTENING
                    },
                    statusDisplayType = if (DesktopDiscordSettings.useDetails.value) {
                        KizzyRPC.StatusDisplayType.DETAILS
                    } else {
                        KizzyRPC.StatusDisplayType.STATE
                    },
                    since = now,
                    startTime = now - elapsed,
                    endTime = now + remaining,
                    applicationId = APPLICATION_ID,
                    status = DesktopDiscordSettings.status.value,
                )
            }
        }
    }

    fun clear() {
        lastKey = null
        runCatching { ipc?.setActivity(null) }
        rpc?.closeRPC()
        rpc = null
    }

    /**
     * The activity as the local socket wants it.
     *
     * The same fields the gateway payload carries, in the shape SET_ACTIVITY
     * takes. Artwork goes over as a plain URL: mirroring it onto Discord's CDN
     * needs a signed-in key, and the client resolves an http asset by
     * itself.
     */
    private fun ipcActivity(song: Song, title: String, startMs: Long, endMs: Long): JsonObject = buildJsonObject {
        put("type", DesktopDiscordSettings.activityNumber(DesktopDiscordSettings.activityType.value))
        DesktopDiscordSettings.activityName.value.takeIf(String::isNotBlank)?.let { put("name", it) }
        put("details", title)
        put("state", song.artist)
        // Which line Discord bolds, and repeats beside the name in a member
        // list — the whole point of "Lead with the song".
        put("status_display_type", if (DesktopDiscordSettings.useDetails.value) 1 else 2)
        putJsonObject("timestamps") {
            put("start", startMs)
            put("end", endMs)
        }
        putJsonObject("assets") {
            put("large_image", song.artworkAt(ART_PX)?.takeIf { it.startsWith("http") } ?: FALLBACK_ART_URL)
            song.albumName?.let { put("large_text", it) }
        }
        val labels = buttonLabels(song)
        if (labels.isNotEmpty()) {
            putJsonArray("buttons") {
                labels.forEach { (label, url) ->
                    add(buildJsonObject { put("label", label); put("url", url) })
                }
            }
        }
    }

    /** The buttons as configured: text with its variables filled in, and hidden ones dropped. */
    private fun buttonLabels(song: Song): List<Pair<String, String>> = buildList {
        val settings = DesktopDiscordSettings
        if (settings.button1Visible.value) {
            val text = settings.button1Text.value.ifEmpty { DesktopDiscordSettings.DEFAULT_BUTTON_1 }
            add(settings.resolveVariables(text, song.title, song.artist, song.albumName) to watchUrl(song))
        }
        if (settings.button2Visible.value) {
            val text = settings.button2Text.value.ifEmpty { DesktopDiscordSettings.DEFAULT_BUTTON_2 }
            add(settings.resolveVariables(text, song.title, song.artist, song.albumName) to PROJECT_URL)
        }
    }

    private fun watchUrl(song: Song) = "https://music.youtube.com/watch?v=${song.videoId}"

    private const val KEY_LEGACY_TOKEN = "discord_token"
    private const val KEY_USERNAME = "discord_username"
    private const val KEY_ENABLED = "discord_rpc_enabled"

    private const val APPLICATION_ID = DiscordApplication.ID
    private const val PROJECT_URL = "https://github.com/darkvoidz/TuneTable"
    private const val ART_PX = 480
    private const val FALLBACK_ART_URL =
        "https://raw.githubusercontent.com/darkvoidz/TuneTable/main/docs/readme/icon.png"
}
