package com.darkvoidz.tunetable.data.importer

import com.darkvoidz.tunetable.data.Http
import com.darkvoidz.tunetable.data.spotify.SpotifyImportTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Request

/**
 * A playlist or album on Apple Music, Deezer or Tidal, read from its public
 * link: a title and the songs' names, which the Spotify importer's matcher then
 * finds on YouTube Music.
 *
 * No sign-in to any of them. Each is read the way its own web player or embed
 * reads it, which is how Metrolist reads them too (GPL-3.0, see
 * ForeignBackupReader for credit), and each can change without notice: a
 * failure here says which service did not answer, so the person knows to try
 * a playlist file instead.
 */
object PlaylistLinks {

    data class LinkedPlaylist(
        val title: String,
        val tracks: List<SpotifyImportTrack>,
        val service: String,
        /** True when the service only showed the first part of a longer playlist. */
        val partial: Boolean = false,
    )

    private const val UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    private const val MAX_TRACKS = 5000
    private const val MAX_BYTES = 8L * 1024 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** The service a link belongs to, if it is one of these. */
    fun serviceOf(link: String): String? {
        val host = runCatching { java.net.URI(link.trim()).host?.lowercase() }.getOrNull() ?: return null
        return when {
            host == "music.apple.com" || host == "itunes.apple.com" -> APPLE
            host == "deezer.com" || host.endsWith(".deezer.com") || host == "deezer.page.link" || host == "link.deezer.com" -> DEEZER
            host == "tidal.com" || host.endsWith(".tidal.com") -> TIDAL
            else -> null
        }
    }

    suspend fun fetch(link: String): LinkedPlaylist = withContext(Dispatchers.IO) {
        when (serviceOf(link)) {
            APPLE -> apple(link.trim())
            DEEZER -> deezer(link.trim())
            TIDAL -> tidal(link.trim())
            else -> throw IllegalArgumentException("Not an Apple Music, Deezer or Tidal link")
        }
    }

    // ── Deezer: a public API ───────────────────────────────────────────────

    private fun deezer(input: String): LinkedPlaylist {
        var link = input
        if ("page.link" in link || "link.deezer.com" in link) {
            // A share link: followed to the page it stands for.
            link = Http.client.newCall(get(link)).execute().use { it.request.url.toString() }
        }
        val match = Regex("""deezer\.com(?:/[a-z]{2})?/(playlist|album)/(\d+)""", RegexOption.IGNORE_CASE).find(link)
            ?: throw IllegalArgumentException("That Deezer link isn't a playlist or album")
        val (kind, id) = match.destructured
        val root = getJson("https://api.deezer.com/${kind.lowercase()}/$id")
        (root["error"] as? JsonObject)?.let { error(it.str("message") ?: "Deezer couldn't find it") }
        val title = root.str("title") ?: "Deezer"
        val albumArtist = (root["artist"] as? JsonObject)?.str("name").orEmpty()
        val tracks = mutableListOf<SpotifyImportTrack>()
        fun add(page: JsonObject) {
            (page["data"] as? JsonArray)?.forEach { item ->
                val obj = item as? JsonObject ?: return@forEach
                val name = obj.str("title")?.trim() ?: return@forEach
                val artist = (obj["artist"] as? JsonObject)?.str("name")?.trim() ?: albumArtist
                tracks += SpotifyImportTrack(
                    title = name,
                    artist = artist,
                    album = (obj["album"] as? JsonObject)?.str("title") ?: title.takeIf { kind.equals("album", true) },
                    durationSec = obj.str("duration")?.toIntOrNull()?.takeIf { it > 0 },
                )
            }
        }
        val first = root["tracks"] as? JsonObject
        first?.let(::add)
        var next = first?.str("next")
        while (next != null && tracks.size < MAX_TRACKS) {
            if (!next.startsWith("https://api.deezer.com/")) break
            val page = getJson(next)
            add(page)
            next = page.str("next")
        }
        if (tracks.isEmpty()) error("Deezer showed no songs. Is the playlist public?")
        return LinkedPlaylist(title, tracks, DEEZER)
    }

    // ── Apple Music: its catalogue API, with the web player's own token ────

    private val tokenLock = Mutex()
    private var appleToken: String? = null
    private var appleTokenUntil = 0L

    private suspend fun appleToken(): String = tokenLock.withLock {
        val now = System.currentTimeMillis() / 1000
        appleToken?.takeIf { appleTokenUntil - now > 300 }?.let { return it }
        val page = getText("https://music.apple.com/us/browse")
        val script = Regex("""/assets/index[^"'\s]*\.js""").find(page)?.value
            ?: error("Apple Music didn't answer as expected")
        val js = getText("https://music.apple.com$script")
        val token = Regex("""eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""").find(js)?.value
            ?: error("Apple Music didn't answer as expected")
        // The token says when it runs out; an hour is assumed if it can't be read.
        val exp = runCatching {
            val body = token.split('.')[1]
            val text = String(java.util.Base64.getUrlDecoder().decode(body))
            json.parseToJsonElement(text).jsonObject.str("exp")?.toLong()
        }.getOrNull() ?: (now + 3600)
        appleToken = token
        appleTokenUntil = exp
        token
    }

