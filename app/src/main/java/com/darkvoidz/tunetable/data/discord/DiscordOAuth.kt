package com.darkvoidz.tunetable.data.discord

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import com.darkvoidz.tunetable.auth.EncryptedPrefs
import com.darkvoidz.tunetable.data.TrackLog
import com.darkvoidz.tunetable.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Signing in to Discord the way Discord intends: its own Authorize screen, and
 * back with a key that can only show what you're listening to.
 *
 * TuneTable never sees the account's password or its own login token. The user
 * approves TuneTable on discord.com (or in the Discord app), Discord sends them
 * back through [REDIRECT_URI], and the code that comes with them is swapped for
 * an access token limited to [SCOPES]. The key expires and is renewed with the
 * refresh token; it can be withdrawn at any time in Discord's Settings →
 * Authorized Apps, and signing out here revokes it with Discord.
 *
 * This is the OAuth 2.0 authorization code flow with PKCE, for a public client:
 * no client secret exists in the app, because one in an open-source app would
 * not stay secret. The application ([DiscordApplication.ID]) must have Public
 * Client turned on, the redirect below registered, and the Social SDK enabled so
 * that `sdk.social_layer_presence` may be asked for.
 *
 * The tokens live only in an encrypted store. Where the phone's Keystore can't
 * give one, they're kept in memory for this run and asked for again next time —
 * never written down in the clear.
 */
object DiscordOAuth {
    /** Where Discord sends the user back; registered on the application's OAuth2 page. */
    val REDIRECT_URI = "discord-${DiscordApplication.ID}:/authorize/callback"

    /**
     * The presence scope, and `identify` for the name and picture shown on the
     * Discord page. `openid` comes with the presence scope by Discord's rules.
     */
    const val SCOPES = "openid identify sdk.social_layer_presence"

    /** Sent with every request, so Discord can see which app is asking. */
    const val USER_AGENT = "TuneTable (https://github.com/darkvoidz/TuneTable)"

    private const val AUTHORIZE_URL = "https://discord.com/oauth2/authorize"
    private const val TOKEN_URL = "https://discord.com/api/v10/oauth2/token"
    private const val REVOKE_URL = "https://discord.com/api/v10/oauth2/token/revoke"

    /** Renewed this long before it runs out, so a long session never meets an expired key. */
    private const val RENEW_EARLY_MS = 10 * 60_000L

    private const val KEY_ACCESS = "access_token"
    private const val KEY_REFRESH = "refresh_token"
    private const val KEY_EXPIRES_AT = "expires_at"
    private const val KEY_VERIFIER = "pending_verifier"
    private const val KEY_STATE = "pending_state"

    /** What the Discord page shows while a sign-in is under way, or how it ended. */
    sealed interface Status {
        data object Idle : Status
        data object Working : Status
        data class Failed(val reason: Reason) : Status
    }

    enum class Reason {
        /** The user pressed Cancel on Discord's screen. */
        DENIED,

        /** Discord or the network said no; trying again may work. */
        FAILED,

        /** No browser or Discord app could open the Authorize page. */
        NO_BROWSER,
    }

    /** At most one forced renewal this often; see [freshAuthorization]. */
    private const val FORCE_GAP_MS = 10 * 60_000L

    @Volatile
    private var lastForcedAt = 0L

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshLock = Mutex()
    private val random = SecureRandom()

    /** The encrypted store, or null where the Keystore can't provide one. */
    private var store: SharedPreferences? = null

    /** The same values, for this run only, when [store] is null. */
    private val memory = mutableMapOf<String, String>()

    fun init(context: Context) {
        store = EncryptedPrefs.openSecure(context, "discord_oauth")
    }

    /** The Authorization header value for the signed-in account, or "" when signed out. */
    fun storedAuthorization(): String = read(KEY_ACCESS)?.let { "Bearer $it" }.orEmpty()

    val signedIn: Boolean get() = read(KEY_REFRESH) != null

