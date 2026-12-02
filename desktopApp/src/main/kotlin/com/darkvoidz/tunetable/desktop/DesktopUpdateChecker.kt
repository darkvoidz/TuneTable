package com.darkvoidz.tunetable.desktop

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Looks at the repo's desktop releases on GitHub once per launch and says whether the newest is
 * newer than the running build. The installer is not run from here: the dialog opens the asset
 * in the browser, so the user installs it the way they installed the first one.
 *
 * The repo also holds the phone app's releases (`vX.Y.Z`), so only tags starting `desktop-v`
 * count; betas are published as pre-releases and count too.
 */
internal object DesktopUpdateChecker {

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        /** The installer for this platform, or null when the release has none. */
        val downloadUrl: String?,
        val notes: String?,
    )

    private const val RELEASES_URL =
        "https://api.github.com/repos/darkvoidz/TuneTable/releases?per_page=30"

    private const val TAG_PREFIX = "desktop-v"

    val currentVersion: String = System.getProperty("tunetable.version") ?: "2.0-beta"

    private val json = Json { ignoreUnknownKeys = true }

    private val http = HttpClient(CIO) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
        }
    }

    suspend fun check(): UpdateInfo? = runCatching {
        val response = http.get(RELEASES_URL) {
            header("Accept", "application/vnd.github+json")
        }
        if (!response.status.isSuccess()) return@runCatching null
        val release = json.parseToJsonElement(response.bodyAsText()).jsonArray
            .mapNotNull { it as? JsonObject }
            .filter { it["draft"]?.jsonPrimitive?.contentOrNull != "true" }
            .filter { it["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty().startsWith(TAG_PREFIX) }
            .maxWithOrNull { a, b ->
                val va = a["tag_name"]!!.jsonPrimitive.content.removePrefix(TAG_PREFIX)
                val vb = b["tag_name"]!!.jsonPrimitive.content.removePrefix(TAG_PREFIX)
                when {
                    isNewer(va, vb) -> 1
                    isNewer(vb, va) -> -1
                    else -> 0
                }
            } ?: return@runCatching null
        val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
        val url = release["html_url"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
        val latest = tag.removePrefix(TAG_PREFIX)
        if (!isNewer(latest, currentVersion)) return@runCatching null
        UpdateInfo(
            version = latest,
            releaseUrl = url,
            downloadUrl = installerUrl(release),
            notes = release["body"]?.jsonPrimitive?.contentOrNull,
        )
    }.getOrNull()

    /**
     * The release names its files `TuneTable-<version>-windows-x64-setup.exe` and
     * `TuneTable-<version>-linux-x86_64.AppImage` (see .github/workflows/desktop-windows.yml); match on the
     * platform part so a version change does not matter.
     */
    private fun installerUrl(release: JsonObject): String? {
        val suffixes = when {
            DesktopPlatform.isWindows -> listOf("-windows-x64-setup.exe")
            DesktopPlatform.isLinux -> listOf(".AppImage", "-linux-amd64.deb")
            else -> return null
        }
        val assets = release["assets"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
        for (suffix in suffixes) {
            val hit = assets.firstOrNull { asset ->
                asset["name"]?.jsonPrimitive?.contentOrNull?.endsWith(suffix, ignoreCase = true) == true &&
                    asset["state"]?.jsonPrimitive?.contentOrNull == "uploaded"
            }
            hit?.get("browser_download_url")?.jsonPrimitive?.contentOrNull?.let { return it }
        }
        return null
    }

    private class Parsed(val parts: List<Int>, val preRelease: Boolean, val preNumber: Int)

    private fun parse(raw: String): Parsed {
        val dash = raw.indexOf('-')
        val base = if (dash >= 0) raw.substring(0, dash) else raw
        val pre = if (dash >= 0) raw.substring(dash + 1) else ""
        val preNumber = pre.takeLastWhile(Char::isDigit).toIntOrNull() ?: 0
        return Parsed(base.split('.').map { it.toIntOrNull() ?: 0 }, dash >= 0, preNumber)
    }

    /**
     * Numeric comparison, with a `-betaN` build counted as older than the plain release it leads
     * up to, and `-beta2` newer than `-beta1`.
     */
    internal fun isNewer(latest: String, current: String): Boolean {
        val l = parse(latest)
        val c = parse(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        if (l.preRelease && c.preRelease) return l.preNumber > c.preNumber
        return c.preRelease && !l.preRelease
    }
}