    private suspend fun apple(link: String): LinkedPlaylist {
        val playlist = Regex("""music\.apple\.com/([a-z]{2})/playlist/(?:[^/]+/)?(pl\.[A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE).find(link)
        val album = Regex("""music\.apple\.com/([a-z]{2})/album/(?:[^/]+/)?(\d+)""", RegexOption.IGNORE_CASE).find(link)
        val (storefront, kind, id) = when {
            playlist != null -> Triple(playlist.groupValues[1].lowercase(), "playlists", playlist.groupValues[2])
            album != null -> Triple(album.groupValues[1].lowercase(), "albums", album.groupValues[2])
            else -> throw IllegalArgumentException("That Apple Music link isn't a playlist or album")
        }
        val token = appleToken()
        fun call(path: String): JsonObject = getJson(
            if (path.startsWith("/")) "https://api.music.apple.com$path" else path,
            "Authorization" to "Bearer $token",
            "Origin" to "https://music.apple.com",
        )
        val meta = (call("/v1/catalog/$storefront/$kind/$id")["data"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: error("Apple Music couldn't find it")
        val title = (meta["attributes"] as? JsonObject)?.str("name") ?: "Apple Music"
        val tracks = mutableListOf<SpotifyImportTrack>()
        var next: String? = "/v1/catalog/$storefront/$kind/$id/tracks?limit=100"
        while (next != null && tracks.size < MAX_TRACKS) {
            if (!next.startsWith("/v1/")) break
            val page = call(next)
            (page["data"] as? JsonArray)?.forEach { item ->
                val attrs = (item as? JsonObject)?.get("attributes") as? JsonObject ?: return@forEach
                val name = attrs.str("name")?.trim() ?: return@forEach
                tracks += SpotifyImportTrack(
                    title = name,
                    artist = attrs.str("artistName")?.trim().orEmpty(),
                    album = attrs.str("albumName"),
                    durationSec = attrs.str("durationInMillis")?.toLongOrNull()?.div(1000)?.toInt()?.takeIf { it > 0 },
                )
            }
            next = page.str("next")
        }
        if (tracks.isEmpty()) error("Apple Music showed no songs")
        return LinkedPlaylist(title, tracks, APPLE)
    }

    // ── Tidal: its embed player, which shows the first 50 songs ────────────

    private const val TIDAL_EMBED_LIMIT = 50

    private fun tidal(link: String): LinkedPlaylist {
        val playlist = Regex("""tidal\.com/(?:browse/)?playlist/([a-f0-9-]{36})""", RegexOption.IGNORE_CASE).find(link)
        val album = Regex("""tidal\.com/(?:browse/)?album/(\d+)""", RegexOption.IGNORE_CASE).find(link)
        val url = when {
            playlist != null -> "https://embed.tidal.com/playlists/${playlist.groupValues[1]}"
            album != null -> "https://embed.tidal.com/albums/${album.groupValues[1]}"
            else -> throw IllegalArgumentException("That Tidal link isn't a playlist or album")
        }
        val html = getText(url)
        val metadata = tidalMetadata(html) ?: error("Tidal showed no songs. Is the playlist public?")
        // The list's order, from the page; the metadata object holds the names.
        val ids = Regex("""<list-item\b[^>]*product-id="(\d+)"""").findAll(html).map { it.groupValues[1] }.toList()
            .ifEmpty { metadata.keys.toList() }
        val tracks = ids.distinct().mapNotNull { id ->
            val item = metadata[id] as? JsonObject ?: return@mapNotNull null
            val name = item.str("title")?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            SpotifyImportTrack(name, item.str("artist")?.trim().orEmpty(), album = item.str("album"))
        }
        if (tracks.isEmpty()) error("Tidal showed no songs. Is the playlist public?")
        val title = Regex("""<h1\b[^>]*title="(?:Album|Playlist): ([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: Regex("""<meta\s+property="og:title"\s+content="([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: "Tidal"
        return LinkedPlaylist(
            title = htmlText(title),
            tracks = tracks,
            service = TIDAL,
            partial = playlist != null && tracks.size >= TIDAL_EMBED_LIMIT,
        )
    }

    /** The JSON the embed assigns to `window.tidalMediaSessionMetadata`, read as JSON and never run. */
    internal fun tidalMetadata(html: String): JsonObject? {
        val assignment = Regex("""tidalMediaSessionMetadata\s*=\s*""").find(html) ?: return null
        val start = assignment.range.last + 1
        if (html.getOrNull(start) != '{') return null
        var depth = 0
        var quoted = false
        var escaped = false
        for (i in start until html.length) {
            val c = html[i]
            if (quoted) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> quoted = false
                }
            } else {
                when (c) {
                    '"' -> quoted = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return runCatching { json.parseToJsonElement(html.substring(start, i + 1)).jsonObject }.getOrNull()
                        }
                    }
                }
            }
        }
        return null
    }

    private fun htmlText(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">")

    // ── HTTP ───────────────────────────────────────────────────────────────

    private fun get(url: String, vararg headers: Pair<String, String>): Request =
        Request.Builder().url(url).header("User-Agent", UA).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()

    private fun getText(url: String, vararg headers: Pair<String, String>): String =
        Http.client.newCall(get(url, *headers)).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body
            if (body.contentLength() > MAX_BYTES) error("Too large")
            body.string()
        }

    private fun getJson(url: String, vararg headers: Pair<String, String>): JsonObject =
        json.parseToJsonElement(getText(url, *headers)).jsonObject

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    const val APPLE = "Apple Music"
    const val DEEZER = "Deezer"
    const val TIDAL = "Tidal"
}
