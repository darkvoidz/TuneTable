/*
 * Reading other music apps' backups.
 *
 * Which tables and columns each app uses, and what they mean, is adapted from
 * Metrolist's ForeignLibraryImport (GPL-3.0, github.com/MetrolistGroup/Metrolist),
 * which reads the same backups. TuneTable is GPL-3.0 too.
 */
package com.darkvoidz.tunetable.data.importer

import com.darkvoidz.tunetable.data.model.ArtistRef
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray

/**
 * A SQLite database, opened read-only by whoever has a driver: Android's own
 * on the phone, JDBC in tests. All a reader needs of it.
 */
interface SqlDatabase {
    /** Every table, lowercased, with its lowercased column names. */
    fun tables(): Map<String, Set<String>>

    /** Runs [sql] with [args] bound in order, and maps each row; null rows are dropped. */
    fun <T : Any> rows(sql: String, args: List<String> = emptyList(), map: (SqlRow) -> T?): List<T>
}

/** One row. A missing column and a NULL both read as null. */
interface SqlRow {
    fun text(column: String): String?
    fun long(column: String): Long?
}

object ForeignBackupReader {

    /** Which app wrote [db], or null when it is no backup this app can read. */
    fun detect(db: SqlDatabase): BackupSource? = detect(db.tables())

    private fun detect(tables: Map<String, Set<String>>): BackupSource? {
        fun has(table: String, vararg columns: String) =
            tables[table.lowercase()]?.containsAll(columns.map(String::lowercase)) == true
        return when {
            has("song", "id", "title", "liked") && has("playlist", "id", "name") &&
                has("playlist_song_map", "playlistId", "songId", "position") -> BackupSource.INNERTUNE

            has("song", "id", "title", "likedAt", "totalPlayTimeMs") && has("playlist", "id", "name") &&
                has("songplaylistmap", "songId", "playlistId", "position") -> BackupSource.VIMUSIC

            has("song", "id", "name", "origin", "duration") && has("user", "id", "active_since") &&
                has("user_song", "user_id", "song_id", "liked_at") &&
                has("user_playlist", "user_id", "playlist_id", "name") &&
                has("song_playlist_map", "song_id", "playlist_id", "position") -> BackupSource.KREATE

            has("songs", "id", "title", "liked_at", "total_playtime") && has("playlists", "id", "name") &&
                has("song_playlist_map", "song_id", "playlist_id", "position") -> BackupSource.KREATE

            has("song", "videoId", "title", "liked") && has("local_playlist", "id", "title") &&
                (
                    has("pair_song_local_playlist", "playlistId", "songId", "position") ||
                        (has("local_playlist", "tracks") && has("song", "artistName"))
                    ) -> BackupSource.SIMPMUSIC

            has("songs", "id", "title", "artistName", "liked") &&
                has("play_events", "id", "songId", "timestamp", "playedMs") -> BackupSource.PRISM

            else -> null
        }
    }

    /** [db]'s library, or null when it is no backup this app can read. */
    fun read(db: SqlDatabase): ForeignLibrary? {
        val tables = db.tables()
        return when (detect(tables)) {
            BackupSource.INNERTUNE -> db.readInnerTune(tables)
            BackupSource.VIMUSIC -> db.readViMusic(Names.VIMUSIC, tables)
            BackupSource.KREATE -> if ("user_song" in tables) db.readKreate3() else db.readViMusic(Names.KREATE, tables)
            BackupSource.SIMPMUSIC -> db.readSimpMusic(tables)
            BackupSource.PRISM -> db.readPrism()
            else -> null
        }
    }

    // ── Metrolist, InnerTune, OuterTune ────────────────────────────────────

