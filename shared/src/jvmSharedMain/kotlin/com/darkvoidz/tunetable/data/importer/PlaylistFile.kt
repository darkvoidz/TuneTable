package com.darkvoidz.tunetable.data.importer

import com.darkvoidz.tunetable.data.spotify.SpotifyImportTrack

/**
 * A playlist saved as a file: a CSV export (Exportify, TuneMyMusic, Soundiiz,
 * a spreadsheet), an M3U list, or plain text with one song per line.
 *
 * Read for names and, where a line has one, a YouTube link: a song with a
 * video id needs no search. Everything else goes to the same matcher a
 * Spotify link does.
 */
object PlaylistFile {

    data class Parsed(val title: String, val tracks: List<SpotifyImportTrack>)

    private const val MAX_TRACKS = 5000

    /** [fileName] gives the playlist its name and, with the text, says which kind it is. */
    fun parse(fileName: String, text: String): Parsed {
        val body = text.removePrefix("\uFEFF")
        val base = fileName.substringAfterLast('/').substringBeforeLast('.').replace('_', ' ').trim()
            .ifBlank { "Imported playlist" }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val tracks = when {
            ext == "m3u" || ext == "m3u8" || body.trimStart().startsWith("#EXTM3U") -> m3u(body)
            ext == "csv" || ext == "tsv" || looksTabular(body) -> csv(body)
            else -> plain(body)
        }
        return Parsed(base, tracks.filter { it.title.isNotBlank() || it.videoId != null }.take(MAX_TRACKS))
    }

    // ── CSV ────────────────────────────────────────────────────────────────

    private fun looksTabular(text: String): Boolean {
        val first = text.lineSequence().firstOrNull { it.isNotBlank() }?.lowercase() ?: return false
        val delimiter = delimiterOf(first)
        val cells = splitRow(first, delimiter).map { it.trim() }
        return cells.size >= 2 && cells.any { it.contains("title") || it.contains("track") || it.contains("song") || it == "name" }
    }

    private fun delimiterOf(header: String): Char = listOf(',', ';', '\t').maxBy { d -> header.count { it == d } }

    private fun csv(text: String): List<SpotifyImportTrack> {
        val rows = readRows(text)
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().lowercase() }
        fun column(vararg names: String, avoid: List<String> = emptyList()): Int? =
            names.firstNotNullOfOrNull { name ->
                header.indexOfFirst { h -> h == name }.takeIf { it >= 0 }
            } ?: names.firstNotNullOfOrNull { name ->
                header.indexOfFirst { h -> name in h && avoid.none { it in h } }.takeIf { it >= 0 }
            }
        val title = column("track name", "title", "song", "track", "song name", "name", avoid = listOf("artist", "album", "playlist", "uri", "id"))
        val artist = column("artist name(s)", "artist name", "artists", "artist", avoid = listOf("uri", "id", "album artist"))
        val album = column("album name", "album", avoid = listOf("artist", "uri", "id", "date", "image"))
        val duration = column("duration (ms)", "track duration (ms)", "duration_ms", "duration", "length")
        val link = column("youtube", "url", "link", "video id", "videoid")
        if (title == null) {
            // No header after all: read the first two columns as title and artist.
            return rows.map { SpotifyImportTrack(it.getOrNull(0)?.trim().orEmpty(), it.getOrNull(1)?.trim().orEmpty()) }
        }
        return rows.drop(1).mapNotNull { row ->
            val name = row.getOrNull(title)?.trim().orEmpty()
            val id = link?.let { row.getOrNull(it) }?.let(::videoIdIn)
            if (name.isEmpty() && id == null) return@mapNotNull null
            SpotifyImportTrack(
                title = name,
                // Exportify separates several artists with commas or semicolons inside the cell.
                artist = artist?.let { row.getOrNull(it) }?.trim()?.replace(";", ", ").orEmpty(),
                videoId = id,
                album = album?.let { row.getOrNull(it) }?.trim()?.takeIf(String::isNotEmpty),
                durationSec = duration?.let { row.getOrNull(it) }?.let(::durationOf),
            )
        }
    }

    /** "213000" as milliseconds, "213" as seconds, "3:33" as minutes. */
    private fun durationOf(cell: String): Int? {
        val t = cell.trim()
        if (':' in t) return ForeignBackupReader.parseDuration(t)
        val n = t.toLongOrNull() ?: return null
        return (if (n > 36_000) n / 1000 else n).toInt().takeIf { it > 0 }
    }

    /** Rows of a CSV, with quoted cells that may hold the delimiter, quotes or line breaks. */
    private fun readRows(text: String): List<List<String>> {
        val delimiter = delimiterOf(text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty())
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == delimiter -> { row += cell.toString(); cell.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                    row += cell.toString(); cell.clear()
                    if (row.any { it.isNotBlank() }) rows += row
                    row = mutableListOf()
                }
                else -> cell.append(c)
            }
            i++
        }
        row += cell.toString()
        if (row.any { it.isNotBlank() }) rows += row
        return rows
    }

    private fun splitRow(line: String, delimiter: Char) = readRows(line).firstOrNull() ?: line.split(delimiter)

    // ── M3U ────────────────────────────────────────────────────────────────

    private fun m3u(text: String): List<SpotifyImportTrack> {
        val out = mutableListOf<SpotifyImportTrack>()
        var info: Pair<String, Int?>? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    // #EXTINF:213,Artist - Title
                    val seconds = line.substringAfter(':').substringBefore(',').trim().toIntOrNull()?.takeIf { it > 0 }
                    info = line.substringAfter(',', "").trim() to seconds
                }
                line.startsWith("#") -> Unit
                else -> {
                    val id = videoIdIn(line)
                    val label = info?.first?.takeIf(String::isNotBlank)
                        ?: line.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
                    val (artist, title) = splitArtistTitle(label)
                    out += SpotifyImportTrack(title, artist, videoId = id, durationSec = info?.second)
                    info = null
                }
            }
        }
        return out
    }

    // ── Plain text ─────────────────────────────────────────────────────────

    private fun plain(text: String): List<SpotifyImportTrack> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.map { line ->
            val id = videoIdIn(line)
            if (id != null && line.startsWith("http")) {
                SpotifyImportTrack("", "", videoId = id)
            } else {
                val cleaned = line.replace(Regex("""^\d+[.)]\s+"""), "")
                val (artist, title) = splitArtistTitle(cleaned)
                SpotifyImportTrack(title, artist, videoId = id)
            }
        }

    /** "Artist - Title" (or "–", "—"); a line with no dash is all title. */
    private fun splitArtistTitle(label: String): Pair<String, String> {
        val m = Regex("""^(.+?)\s+[-–—]\s+(.+)$""").find(label) ?: return "" to label.trim()
        return m.groupValues[1].trim() to m.groupValues[2].trim()
    }

    /** The YouTube video id in a link or a bare 11-character cell, if there is one. */
    internal fun videoIdIn(text: String): String? {
        val t = text.trim()
        Regex("""(?:v=|youtu\.be/|/shorts/|/embed/)([A-Za-z0-9_-]{11})""").find(t)?.let { return it.groupValues[1] }
        return t.takeIf { isYouTubeVideoId(it) && it.any(Char::isDigit) && it.any(Char::isLetter) }
    }
}
