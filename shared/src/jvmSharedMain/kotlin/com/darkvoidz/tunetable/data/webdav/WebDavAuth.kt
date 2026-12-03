package com.darkvoidz.tunetable.data.webdav

import java.util.Locale

/**
 * In-memory credentials for [com.darkvoidz.tunetable.data.Http]'s interceptor.
 *
 * Held outside SharedPreferences so the network layer never touches prefs:
 * [com.darkvoidz.tunetable.data.settings.AppSettings] publishes here on init and
 * on every WebDAV edit.
 *
 * The credential goes only to the saved server's exact origin — scheme, host
 * and port. Matching the host alone let a song link from an addon or module on
 * the same host name but another port, or on plain `http` when the server is
 * `https`, carry the Basic credential to whatever answers there, or across the
 * network unencrypted.
 */
object WebDavAuth {
    @Volatile var scheme: String? = null
        private set
    @Volatile var host: String? = null
        private set
    @Volatile var port: Int = -1
        private set
    @Volatile var authHeader: String? = null
        private set

    /** The saved server's origin, and [header] as WebDavConfig derives it. */
    fun update(scheme: String?, host: String?, port: Int, header: String?) {
        this.scheme = scheme?.lowercase(Locale.ROOT)
        this.host = host
        this.port = if (port > 0) port else defaultPort(this.scheme)
        authHeader = header
    }

    fun shouldAuthorize(requestScheme: String, requestHost: String, requestPort: Int): Boolean {
        val expectedScheme = scheme ?: return false
        val expectedHost = host ?: return false
        val header = authHeader ?: return false
        if (header.isBlank()) return false
        val scheme = requestScheme.lowercase(Locale.ROOT)
        val port = if (requestPort > 0) requestPort else defaultPort(scheme)
        return scheme == expectedScheme &&
            requestHost.equals(expectedHost, ignoreCase = true) &&
            port == this.port
    }

    /** [url] (an absolute http or https URL) is aimed at the saved server. */
    fun shouldAuthorizeUrl(url: String): Boolean {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        return shouldAuthorize(uri.scheme ?: return false, uri.host ?: return false, uri.port)
    }

    private fun defaultPort(scheme: String?): Int = when (scheme) {
        "https" -> 443
        "http" -> 80
        else -> -1
    }
}
