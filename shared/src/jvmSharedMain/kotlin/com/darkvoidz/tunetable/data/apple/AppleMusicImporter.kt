package com.darkvoidz.tunetable.data.apple

import com.darkvoidz.tunetable.data.Http
import com.darkvoidz.tunetable.data.spotify.SpotifyImportTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request

/** A playlist or album link from Apple Music, as the page it is read from. */
data class AppleMusicLink(
    /** Two-letter storefront the link was shared from: "us", "in", "gb"… */
    val storefront: String,
    val kind: Kind,
    /** "pl.…" (or "pl.u-…" for a person's own playlist) or an album's number. */
    val id: String,
) {
    enum class Kind(val path: String) { PLAYLIST("playlist"), ALBUM("album") }

    /** The public page, without the name slug: Apple fills that in itself. */
    val pageUrl: String get() = "https://music.apple.com/$storefront/${kind.path}/$id"
}

/** What an Apple Music page listed: [tracks] can be fewer than [trackCount]. */
data class AppleMusicImport(
    val title: String,
    val tracks: List<SpotifyImportTrack>,
    /** The count Apple shows in the header; null when it gave none. */
    val trackCount: Int?,
) {
    /** Songs Apple counts but its page didn't list, so they can't be imported. */
    val notListed: Int get() = ((trackCount ?: 0) - tracks.size).coerceAtLeast(0)
}

/**
 * Reads a shared Apple Music playlist or album link, for matching on YouTube
 * Music the way a Spotify link is.
 *
 * Only what anyone can see without signing in is read: the public page at
 * music.apple.com, whose track list Apple embeds as JSON
 * (`<script id="serialized-server-data">`). No Apple account, token or key is
 * involved, and nothing is played from Apple. A person's own playlist works
 * once they share it (Share → Copy link, which gives a `pl.u-…` link); a
 * `music.apple.com/library/…` link is private to their account and can't be
 * read.
 */
object AppleMusicImporter {

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36"

    private val json = Json { ignoreUnknownKeys = true }

    private val STOREFRONT = Regex("""[a-z]{2}""")
    private val PLAYLIST_ID = Regex("""pl\.(u-)?[A-Za-z0-9]{6,64}""")
    private val ALBUM_ID = Regex("""\d{4,15}""")
    private val SERVER_DATA = Regex(
        """<script[^>]*id="serialized-server-data"[^>]*>(.*?)</script>""",
        RegexOption.DOT_MATCHES_ALL,
    )

    private fun isAppleMusicHost(host: String) =
        host == "music.apple.com" || host == "embed.music.apple.com" ||
            host == "geo.music.apple.com" || host == "itunes.apple.com"

    /**
     * The playlist or album an Apple Music link points at, or null for any
     * other text. A link pasted without its https:// is read as if it had one;
     * one without a storefront ("music.apple.com/playlist/…") is read as "us".
     */
    fun parse(input: String): AppleMusicLink? {
        val raw = input.trim().takeIf { it.isNotEmpty() } ?: return null
        val withScheme = if ("://" in raw) raw else "https://$raw"
        val uri = runCatching { java.net.URI(withScheme) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() !in setOf("http", "https")) return null
        if (!isAppleMusicHost(uri.host?.lowercase().orEmpty())) return null
        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        if (segments.firstOrNull() == "library") return null
        val storefront = segments.firstOrNull()?.lowercase()?.takeIf { STOREFRONT.matches(it) } ?: "us"
        val kindAt = segments.indexOfFirst { it == "playlist" || it == "album" }
        if (kindAt == -1) return null
        val kind = if (segments[kindAt] == "playlist") AppleMusicLink.Kind.PLAYLIST else AppleMusicLink.Kind.ALBUM
        // The id is the last segment; a name slug may sit between it and the kind.
        val id = segments.drop(kindAt + 1).lastOrNull() ?: return null
        val valid = when (kind) {
            AppleMusicLink.Kind.PLAYLIST -> PLAYLIST_ID.matches(id)
            AppleMusicLink.Kind.ALBUM -> ALBUM_ID.matches(id)
        }
        return if (valid) AppleMusicLink(storefront, kind, id) else null
    }

    /** The title and tracks [link]'s public page lists. Throws with a reason when it can't. */
    suspend fun fetch(link: AppleMusicLink): AppleMusicImport = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(link.pageUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en")
            .build()
        val html = Http.client.newCall(request).execute().use { response ->
            if (response.code == 404) error("Apple Music couldn't find it. Make sure the playlist is shared.")
            val body = response.body.string()
            if (!response.isSuccessful || body.isBlank()) error("HTTP ${response.code}")
            body
        }
        parsePage(html) ?: error("Couldn't read the Apple Music page.")
    }

    /** [fetch]'s reading of a page, apart so it can be tested on a saved one. */
    fun parsePage(html: String): AppleMusicImport? {
        val payload = SERVER_DATA.find(html)?.groupValues?.get(1) ?: return null
        val root = runCatching { json.parseToJsonElement(payload) }.getOrNull() ?: return null
        val sections = root.obj?.get("data")?.let { first(it) }?.obj
            ?.get("data")?.obj?.get("sections")?.let { runCatching { it.jsonArray }.getOrNull() }
            ?: return null

        var title: String? = null
        var trackCount: Int? = null
        var releaseArtist: String? = null
        val tracks = mutableListOf<SpotifyImportTrack>()
        for (section in sections) {
            val obj = section.obj ?: continue
            val items = obj["items"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: continue
            when (obj.string("itemKind")) {
                "containerDetailHeaderLockup" -> {
                    val header = items.firstOrNull()?.obj ?: continue
                    title = header.string("title")
                    trackCount = header["trackCount"]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
                    releaseArtist = firstLinkTitle(header["subtitleLinks"])
                }
                "trackLockup" -> for (item in items) {
                    val track = item.obj ?: continue
                    val name = track.string("title")?.trim().takeUnless { it.isNullOrEmpty() } ?: continue
                    val artist = track.string("artistName")?.trim()
                        ?: firstLinkTitle(track["subtitleLinks"])
                        ?: releaseArtist
                        ?: ""
                    // On a playlist each row names its album; on an album page the album is the page.
                    val album = firstLinkTitle(track["tertiaryLinks"]) ?: title
                    val ms = track["duration"]?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }
                    tracks += SpotifyImportTrack(
                        title = name,
                        artist = artist,
                        album = album?.let(::releaseName),
                        durationSec = ms?.takeIf { it > 0 }?.let { (it / 1000).toInt() },
                        isExplicit = track["showExplicitBadge"]
                            ?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() },
                    )
                }
            }
        }
        if (title == null && tracks.isEmpty()) return null
        return AppleMusicImport(
            title = title?.takeIf { it.isNotBlank() } ?: "Apple Music playlist",
            tracks = tracks,
            trackCount = trackCount,
        )
    }

    /** "Housewife - Single" as the release is called elsewhere: "Housewife". */
    internal fun releaseName(album: String): String =
        album.removeSuffix(" - Single").removeSuffix(" - EP").trim()

    private val JsonElement.obj: JsonObject? get() = this as? JsonObject

    private fun first(element: JsonElement): JsonElement? =
        runCatching { element.jsonArray.firstOrNull() }.getOrNull() ?: element.obj

    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    private fun firstLinkTitle(links: JsonElement?): String? =
        links?.let { runCatching { it.jsonArray }.getOrNull() }
            ?.firstOrNull()?.obj?.string("title")?.trim()?.takeIf { it.isNotEmpty() }
}
