package com.darkvoidz.tunetable.desktop

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * The playlist or album a YouTube Music or YouTube link points at, as the browse id its page is
 * fetched by, or null for anything else (a song, an artist, another site). A link pasted without
 * its https:// is read as if it had one. The desktop twin of the phone's `MusicLink` reading.
 */
internal fun youTubeReleaseId(input: String): String? {
    val raw = input.trim().takeIf { it.isNotEmpty() } ?: return null
    val uri = runCatching { URI(if ("://" in raw) raw else "https://$raw") }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
    if (host != "youtube.com" && host != "music.youtube.com" && host != "youtu.be") return null
    val query = uri.rawQuery.orEmpty().split('&').mapNotNull { pair ->
        val at = pair.indexOf('=')
        if (at <= 0) null else pair.substring(0, at) to URLDecoder.decode(pair.substring(at + 1), StandardCharsets.UTF_8)
    }.toMap()
    val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
    val list = query["list"]?.trim().orEmpty()
    fun playlist() = list.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("VL")) it else "VL$it" }
    val browseId = when (segments.firstOrNull()) {
        // A watch link opened from a playlist is the song that was tapped, not the list.
        "watch" -> if (query["v"].isNullOrBlank()) playlist() else null
        "playlist" -> playlist()
        "browse" -> segments.getOrNull(1)
        else -> if (host == "youtu.be") null else playlist()
    }
    return browseId?.takeIf { it.startsWith("VL") || it.startsWith("MPREb") }
}
