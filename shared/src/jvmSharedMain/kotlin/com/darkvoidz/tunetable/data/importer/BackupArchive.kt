package com.darkvoidz.tunetable.data.importer

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

/**
 * Turns a picked file into something a reader can open: a SQLite database on
 * disk, or the text of a BitChord-family JSON backup.
 *
 * The apps hand out three shapes. ViMusic and Kreate save the database file
 * itself; Metrolist, InnerTune, OuterTune, SimpMusic and Prism zip it up with
 * their settings; BitChord and TuneTable write one JSON file. Which one it is
 * comes from the first bytes, not the file name, because a file from Drive or
 * a chat app has often lost its extension on the way.
 */
object BackupArchive {

    sealed interface Staged {
        /** SQLite files found in the backup, written under the staging folder. */
        data class Databases(val files: List<File>) : Staged

        /** A JSON backup, already read. */
        data class JsonBackup(val library: ForeignLibrary) : Staged
    }

    private val SQLITE_HEADER = "SQLite format 3\u0000".encodeToByteArray()
    private const val MAX_ENTRIES = 4096
    private const val MAX_DATABASE_BYTES = 512L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 1024L * 1024 * 1024
    private const val MAX_JSON_BYTES = 64 * 1024 * 1024

    /**
     * Reads [input] into [directory], which should be empty and is the
     * caller's to delete afterwards.
     *
     * @throws UnsupportedBackupException when it is none of the three shapes.
     */
    fun stage(input: InputStream, directory: File): Staged {
        directory.mkdirs()
        val buffered = BufferedInputStream(input, 64 * 1024)
        buffered.mark(64)
        val header = buffered.readUpTo(SQLITE_HEADER.size)
        buffered.reset()
        if (header.contentEquals(SQLITE_HEADER)) {
            val target = File(directory, "source.db")
            target.outputStream().buffered().use { buffered.copyLimited(it, MAX_DATABASE_BYTES) }
            return Staged.Databases(listOf(target))
        }
        val first = header.firstOrNull { !it.toInt().toChar().isWhitespace() }?.toInt()?.toChar()
        if (first == '{') {
            val bytes = buffered.readUpTo(MAX_JSON_BYTES + 1)
            if (bytes.size > MAX_JSON_BYTES) throw UnsupportedBackupException()
            return Staged.JsonBackup(readJson(bytes.decodeToString()))
        }
        if (header.size < 2 || header[0] != 'P'.code.toByte() || header[1] != 'K'.code.toByte()) {
            throw UnsupportedBackupException()
        }
        val databases = mutableListOf<File>()
        var total = 0L
        var entries = 0
        ZipInputStream(buffered).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                check(++entries <= MAX_ENTRIES) { "Backup holds too many files" }
                // The name alone, never its folders: an entry called
                // "../../x" must not write outside the staging folder.
                val name = entry.name.substringAfterLast('/').substringAfterLast('\\')
                val sidecar = name.endsWith("-wal") || name.endsWith("-shm")
                val target = File(directory, name)
                val skip = entry.isDirectory || name.isBlank() || name.startsWith(".") || target.exists() ||
                    "exoplayer" in name.lowercase()
                if (skip) {
                    total += zip.copyLimited(Discard, MAX_DATABASE_BYTES)
                } else {
                    total += target.outputStream().buffered().use { zip.copyLimited(it, MAX_DATABASE_BYTES) }
                    val isDatabase = !sidecar &&
                        target.inputStream().use { it.readUpTo(SQLITE_HEADER.size) }.contentEquals(SQLITE_HEADER)
                    when {
                        isDatabase -> databases += target
                        // A database's -wal file sits beside it and is read with it.
                        !sidecar -> target.delete()
                    }
                }
                check(total <= MAX_TOTAL_BYTES) { "Backup is too large" }
            }
        }
        if (databases.isEmpty()) throw UnsupportedBackupException()
        return Staged.Databases(databases)
    }

    // ── BitChord, TuneTable and their relatives ────────────────────────────

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Serializable
    private data class JsonFile(
        val app: String = "",
        val version: Int = 0,
        val listening: List<Month> = emptyList(),
        val favorites: List<SavedTrack> = emptyList(),
        val playlists: List<SavedPlaylist> = emptyList(),
        /** Some forks keep their playlists as a JSON string inside the JSON. */
        val localPlaylists: String? = null,
    )

    @Serializable
    private data class Month(val month: String = "", val tracks: List<Track> = emptyList())

    @Serializable
    private data class Track(
        val id: String = "",
        val title: String = "",
        val artist: String = "",
        val artistId: String? = null,
        val album: String? = null,
        val albumId: String? = null,
        val art: String? = null,
        val ms: Long = 0,
        val plays: Int = -1,
        val last: Long = 0,
    )

    @Serializable
    private data class SavedPlaylist(val id: String = "", val title: String = "", val songs: List<SavedTrack> = emptyList())

    @Serializable
    private data class SavedTrack(
        val videoId: String = "",
        val title: String = "",
        val artist: String = "",
        val artistId: String? = null,
        val albumName: String? = null,
        val albumId: String? = null,
        val thumbnailUrl: String? = null,
        val durationText: String? = null,
        val isVideo: Boolean = false,
    )

    /** The app tags BitChord and the apps built on it write. */
    private val BITCHORD_TAGS = setOf("bitchord", "bitchard", "chordplay", "laya", "rechord", "zenith", "auden")

    internal fun readJson(text: String): ForeignLibrary {
        val file = try {
            json.decodeFromString(JsonFile.serializer(), text)
        } catch (_: SerializationException) {
            throw UnsupportedBackupException()
        } catch (_: IllegalArgumentException) {
            throw UnsupportedBackupException()
        }
        val source = when (file.app) {
            "tunetable" -> BackupSource.TUNETABLE
            in BITCHORD_TAGS -> BackupSource.BITCHORD
            else -> throw UnsupportedBackupException()
        }
        val songs = linkedMapOf<String, ForeignSong>()
        fun merge(track: SavedTrack, liked: Boolean = false): String? {
            val id = track.videoId.takeIf(::isYouTubeVideoId) ?: return null
            val before = songs[id]
            songs[id] = (before ?: ForeignSong(id = id, title = track.title)).let { song ->
                song.copy(
                    title = song.title.ifBlank { track.title },
                    artists = song.artists.ifEmpty {
                        listOfNotNull(
                            track.artist.takeIf(String::isNotBlank)?.let {
                                com.darkvoidz.tunetable.data.model.ArtistRef(it, track.artistId?.takeIf { a -> a.startsWith("UC") })
                            },
                        )
                    },
                    albumId = song.albumId ?: track.albumId,
                    albumName = song.albumName ?: track.albumName,
                    thumbnailUrl = song.thumbnailUrl ?: track.thumbnailUrl,
                    durationSeconds = song.durationSeconds ?: track.durationText?.let(ForeignBackupReader::parseDuration),
                    isVideo = song.isVideo || track.isVideo,
                    liked = song.liked || liked,
                )
            }
            return id
        }
        file.favorites.forEach { merge(it, liked = true) }
        val saved = file.playlists + (
            file.localPlaylists?.let {
                runCatching { json.decodeFromString<List<SavedPlaylist>>(it) }.getOrNull()
            }.orEmpty()
            )
        val playlists = saved.map { list ->
            ForeignPlaylist(name = list.title, browseId = null, songIds = list.songs.mapNotNull { merge(it) })
        }
        val months = file.listening.mapNotNull { month ->
            if (!Regex("""\d{4}-\d{2}""").matches(month.month)) return@mapNotNull null
            ReplayMonth(
                month = month.month,
                tracks = month.tracks.filter { isYouTubeVideoId(it.id) && it.ms >= 0 }.map {
                    ReplayTrack(
                        id = it.id,
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                        albumId = it.albumId,
                        artistId = it.artistId,
                        art = it.art,
                        ms = it.ms,
                        // BitChord kept time but not a count: one play for a month it was heard in.
                        plays = if (it.plays >= 0) it.plays else if (it.ms > 0) 1 else 0,
                        last = it.last,
                    )
                },
            )
        }
        return ForeignLibrary(
            source = source,
            songs = songs.values.toList(),
            playlists = playlists,
            plays = emptyList(),
            replayMonths = months,
        )
    }

    // ── Streams ────────────────────────────────────────────────────────────

    private object Discard : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    private fun InputStream.readUpTo(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(minOf(max, 64 * 1024).coerceAtLeast(1))
        var left = max
        while (left > 0) {
            val n = read(buffer, 0, minOf(buffer.size, left))
            if (n < 0) break
            out.write(buffer, 0, n)
            left -= n
        }
        return out.toByteArray()
    }

    private fun InputStream.copyLimited(output: OutputStream, max: Long): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = read(buffer)
            if (n < 0) return total
            total += n
            check(total <= max) { "A file in the backup is too large" }
            output.write(buffer, 0, n)
        }
    }
}