    /**
     * Opens Discord's Authorize page. A fresh PKCE verifier and state are kept
     * until Discord sends the user back, in the store rather than in memory, so
     * a sign-in still completes if Android closed TuneTable while the browser
     * was up.
     */
    fun start(context: Context) {
        val verifier = randomString(64)
        val state = randomString(24)
        write(KEY_VERIFIER, verifier)
        write(KEY_STATE, state)
        val uri = Uri.parse(AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("client_id", DiscordApplication.ID)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challengeOf(verifier))
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("prompt", "consent")
            .build()
        _status.value = Status.Idle
        // Whatever the pre-2.0 WebView login left behind goes now.
        runCatching { com.darkvoidz.tunetable.auth.clearDiscordWebSession() }
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: ActivityNotFoundException) {
            _status.value = Status.Failed(Reason.NO_BROWSER)
        }
    }

    /**
     * Finishes a sign-in from the link Discord sent the user back with. Run on
     * this object's own scope, so it isn't cut short by the screen that received
     * the link closing.
     */
    fun handleRedirect(uri: Uri) {
        val verifier = read(KEY_VERIFIER)
        val expectedState = read(KEY_STATE)
        remove(KEY_VERIFIER, KEY_STATE)
        val code = uri.getQueryParameter("code")
        when {
            uri.getQueryParameter("error") == "access_denied" -> {
                _status.value = Status.Failed(Reason.DENIED)
                return
            }
            // A link that doesn't answer the sign-in this app started — an old
            // one, or one some other app made up — is turned away unread.
            code == null || verifier == null || expectedState == null ||
                uri.getQueryParameter("state") != expectedState -> {
                TrackLog.d("Discord", "sign-in link did not match a pending sign-in", about = null)
                _status.value = Status.Failed(Reason.FAILED)
                return
            }
        }
        _status.value = Status.Working
        scope.launch {
            val tokens = runCatching {
                post(
                    TOKEN_URL,
                    mapOf(
                        "client_id" to DiscordApplication.ID,
                        "grant_type" to "authorization_code",
                        "code" to code!!,
                        "redirect_uri" to REDIRECT_URI,
                        "code_verifier" to verifier!!,
                    ),
                )
            }.getOrNull()
            if (tokens == null || !save(tokens)) {
                _status.value = Status.Failed(Reason.FAILED)
                return@launch
            }
            TrackLog.d("Discord", "signed in", about = null)
            AppSettings.setDiscordToken(storedAuthorization())
            _status.value = Status.Idle
        }
    }

    /**
     * The Authorization header value to connect with, renewed first when the key
     * is close to running out. "" when there's no account, or when Discord no
     * longer accepts the refresh token, which signs the account out: the user has
     * withdrawn TuneTable in Authorized Apps, or the key was revoked.
     */
    suspend fun freshAuthorization(force: Boolean = false): String = refreshLock.withLock {
        val refresh = read(KEY_REFRESH) ?: return ""
        val expiresAt = read(KEY_EXPIRES_AT)?.toLongOrNull() ?: 0L
        val now = System.currentTimeMillis()
        // A forced renewal answers Discord turning the key down. Once in a while
        // at most, so a connection Discord keeps refusing can't spin through
        // renewals as fast as it reconnects.
        val forcing = force && now - lastForcedAt > FORCE_GAP_MS
        if (!forcing && now < expiresAt - RENEW_EARLY_MS) {
            return storedAuthorization()
        }
        if (forcing) lastForcedAt = now
        val result = withContext(Dispatchers.IO) {
            runCatching {
                post(
                    TOKEN_URL,
                    mapOf(
                        "client_id" to DiscordApplication.ID,
                        "grant_type" to "refresh_token",
                        "refresh_token" to refresh,
                    ),
                )
            }
        }
        val tokens = result.getOrNull()
        if (tokens != null && save(tokens)) {
            val auth = storedAuthorization()
            AppSettings.setDiscordToken(auth)
            return auth
        }
        if ((result.exceptionOrNull() as? HttpError)?.rejected == true) {
            // Withdrawn on Discord's side: nothing to renew any more.
            TrackLog.d("Discord", "refresh rejected; signing out", about = null)
            forget()
            AppSettings.clearDiscordAccount()
            return ""
        }
        // Offline, most likely: keep what there is and try again later.
        storedAuthorization()
    }

    /** Time until the key should be renewed, for the service's renewal timer. */
    fun millisUntilRenewal(): Long? {
        val expiresAt = read(KEY_EXPIRES_AT)?.toLongOrNull() ?: return null
        return (expiresAt - RENEW_EARLY_MS - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    /** Puts away a failed sign-in's message. */
    fun clearStatus() {
        _status.value = Status.Idle
    }

    /** Signs out: tells Discord to drop both keys, then forgets them here. */
    fun signOut() {
        val access = read(KEY_ACCESS)
        val refresh = read(KEY_REFRESH)
        forget()
        _status.value = Status.Idle
        scope.launch {
            // Refresh first: revoking it takes the access token with it.
            listOfNotNull(refresh to "refresh_token", access to "access_token")
                .filter { it.first != null }
                .forEach { (token, hint) ->
                    runCatching {
                        post(
                            REVOKE_URL,
                            mapOf(
                                "client_id" to DiscordApplication.ID,
                                "token" to token!!,
                                "token_type_hint" to hint,
                            ),
                        )
                    }
                }
        }
    }

    private fun forget() {
        remove(KEY_ACCESS, KEY_REFRESH, KEY_EXPIRES_AT, KEY_VERIFIER, KEY_STATE)
    }

    private fun save(tokens: JSONObject): Boolean {
        val access = tokens.optString("access_token").takeIf { it.isNotEmpty() } ?: return false
        // Discord sends a new refresh token with each renewal; the old one stops working.
        val refresh = tokens.optString("refresh_token").takeIf { it.isNotEmpty() } ?: read(KEY_REFRESH) ?: return false
        val lifetimeS = tokens.optLong("expires_in", 0L).takeIf { it > 0 } ?: 604_800L
        write(KEY_ACCESS, access)
        write(KEY_REFRESH, refresh)
        write(KEY_EXPIRES_AT, (System.currentTimeMillis() + lifetimeS * 1000).toString())
        return true
    }

    private class HttpError(val code: Int) : Exception("HTTP $code") {
        /** Discord's answer to a refresh token it won't accept any more. */
        val rejected: Boolean get() = code == 400 || code == 401
    }

    private fun post(url: String, form: Map<String, String>): JSONObject {
        val body = form.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }.toByteArray()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            if (code !in 200..299) throw HttpError(code)
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun read(key: String): String? =
        store?.getString(key, null) ?: synchronized(memory) { memory[key] }

    private fun write(key: String, value: String) {
        val prefs = store
        if (prefs != null) {
            prefs.edit().putString(key, value).apply()
        } else {
            synchronized(memory) { memory[key] = value }
        }
    }

    private fun remove(vararg keys: String) {
        store?.edit()?.apply { keys.forEach(::remove) }?.apply()
        synchronized(memory) { keys.forEach(memory::remove) }
    }

    private fun randomString(length: Int): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        return buildString(length) { repeat(length) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }

    /** RFC 7636's S256: the verifier's SHA-256, base64url without padding. */
    internal fun challengeOf(verifier: String): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
        )
}
