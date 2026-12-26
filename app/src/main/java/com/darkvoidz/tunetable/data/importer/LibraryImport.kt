package com.darkvoidz.tunetable.data.importer

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.model.LikeStatus
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.stats.ListeningStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/**
 * Brings another app's library in: Import's "Open a backup".
 *
 * Two steps, with the person choosing in between. [open] reads the file and
 * changes nothing; [apply] brings in what they ticked. Nothing already here is
 * removed or changed: playlists are added beside the ones there, likes are
 * added, and plays are added to Replay once each, however often the same
 * backup is imported.
 */
object LibraryImport {

    /** What to bring in. */
    data class Choices(
        val playlists: Boolean = true,
        val likes: Boolean = true,
        val plays: Boolean = true,
        val saved: Boolean = false,
    )

    /** What came in, for the result screen. */
    data class Outcome(
        val playlists: Int,
        val likes: Int,
        val plays: Int,
        val saved: Int,
        val missing: List<ForeignSong>,
        /** Playlists that went to this device though the person is signed in, because YouTube refused them. */
        val keptLocally: Int,
        /** Playlists left out because the same one, name and songs, was imported before and is still here. */
        val alreadyHere: Int = 0,
    )

    enum class Step { PLAYLISTS, LIKES, PLAYS, SAVED }