    private fun SqlDatabase.readInnerTune(tables: Map<String, Set<String>>): ForeignLibrary {
        val artists = mutableMapOf<String, MutableList<ArtistRef>>()
        if ("song_artist_map" in tables && "artist" in tables) {
            rows(
                "SELECT m.songId AS songId, a.id AS id, a.name AS name FROM song_artist_map m " +
                    "JOIN artist a ON a.id = m.artistId ORDER BY m.songId, m.position",
            ) { row ->
                val name = row.text("name") ?: return@rows null
                artists.getOrPut(row.text("songId").orEmpty()) { mutableListOf() } +=
                    ArtistRef(name, row.text("id")?.channelId())
            }
        }
        val songs = rows("SELECT * FROM song") { row ->
            val id = row.text("id") ?: return@rows null
            val liked = row.long("liked") == 1L
            ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = artists[id] ?: row.text("artistName").nameOnly(),
                albumId = row.text("albumId"),
                albumName = row.text("albumName"),
                durationSeconds = row.long("duration")?.toInt()?.takeIf { it > 0 },
                thumbnailUrl = row.text("thumbnailUrl"),
                liked = liked,
                likedAt = row.long("likedDate").takeIf { liked },
                isLocal = row.long("isLocal") == 1L,
                isVideo = row.long("isVideo") == 1L,
                isEpisode = row.long("isEpisode") == 1L,
            )
        }
        val members = mutableMapOf<String, MutableList<String>>()
        rows("SELECT playlistId, songId FROM playlist_song_map ORDER BY playlistId, position") { row ->
            members.getOrPut(row.text("playlistId").orEmpty()) { mutableListOf() } += row.text("songId").orEmpty()
        }
        val playlists = rows("SELECT * FROM playlist") { row ->
            ForeignPlaylist(
                name = row.text("name").orEmpty(),
                browseId = row.text("browseId").playlistId().takeIf { row.long("isLocal") != 1L },
                songIds = members[row.text("id")].orEmpty(),
                thumbnailUrl = row.text("thumbnailUrl").remote(),
            )
        }
        val plays = if ("event" in tables) {
            rows("SELECT * FROM event ORDER BY timestamp") { row ->
                ForeignPlay(
                    songId = row.text("songId") ?: return@rows null,
                    playedAt = row.long("timestamp") ?: 0,
                    playTimeMs = row.long("playTime") ?: 0,
                    playTimeKnown = row.long("playTimeKnown") != 0L,
                )
            }
        } else {
            emptyList()
        }
        return ForeignLibrary(
            source = BackupSource.INNERTUNE,
            songs = songs,
            playlists = playlists,
            plays = plays,
            artists = bookmarks(tables, "artist", "name", "thumbnailUrl", "bookmarkedAt"),
            albums = bookmarks(tables, "album", "title", "thumbnailUrl", "bookmarkedAt"),
        )
    }

    // ── ViMusic, and Kreate before its version 3 ───────────────────────────

    private enum class Names(
        val song: String,
        val artistsText: String,
        val duration: String,
        val thumbnail: String,
        val likedAt: String,
        val songArtistMap: String,
        val artist: String,
        val songAlbumMap: String,
        val album: String,
        val playlist: String,
        val browseId: String,
        val songPlaylistMap: String,
        val songId: String,
        val artistId: String,
        val albumId: String,
        val playlistId: String,
        val event: String,
        val eventTimestamp: String,
        val eventPlayTime: String,
        val bookmarkedAt: String,
        val source: BackupSource,
    ) {
        VIMUSIC(
            "Song", "artistsText", "durationText", "thumbnailUrl", "likedAt", "SongArtistMap", "Artist",
            "SongAlbumMap", "Album", "Playlist", "browseId", "SongPlaylistMap", "songId", "artistId",
            "albumId", "playlistId", "Event", "timestamp", "playTime", "bookmarkedAt", BackupSource.VIMUSIC,
        ),
        KREATE(
            "songs", "artists", "duration", "thumbnail_url", "liked_at", "song_artist_map", "artists",
            "song_album_map", "albums", "playlists", "browse_id", "song_playlist_map", "song_id", "artist_id",
            "album_id", "playlist_id", "playback_history", "created_at", "time_spent", "bookmarked_at",
            BackupSource.KREATE,
        ),
    }

    private fun SqlDatabase.readViMusic(n: Names, tables: Map<String, Set<String>>): ForeignLibrary {
        val artists = mutableMapOf<String, MutableList<ArtistRef>>()
        if (n.songArtistMap.lowercase() in tables && n.artist.lowercase() in tables) {
            rows(
                "SELECT m.${n.songId} AS songId, a.id AS id, a.name AS name FROM ${n.songArtistMap} m " +
                    "JOIN ${n.artist} a ON a.id = m.${n.artistId} ORDER BY m.rowid",
            ) { row ->
                val name = row.text("name")?.takeIf(String::isNotBlank) ?: return@rows null
                artists.getOrPut(row.text("songId").orEmpty()) { mutableListOf() } +=
                    ArtistRef(name, row.text("id")?.channelId())
            }
        }
        val albums = mutableMapOf<String, Pair<String, String?>>()
        if (n.songAlbumMap.lowercase() in tables && n.album.lowercase() in tables) {
            rows(
                "SELECT m.${n.songId} AS songId, a.id AS id, a.title AS title FROM ${n.songAlbumMap} m " +
                    "JOIN ${n.album} a ON a.id = m.${n.albumId}",
            ) { row -> albums[row.text("songId").orEmpty()] = row.text("id").orEmpty() to row.text("title") }
        }
        val songs = rows("SELECT * FROM ${n.song}") { row ->
            val id = row.text("id") ?: return@rows null
            // RiMusic and Kreate keep -1 for a dislike; only a positive time is a like.
            val likedAt = row.long(n.likedAt)?.takeIf { it > 0 }
            ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = artists[id] ?: row.text(n.artistsText).nameOnly(),
                albumId = albums[id]?.first,
                albumName = albums[id]?.second ?: row.text("album")?.takeIf(String::isNotBlank),
                durationSeconds = row.text(n.duration)?.let(::parseDuration),
                thumbnailUrl = row.text(n.thumbnail),
                liked = likedAt != null,
                likedAt = likedAt,
                isLocal = row.long("is_local") == 1L,
                isEpisode = !row.text("podcastBrowseId").isNullOrBlank(),
            )
        }
        val members = mutableMapOf<Long, MutableList<String>>()
        rows(
            "SELECT ${n.playlistId} AS playlistId, ${n.songId} AS songId FROM ${n.songPlaylistMap} " +
                "ORDER BY ${n.playlistId}, position",
        ) { row ->
            members.getOrPut(row.long("playlistId") ?: 0) { mutableListOf() } += row.text("songId").orEmpty()
        }
        val playlists = rows("SELECT * FROM ${n.playlist}") { row ->
            ForeignPlaylist(
                name = row.text("name").orEmpty(),
                browseId = row.text(n.browseId).playlistId(),
                songIds = members[row.long("id")].orEmpty(),
                thumbnailUrl = row.text("thumbnail").remote(),
            )
        }
        val plays = if (n.event.lowercase() in tables) {
            rows(
                "SELECT ${n.songId} AS songId, ${n.eventTimestamp} AS ts, ${n.eventPlayTime} AS playTime " +
                    "FROM ${n.event} ORDER BY ts",
            ) { row ->
                ForeignPlay(
                    songId = row.text("songId") ?: return@rows null,
                    playedAt = row.long("ts") ?: 0,
                    playTimeMs = row.long("playTime") ?: 0,
                )
            }
        } else {
            emptyList()
        }
        return ForeignLibrary(
            source = n.source,
            songs = songs,
            playlists = playlists,
            plays = plays,
            artists = bookmarks(tables, n.artist, "name", n.thumbnail, n.bookmarkedAt),
            albums = bookmarks(tables, n.album, "title", n.thumbnail, n.bookmarkedAt),
        )
    }

    // ── Kreate 3, with profiles ────────────────────────────────────────────

    private fun SqlDatabase.readKreate3(): ForeignLibrary {
        // Every profile shares the catalogue; the library is the most recently used profile's.
        val user = rows("SELECT id FROM user ORDER BY active_since DESC, id LIMIT 1") { it.text("id") }
            .firstOrNull() ?: throw UnsupportedBackupException()
        val args = listOf(user)
        val artists = mutableMapOf<String, MutableList<ArtistRef>>()
        rows(
            "SELECT m.song_id AS song_id, a.id AS id, COALESCE(u.name, a.name) AS name " +
                "FROM song_artist_map m JOIN artist a ON a.id = m.artist_id " +
                "LEFT JOIN user_artist u ON u.artist_id = a.id AND u.user_id = ? " +
                "WHERE a.origin = 'YOUTUBE' ORDER BY m.rowid",
            args,
        ) { row ->
            val name = row.text("name")?.takeIf(String::isNotBlank) ?: return@rows null
            artists.getOrPut(row.text("song_id").orEmpty()) { mutableListOf() } +=
                ArtistRef(name, row.text("id")?.channelId())
        }
        val songs = rows(
            "SELECT s.id AS id, COALESCE(u.name, s.name) AS title, u.artists AS artists, u.liked_at AS liked_at, " +
                "s.duration AS duration, s.album_id AS album_id, a.name AS album, " +
                "COALESCE(u.thumbnail, s.thumbnail, a.thumbnail) AS artwork " +
                "FROM song s LEFT JOIN user_song u ON u.song_id = s.id AND u.user_id = ? " +
                "LEFT JOIN album a ON a.id = s.album_id WHERE s.origin = 'YOUTUBE'",
            args,
        ) { row ->
            val id = row.text("id") ?: return@rows null
            val likedAt = row.long("liked_at")?.takeIf { it > 0 }
            ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = jsonStrings(row.text("artists")).filterNotNull().map { ArtistRef(it) }
                    .ifEmpty { artists[id].orEmpty() },
                albumId = row.text("album_id"),
                albumName = row.text("album"),
                durationSeconds = row.long("duration")?.toInt()?.takeIf { it > 0 },
                thumbnailUrl = row.text("artwork").remote(),
                liked = likedAt != null,
                likedAt = likedAt,
            )
        }
        val members = mutableMapOf<Long, MutableList<String>>()
        rows(
            "SELECT m.playlist_id AS playlist_id, m.song_id AS song_id FROM song_playlist_map m " +
                "JOIN user_playlist p ON p.playlist_id = m.playlist_id WHERE p.user_id = ? " +
                "ORDER BY m.playlist_id, m.position",
            args,
        ) { row ->
            members.getOrPut(row.long("playlist_id") ?: 0) { mutableListOf() } += row.text("song_id").orEmpty()
        }
        val playlists = rows(
            "SELECT * FROM user_playlist WHERE user_id = ? AND origin IN ('LOCAL', 'YOUTUBE')",
            args,
        ) { row ->
            ForeignPlaylist(
                name = row.text("name").orEmpty(),
                browseId = row.text("remote_id").playlistId().takeIf { row.text("origin") == "YOUTUBE" },
                songIds = members[row.long("playlist_id")].orEmpty(),
                thumbnailUrl = row.text("thumbnail").remote(),
            )
        }
        val plays = rows("SELECT * FROM playback_history WHERE user_id = ? ORDER BY created_at", args) { row ->
            ForeignPlay(
                songId = row.text("song_id") ?: return@rows null,
                playedAt = row.long("created_at") ?: 0,
                playTimeMs = (row.long("time_spent") ?: 0) * 1000,
            )
        }

        fun saved(table: String, date: String) = rows(
            "SELECT a.id AS id, COALESCE(u.name, a.name) AS name, COALESCE(u.thumbnail, a.thumbnail) AS artwork " +
                "FROM user_$table u JOIN $table a ON a.id = u.${table}_id " +
                "WHERE u.user_id = ? AND a.origin = 'YOUTUBE' AND u.$date > 0",
            args,
        ) { row -> ForeignBookmark(row.text("id") ?: return@rows null, row.text("name").orEmpty(), row.text("artwork").remote()) }

        return ForeignLibrary(
            source = BackupSource.KREATE,
            songs = songs,
            playlists = playlists,
            plays = plays,
            artists = runCatching { saved("artist", "follow_since") }.getOrDefault(emptyList()),
            albums = runCatching { saved("album", "bookmarked_at") }.getOrDefault(emptyList()),
        )
    }

    // ── SimpMusic ──────────────────────────────────────────────────────────

    private fun SqlDatabase.readSimpMusic(tables: Map<String, Set<String>>): ForeignLibrary {
        val songs = rows("SELECT * FROM song") { row ->
            val id = row.text("videoId") ?: return@rows null
            val ids = jsonStrings(row.text("artistId"))
            val names = jsonStrings(row.text("artistName"))
            val liked = row.long("liked") == 1L
            val type = row.text("videoType").orEmpty()
            ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = names.mapIndexedNotNull { i, name ->
                    name?.takeIf(String::isNotBlank)?.let { ArtistRef(it, ids.getOrNull(i)?.channelId()) }
                },
                albumId = row.text("albumId"),
                albumName = row.text("albumName"),
                durationSeconds = row.long("durationSeconds")?.toInt()?.takeIf { it > 0 }
                    ?: row.text("duration")?.let(::parseDuration),
                thumbnailUrl = row.text("thumbnails"),
                liked = liked,
                likedAt = row.long("favoriteAt").takeIf { liked },
                isVideo = "OMV" in type || "UGC" in type,
                isEpisode = "PODCAST" in type,
            )
        }
        val members = mutableMapOf<Long, MutableList<String>>()
        val hasMap = "pair_song_local_playlist" in tables
        if (hasMap) {
            rows("SELECT playlistId, songId FROM pair_song_local_playlist ORDER BY playlistId, position") { row ->
                members.getOrPut(row.long("playlistId") ?: 0) { mutableListOf() } += row.text("songId").orEmpty()
            }
        }
        val local = rows("SELECT * FROM local_playlist") { row ->
            ForeignPlaylist(
                name = row.text("title").orEmpty(),
                browseId = row.text("youtubePlaylistId").playlistId(),
                songIds = if (hasMap) {
                    members[row.long("id")].orEmpty()
                } else {
                    jsonStrings(row.text("tracks")).filterNotNull()
                },
                thumbnailUrl = row.text("thumbnail").remote(),
            )
        }
        val saved = if (tables["playlist"]?.contains("liked") == true) {
            rows("SELECT * FROM playlist WHERE liked = 1") { row ->
                ForeignPlaylist(
                    name = row.text("title").orEmpty(),
                    browseId = row.text("id").playlistId(),
                    songIds = jsonStrings(row.text("tracks")).filterNotNull(),
                    thumbnailUrl = row.text("thumbnails").remote(),
                )
            }
        } else {
            emptyList()
        }
        val plays = if ("playback_event" in tables) {
            rows("SELECT videoId, timestamp, listenedSecond FROM playback_event ORDER BY timestamp") { row ->
                ForeignPlay(
                    songId = row.text("videoId") ?: return@rows null,
                    playedAt = row.long("timestamp") ?: 0,
                    playTimeMs = (row.long("listenedSecond") ?: 0) * 1000,
                )
            }
        } else {
            emptyList()
        }
        val artists = if (tables["artist"]?.contains("followed") == true) {
            rows("SELECT * FROM artist WHERE followed = 1") { row ->
                ForeignBookmark(row.text("channelId") ?: return@rows null, row.text("name").orEmpty(), row.text("thumbnails"))
            }
        } else {
            emptyList()
        }
        val albums = if (tables["album"]?.contains("liked") == true) {
            rows("SELECT * FROM album WHERE liked = 1") { row ->
                ForeignBookmark(row.text("browseId") ?: return@rows null, row.text("title").orEmpty(), row.text("thumbnails"))
            }
        } else {
            emptyList()
        }
        return ForeignLibrary(BackupSource.SIMPMUSIC, songs, local + saved, plays, artists, albums)
    }

    // ── Prism ──────────────────────────────────────────────────────────────

    private fun SqlDatabase.readPrism(): ForeignLibrary {
        val plays = rows("SELECT songId, timestamp, playedMs FROM play_events ORDER BY timestamp") { row ->
            ForeignPlay(row.text("songId") ?: return@rows null, row.long("timestamp") ?: 0, row.long("playedMs") ?: 0)
        }
        val songs = rows("SELECT * FROM songs") { row ->
            val id = row.text("id") ?: return@rows null
            val liked = row.long("liked") == 1L
            ForeignSong(
                id = id,
                title = row.text("title").orEmpty(),
                artists = row.text("artistsJson")?.let { runCatching { prismArtists(it) }.getOrNull() }
                    ?: row.text("artistName").orEmpty()
                        .takeUnless { it == "Unknown artist" }.orEmpty()
                        .split(", ")
                        .filter(String::isNotBlank)
                        .mapIndexed { i, name -> ArtistRef(name, row.text("artistId")?.channelId().takeIf { i == 0 }) },
                albumId = row.text("albumId"),
                albumName = row.text("albumTitle"),
                durationSeconds = row.long("durationSec")?.toInt()?.takeIf { it > 0 },
                thumbnailUrl = row.text("thumbnail"),
                liked = liked,
                likedAt = row.long("likedAt")?.takeIf { liked && it > 0 },
                isLocal = id.startsWith("local:"),
                isVideo = row.long("isVideo") == 1L,
            )
        }
        return ForeignLibrary(BackupSource.PRISM, songs, emptyList(), plays)
    }

    private fun prismArtists(json: String): List<ArtistRef> =
        Json.parseToJsonElement(json).jsonArray.mapNotNull { element ->
            val artist = element as? JsonObject ?: return@mapNotNull null
            val name = (artist["name"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            ArtistRef(name, (artist["id"] as? JsonPrimitive)?.contentOrNull?.channelId())
        }

    // ── Shared ─────────────────────────────────────────────────────────────

    private fun SqlDatabase.bookmarks(
        tables: Map<String, Set<String>>,
        table: String,
        nameColumn: String,
        thumbnailColumn: String,
        bookmarkColumn: String,
    ): List<ForeignBookmark> {
        if (tables[table.lowercase()]?.contains(bookmarkColumn.lowercase()) != true) return emptyList()
        return rows("SELECT * FROM $table WHERE $bookmarkColumn IS NOT NULL") { row ->
            ForeignBookmark(row.text("id") ?: return@rows null, row.text(nameColumn).orEmpty(), row.text(thumbnailColumn).remote())
        }
    }

    /** "3:45" or "1:02:03" as seconds. */
    internal fun parseDuration(text: String): Int? {
        val parts = text.trim().split(':')
        if (parts.size !in 1..3) return null
        return parts.fold(0) { total, part -> total * 60 + (part.toIntOrNull()?.takeIf { it >= 0 } ?: return null) }
            .takeIf { it > 0 }
    }

    private fun String?.nameOnly(): List<ArtistRef> =
        this?.takeIf(String::isNotBlank)?.let { listOf(ArtistRef(it)) }.orEmpty()

    private fun String?.playlistId() = this?.removePrefix("VL")?.takeIf(String::isNotBlank)

    private fun String?.remote() = this?.takeIf { it.startsWith("https://") || it.startsWith("http://") }

    private fun String.channelId(): String? = takeIf { it.startsWith("UC") }

    private fun jsonStrings(text: String?): List<String?> =
        text?.let {
            runCatching {
                Json.parseToJsonElement(it).jsonArray.map { element -> (element as? JsonPrimitive)?.contentOrNull }
            }.getOrNull()
        }.orEmpty()
}
