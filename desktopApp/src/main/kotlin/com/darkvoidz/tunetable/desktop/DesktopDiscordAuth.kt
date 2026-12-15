package com.darkvoidz.tunetable.desktop

import com.darkvoidz.tunetable.data.discord.DiscordOAuthApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.net.URI
import java.net.URLDecoder

/**
 * Discord sign-in for the desktop: Discord's own Authorize page in the user's
 * browser, which sends them back to a one-time listener on this computer.
 *
 * TuneTable gets a key limited to showing what's playing, never the account's
 * own token. It is kept in the system keyring and nowhere else; with no keyring
 * it lives in memory and the user connects again after a restart.
 */
internal object DesktopDiscordAuth {

    /** Must match a redirect added to TuneTable's Discord application. */
    const val REDIRECT_URI = "http://127.0.0.1:$PORT/callback"

    /** Why a sign-in did not finish, for the settings footer. */
    class SignInFailed(message: String) : Exception(message)

    private val lock = Mutex()
    private var lastForcedAt = 0L
    @Volatile private var memory: Stored? = null
    @Volatile private var loaded = false

    private data class Stored(val access: String, val refresh: String, val expiresAt: Long)

    /** The Authorization header value to connect with, or "" when not signed in. */
    fun storedAuthorization(): String = load()?.let { "Bearer ${it.access}" }.orEmpty()

    /**
     * Opens the Authorize page and waits for Discord to send the user back.
     * Returns the Authorization header value. Cancelling stops the listener.
     */
    suspend fun signIn(): String = withContext(Dispatchers.IO) {
        val verifier = DiscordOAuthApi.randomString(64)
        val state = DiscordOAuthApi.randomString(24)
        val server = try {
            ServerSocket(PORT, 1, InetAddress.getLoopbackAddress())
        } catch (_: Exception) {
            throw SignInFailed("Another sign-in is already waiting. Finish or cancel it first.")
        }
        server.use {
            DesktopExternalLinks.open(DiscordOAuthApi.authorizeUrl(REDIRECT_URI, state, verifier))
                .getOrElse { throw SignInFailed("Couldn't open your browser.") }
            val query = withTimeoutOrNull(TIMEOUT_MS) { awaitCallback(server, state) }
                ?: throw SignInFailed("The sign-in took too long. Try again.")
            val code = query["code"]
                ?: throw SignInFailed(
                    if (query["error"] == "access_denied") "You didn't authorize TuneTable." else "Discord didn't finish the sign-in.",
                )
            val tokens = runCatching { DiscordOAuthApi.exchange(code, verifier, REDIRECT_URI) }
                .getOrElse { throw SignInFailed("Discord didn't finish the sign-in. Try again.") }
            save(tokens, previousRefresh = null) ?: throw SignInFailed("Discord didn't finish the sign-in. Try again.")
            storedAuthorization()
        }
    }

    /**
     * The Authorization header value, renewed first when it is close to
     * expiring, or when [force]d because Discord turned it down. "" once
     * Discord no longer accepts the refresh token, which signs the user out.
     */
    suspend fun freshAuthorization(force: Boolean = false): String = lock.withLock {
        val stored = load() ?: return ""
        val now = System.currentTimeMillis()
        val forcing = force && now - lastForcedAt > FORCE_GAP_MS
        if (!forcing && now < stored.expiresAt - RENEW_EARLY_MS) return storedAuthorization()
        if (forcing) lastForcedAt = now
        val result = withContext(Dispatchers.IO) { runCatching { DiscordOAuthApi.refresh(stored.refresh) } }
        result.getOrNull()?.let { tokens ->
            if (save(tokens, stored.refresh) != null) return storedAuthorization()
        }
        if ((result.exceptionOrNull() as? DiscordOAuthApi.HttpError)?.rejected == true) {
            forget()
            return ""
        }
        storedAuthorization()
    }

