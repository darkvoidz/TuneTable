package com.darkvoidz.tunetable.auth

import android.webkit.CookieManager
import android.webkit.WebStorage

/**
 * Clears what the pre-2.0 Discord login left in the app's WebView: Discord's
 * cookies and local storage, the login token among them. That login read the
 * account's own token out of the page; it's gone, replaced by Discord's
 * Authorize screen (see DiscordOAuth), and so is anything it kept.
 */
fun clearDiscordWebSession() {
    val cookies = runCatching { CookieManager.getInstance() }.getOrNull()
    if (cookies != null) {
        DISCORD_SESSION_ORIGINS.forEach { origin ->
            val names = cookies.getCookie(origin)?.split(";")
                ?.map { it.substringBefore("=").trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            for (name in names) {
                val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
                cookies.setCookie(origin, expired)
                cookies.setCookie(origin, "$expired; Domain=.discord.com")
                cookies.setCookie(origin, "$expired; Domain=.discordapp.com")
            }
        }
        runCatching { cookies.flush() }
    }
    runCatching {
        val storage = WebStorage.getInstance()
        DISCORD_SESSION_ORIGINS.forEach { storage.deleteOrigin(it) }
    }
}

private val DISCORD_SESSION_ORIGINS = listOf(
    "https://discord.com",
    "https://discordapp.com",
)