    /**
     * Reads the backup at [uri].
     *
     * @throws UnsupportedBackupException when it is not one this app can read.
     */
    suspend fun open(context: Context, uri: Uri): ForeignLibrary = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "import-${System.nanoTime()}")
        try {
            val staged = context.contentResolver.openInputStream(uri)?.use { BackupArchive.stage(it, staging) }
                ?: error("Couldn't open that file")
            when (staged) {
                is BackupArchive.Staged.JsonBackup -> staged.library.also { library ->
                    // A TuneTable or BitChord backup's Replay, kept whole, day by
                    // day, so [apply] can add it exactly rather than as plays.
                    fullReplay = context.contentResolver.openInputStream(uri)
                        ?.use { com.darkvoidz.tunetable.data.stats.Backup.listeningIn(it) }
                        ?.let { library to it }
                }
                is BackupArchive.Staged.Databases -> staged.files.firstNotNullOfOrNull { file ->
                    runCatching { AndroidSqlDatabase(file).use { ForeignBackupReader.read(it) } }.getOrNull()
                } ?: throw UnsupportedBackupException()
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * Brings in what [choices] asks for.
     *
     * [createPlaylist] makes one playlist (on the account when signed in, else
     * on this device) and says whether it was kept locally; it is the
     * view model's, so the Library shows the new playlists straight away.
     */
    /** The last opened backup's Replay months, whole: see [open]. */
    @Volatile
    private var fullReplay: Pair<ForeignLibrary, List<com.darkvoidz.tunetable.data.stats.StoredBucket>>? = null

    suspend fun apply(
        library: ForeignLibrary,
        choices: Choices,
        signedIn: Boolean,
        likedTitle: String,
        createPlaylist: suspend (title: String, songs: List<Song>) -> Pair<String?, Boolean>,
        onProgress: (Step, done: Int, total: Int) -> Unit,
        /** Where earlier imports are remembered, so the same playlist isn't made twice. */
        memory: File? = null,
        /** Whether a playlist with this name is still in the library. */
        titleExists: (String) -> Boolean = { false },
    ): Outcome {
        var playlists = 0
        var keptLocally = 0
        var alreadyHere = 0
        val made = memory?.let(::readMade).orEmpty().toMutableSet()
        // The same name and the same songs, imported before and not deleted since.
        fun isDuplicate(title: String, songs: List<Song>): Boolean =
            fingerprint(title, songs) in made && titleExists(title)
        fun remember(title: String, songs: List<Song>) {
            made += fingerprint(title, songs)
            memory?.let { writeMade(it, made) }
        }
        if (choices.playlists) {
            val lists = library.usablePlaylists
            lists.forEachIndexed { index, list ->
                onProgress(Step.PLAYLISTS, index, lists.size)
                val songs = list.songIds.mapNotNull { library.song(it)?.takeIf(ForeignSong::playable)?.toSong() }
                    .distinctBy { it.videoId }
                if (songs.isEmpty()) return@forEachIndexed
                if (isDuplicate(list.name.trim(), songs)) {
                    alreadyHere++
                    return@forEachIndexed
                }
                val (id, local) = createPlaylist(list.name.trim(), songs)
                if (id != null) {
                    remember(list.name.trim(), songs)
                    playlists++
                    if (local && signedIn) keptLocally++
                }
            }
        }

        var likes = 0
        if (choices.likes) {
            val liked = library.likedSongs.map { it.toSong() }
            if (liked.isNotEmpty()) {
                // Liked on the account, and gathered in a playlist named for
                // the app, so the likes from there can still be told apart.
                if (signedIn) {
                    val done = AtomicInteger()
                    val gate = Semaphore(3)
                    coroutineScope {
                        liked.map { song ->
                            async(Dispatchers.IO) {
                                gate.withPermit {
                                    val ok = YtMusicRepository.rate(song.videoId, LikeStatus.LIKE).isSuccess
                                    onProgress(Step.LIKES, done.incrementAndGet(), liked.size)
                                    ok
                                }
                            }
                        }.awaitAll()
                    }.count { it }.let { likes = it }
                }
                if (isDuplicate(likedTitle, liked)) {
                    alreadyHere++
                } else {
                    val (id, local) = createPlaylist(likedTitle, liked)
                    if (!signedIn && id != null) likes = liked.size
                    if (id != null) {
                        remember(likedTitle, liked)
                        playlists++
                        if (local && signedIn) keptLocally++
                    }
                }
            }
        }

        var plays = 0
        if (choices.plays) {
            onProgress(Step.PLAYS, 0, 1)
            val months = fullReplay?.takeIf { it.first === library }?.second
            plays = if (months != null) {
                // TuneTable and BitChord: their months added day by day, with
                // minutes, hours and days exact. A day this phone already has
                // keeps its own listening, so nothing is counted twice.
                ListeningStats.mergeAll(months).addedPlays +
                    ListeningStats.importPlays(importedPlays(library.copy(replayMonths = emptyList())))
            } else {
                ListeningStats.importPlays(importedPlays(library))
            }
        }

        var saved = 0
        if (choices.saved && signedIn) {
            val albums = library.savedAlbums
            val artists = library.followedArtists
            val total = albums.size + artists.size
            albums.forEachIndexed { i, album ->
                onProgress(Step.SAVED, i, total)
                val state = YtMusicRepository.releaseLibraryState(album.id).getOrNull() ?: return@forEachIndexed
                if (state.saved || YtMusicRepository.setSaved(state.playlistId, true).isSuccess) saved++
            }
            artists.forEachIndexed { i, artist ->
                onProgress(Step.SAVED, albums.size + i, total)
                if (YtMusicRepository.setSubscribed(artist.id, true).isSuccess) saved++
            }
        }

        return Outcome(
            playlists = playlists,
            likes = likes,
            plays = plays,
            saved = saved,
            missing = library.missing(choices.playlists, choices.likes),
            keptLocally = keptLocally,
            alreadyHere = alreadyHere,
        )
    }

    /** The backup's listening as plays for Replay, each with a key that never changes. */
    internal fun importedPlays(library: ForeignLibrary): List<ListeningStats.ImportedPlay> {
        val out = mutableListOf<ListeningStats.ImportedPlay>()
        val songs = HashMap<String, Song>()
        library.usablePlays.forEach { play ->
            val song = songs.getOrPut(play.songId) { library.song(play.songId)!!.toSong() }
            val ms = when {
                play.playTimeKnown && play.playTimeMs > 0 -> play.playTimeMs
                else -> (library.song(play.songId)?.durationSeconds?.times(1000L) ?: TYPICAL_PLAY_MS)
            }
            // Under half a minute is a skip, here as on this device.
            if (play.playTimeKnown && ms < MIN_PLAY_MS) return@forEach
            out += ListeningStats.ImportedPlay(song, play.playedAt, ms, key("${play.songId}:${play.playedAt}"))
        }
        // TuneTable and BitChord keep months, not plays: each counted play is
        // placed at the track's last listen that month, with the month's time
        // shared out between them.
        library.replayMonths.forEach { month ->
            val ym = runCatching { YearMonth.parse(month.month) }.getOrNull() ?: return@forEach
            month.tracks.forEach { track ->
                val count = track.plays.coerceIn(0, MAX_PLAYS_PER_TRACK)
                if (count == 0) return@forEach
                val at = track.last.takeIf {
                    it > 0 && YearMonth.from(java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) == ym
                } ?: LocalDateTime.of(ym.year, ym.month, 15, 12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val song = Song(
                    videoId = track.id,
                    title = track.title,
                    artist = track.artist,
                    thumbnailUrl = track.art,
                    artistId = track.artistId,
                    albumId = track.albumId,
                    albumName = track.album,
                )
                val each = (track.ms / count).coerceAtLeast(0)
                repeat(count) { i ->
                    out += ListeningStats.ImportedPlay(song, at, each, key("${month.month}:${track.id}:$i"))
                }
            }
        }
        return out
    }

    /** A playlist's name and songs, in any order, as one number. */
    private fun fingerprint(title: String, songs: List<Song>): Long =
        key(title.trim().lowercase() + "\n" + songs.map { it.videoId }.sorted().joinToString(","))

    private fun readMade(file: File): Set<Long> = runCatching {
        file.readLines().mapNotNull { it.trim().toLongOrNull() }.toSet()
    }.getOrDefault(emptySet())

    private fun writeMade(file: File, made: Set<Long>) {
        runCatching { file.parentFile?.mkdirs(); file.writeText(made.joinToString("\n")) }
    }

    /** FNV-1a, 64-bit: the same play always has the same key. */
    private fun key(text: String): Long {
        var hash = -0x340d631b7bdddcdbL
        text.encodeToByteArray().forEach { byte ->
            hash = (hash xor (byte.toLong() and 0xff)) * 0x100000001b3L
        }
        return hash
    }

    private const val TYPICAL_PLAY_MS = 180_000L
    private const val MIN_PLAY_MS = 30_000L
    private const val MAX_PLAYS_PER_TRACK = 500
}

/** A staged backup database, through Android's own SQLite. */
private class AndroidSqlDatabase(file: File) : SqlDatabase, AutoCloseable {
    // Opened writable: it is a throwaway copy, and a database saved mid-write
    // needs its -wal file folded in, which a read-only open cannot do.
    private val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)

    override fun tables(): Map<String, Set<String>> {
        val names = rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'") { it.text("name") }
        return names.associate { name ->
            name.lowercase() to rows("PRAGMA table_info(\"${name.replace("\"", "\"\"")}\")") { it.text("name")?.lowercase() }.toSet()
        }
    }

    override fun <T : Any> rows(sql: String, args: List<String>, map: (SqlRow) -> T?): List<T> =
        db.rawQuery(sql, args.toTypedArray()).use { cursor ->
            val columns = cursor.columnNames.withIndex().associate { (i, name) -> name.lowercase() to i }
            val row = object : SqlRow {
                override fun text(column: String): String? =
                    columns[column.lowercase()]?.takeUnless(cursor::isNull)?.let(cursor::getString)

                override fun long(column: String): Long? =
                    columns[column.lowercase()]?.takeUnless(cursor::isNull)?.let(cursor::getLong)
            }
            buildList { while (cursor.moveToNext()) map(row)?.let(::add) }
        }

    override fun close() = db.close()
}