    /** Signs out here and tells Discord to drop the keys. */
    suspend fun signOut() {
        val stored = load()
        forget()
        if (stored != null) {
            withContext(Dispatchers.IO) {
                runCatching { DiscordOAuthApi.revoke(stored.refresh, "refresh_token") }
                runCatching { DiscordOAuthApi.revoke(stored.access, "access_token") }
            }
        }
    }

    private suspend fun awaitCallback(server: ServerSocket, state: String): Map<String, String> =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { runCatching { server.close() } }
            while (continuation.isActive) {
                val socket = try {
                    server.accept()
                } catch (_: SocketException) {
                    return@suspendCancellableCoroutine
                }
                socket.use { client ->
                    client.soTimeout = 5_000
                    val line = runCatching { client.getInputStream().bufferedReader().readLine() }.getOrNull().orEmpty()
                    val target = line.split(' ').getOrNull(1).orEmpty()
                    val uri = runCatching { URI("http://127.0.0.1$target") }.getOrNull()
                    val query = uri?.takeIf { it.path == "/callback" }?.rawQuery?.let(::parseQuery)
                    // Only an answer to this sign-in counts; anything else gets a 404.
                    val ours = query != null && query["state"] == state
                    val body = if (ours) PAGE else "Not found"
                    val status = if (ours) "200 OK" else "404 Not Found"
                    runCatching {
                        client.getOutputStream().write(
                            ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
                                "Content-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body").toByteArray(),
                        )
                    }
                    if (ours) {
                        continuation.resumeWith(Result.success(query!!))
                        return@suspendCancellableCoroutine
                    }
                }
            }
        }

    private fun parseQuery(raw: String): Map<String, String> =
        raw.split('&').mapNotNull { part ->
            val index = part.indexOf('=')
            if (index <= 0) null else URLDecoder.decode(part.substring(0, index), "UTF-8") to
                URLDecoder.decode(part.substring(index + 1), "UTF-8")
        }.toMap()

    private fun load(): Stored? {
        if (loaded) return memory
        val text = runCatching { DesktopSecretStore.lookup(ATTRIBUTES)?.toString(Charsets.UTF_8) }.getOrNull()
        memory = text?.let { raw ->
            runCatching {
                val json = Json.parseToJsonElement(raw).jsonObject
                fun field(name: String) = json[name]?.jsonPrimitive?.contentOrNull
                Stored(field("access")!!, field("refresh")!!, field("expiresAt")!!.toLong())
            }.getOrNull()
        }
        loaded = true
        return memory
    }

    private fun save(tokens: DiscordOAuthApi.Tokens, previousRefresh: String?): Stored? {
        // Discord sends a new refresh token with each renewal; the old one stops working.
        val refresh = tokens.refresh ?: previousRefresh ?: return null
        val stored = Stored(tokens.access, refresh, System.currentTimeMillis() + tokens.expiresInS * 1000)
        memory = stored
        loaded = true
        val json = JsonObject(
            mapOf(
                "access" to JsonPrimitive(stored.access),
                "refresh" to JsonPrimitive(stored.refresh),
                "expiresAt" to JsonPrimitive(stored.expiresAt.toString()),
            ),
        ).toString()
        runCatching { DesktopSecretStore.store("TuneTable Discord", ATTRIBUTES, json.toByteArray()) }
        return stored
    }

    private fun forget() {
        memory = null
        loaded = true
        runCatching { DesktopSecretStore.remove(ATTRIBUTES) }
    }

    private val ATTRIBUTES = mapOf("application" to "tunetable", "account" to "discord")

    private const val TIMEOUT_MS = 5 * 60_000L
    private const val RENEW_EARLY_MS = 10 * 60_000L
    private const val FORCE_GAP_MS = 10 * 60_000L

    private const val PAGE =
        "<!doctype html><meta charset=utf-8><title>TuneTable</title>" +
            "<body style=\"font:16px system-ui;background:#111;color:#eee;display:grid;place-items:center;height:90vh\">" +
            "<p>Done. You can close this tab and go back to TuneTable.</p>"
}

private const val PORT = 53134
