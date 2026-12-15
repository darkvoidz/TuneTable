package com.darkvoidz.tunetable.data.discord

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Discord's OAuth 2.0 endpoints, as the phone and the desktop both sign in:
 * the authorization code flow with PKCE, for a public client — TuneTable's own
 * application ([DiscordApplication.ID]), with no client secret, because one in
 * an open-source app would not stay secret.
 *
 * Only the requests live here. Where the user is sent to approve, how they come
 * back, and where the keys are kept differ per platform and stay with each.
 */
object DiscordOAuthApi {
    /**
     * The presence scope, and `identify` for the name and picture shown in
     * settings. `openid` comes with the presence scope by Discord's rules.
     */
    const val SCOPES = "openid identify sdk.social_layer_presence"

    /** Sent with every request, so Discord can see which app is asking. */
    const val USER_AGENT = "TuneTable (https://github.com/darkvoidz/TuneTable)"

    private const val AUTHORIZE_URL = "https://discord.com/oauth2/authorize"
    private const val TOKEN_URL = "https://discord.com/api/v10/oauth2/token"
    private const val REVOKE_URL = "https://discord.com/api/v10/oauth2/token/revoke"

    /** A key and what renews it. [expiresInS] is Discord's own figure, a week as a rule. */
    data class Tokens(val access: String, val refresh: String?, val expiresInS: Long)

    /** Discord answered with an error status; [rejected] when it no longer accepts the key. */
    class HttpError(val code: Int) : Exception("HTTP $code") {
        val rejected: Boolean get() = code == 400 || code == 401
    }

    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true }

    /** A PKCE verifier or a state value: unreserved characters only, as RFC 7636 asks. */
    fun randomString(length: Int): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        return buildString(length) { repeat(length) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }

    /** RFC 7636's S256: the verifier's SHA-256, base64url without padding. */
    fun challengeOf(verifier: String): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
        )

    /** Discord's Authorize page for TuneTable, sending the user back to [redirectUri]. */
    fun authorizeUrl(redirectUri: String, state: String, verifier: String): String =
        AUTHORIZE_URL + "?" + form(
            "client_id" to DiscordApplication.ID,
            "response_type" to "code",
            "redirect_uri" to redirectUri,
            "scope" to SCOPES,
            "state" to state,
            "code_challenge" to challengeOf(verifier),
            "code_challenge_method" to "S256",
            "prompt" to "consent",
        )

    /** Swaps the code Discord sent back for keys. Blocking; call off the main thread. */
    fun exchange(code: String, verifier: String, redirectUri: String): Tokens = tokens(
        post(
            TOKEN_URL,
            "client_id" to DiscordApplication.ID,
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to redirectUri,
            "code_verifier" to verifier,
        ),
    )

    /** A new key for [refreshToken]. Discord sends a new refresh token too; the old one stops working. */
    fun refresh(refreshToken: String): Tokens = tokens(
        post(
            TOKEN_URL,
            "client_id" to DiscordApplication.ID,
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
        ),
    )

    /** Tells Discord to drop a key. [hint] is "access_token" or "refresh_token". */
    fun revoke(token: String, hint: String) {
        post(
            REVOKE_URL,
            "client_id" to DiscordApplication.ID,
            "token" to token,
            "token_type_hint" to hint,
        )
    }

    private fun tokens(body: JsonObject): Tokens {
        fun field(name: String) = body[name]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }
        val access = field("access_token") ?: error("Discord sent no access token")
        val expires = body["expires_in"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0 } ?: 604_800L
        return Tokens(access, field("refresh_token"), expires)
    }

    private fun form(vararg fields: Pair<String, String>): String =
        fields.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }

    private fun post(url: String, vararg fields: Pair<String, String>): JsonObject {
        val body = form(*fields).toByteArray()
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
            return if (text.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(text).jsonObject
        } finally {
            connection.disconnect()
        }
    }
}
