package com.darkvoidz.tunetable.data.importer

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A real SQLite file through JDBC, standing in for Android's driver. */
private class JdbcDatabase(file: File) : SqlDatabase, AutoCloseable {
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")

    override fun tables(): Map<String, Set<String>> {
        val names = rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'") { it.text("name") }
        return names.associate { name ->
            name.lowercase() to rows("PRAGMA table_info(\"$name\")") { it.text("name")?.lowercase() }.toSet()
        }
    }

    override fun <T : Any> rows(sql: String, args: List<String>, map: (SqlRow) -> T?): List<T> =
        connection.prepareStatement(sql).use { statement ->
            args.forEachIndexed { i, arg -> statement.setString(i + 1, arg) }
            statement.executeQuery().use { result ->
                val meta = result.metaData
                val columns = (1..meta.columnCount).associateBy { meta.getColumnLabel(it).lowercase() }
                val row = object : SqlRow {
                    override fun text(column: String): String? =
                        columns[column.lowercase()]?.let { result.getString(it) }

                    override fun long(column: String): Long? =
                        columns[column.lowercase()]?.let { i -> result.getLong(i).takeUnless { result.wasNull() } }
                }
                buildList { while (result.next()) map(row)?.let(::add) }
            }
        }

    override fun close() = connection.close()
}

class ForeignBackupReaderTest {
    private lateinit var dir: File

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("import-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun database(name: String, vararg statements: String): File {
        val file = File(dir, name)
        DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { c ->
            c.createStatement().use { s -> statements.forEach { s.execute(it) } }
        }
        return file
    }

    private fun read(file: File): ForeignLibrary? = JdbcDatabase(file).use { ForeignBackupReader.read(it) }

    private val metrolist = arrayOf(
        "CREATE TABLE song (id TEXT PRIMARY KEY, title TEXT, duration INTEGER, thumbnailUrl TEXT, albumId TEXT, albumName TEXT, liked INTEGER, likedDate INTEGER, isLocal INTEGER)",
        "CREATE TABLE artist (id TEXT PRIMARY KEY, name TEXT, thumbnailUrl TEXT, bookmarkedAt INTEGER)",
        "CREATE TABLE song_artist_map (songId TEXT, artistId TEXT, position INTEGER)",
        "CREATE TABLE album (id TEXT PRIMARY KEY, title TEXT, thumbnailUrl TEXT, bookmarkedAt INTEGER)",
        "CREATE TABLE playlist (id TEXT PRIMARY KEY, name TEXT, browseId TEXT, isLocal INTEGER)",
        "CREATE TABLE playlist_song_map (id INTEGER PRIMARY KEY, playlistId TEXT, songId TEXT, position INTEGER)",
        "CREATE TABLE event (id INTEGER PRIMARY KEY, songId TEXT, timestamp INTEGER, playTime INTEGER)",
        "INSERT INTO song VALUES ('dQw4w9WgXcQ', 'Never Gonna', 213, 'https://x/1.jpg', 'MPREb_abc', 'Whenever', 1, 1700000000000, 0)",
        "INSERT INTO song VALUES ('aaaaaaaaaaa', 'Second', 180, NULL, NULL, NULL, 0, NULL, 0)",
        "INSERT INTO song VALUES ('local-file-1', 'Voice note', 30, NULL, NULL, NULL, 1, 1600000000000, 1)",
        "INSERT INTO artist VALUES ('UCabc', 'Rick', NULL, 1700000000000)",
        "INSERT INTO artist VALUES ('UCdef', 'Guest', NULL, NULL)",
        "INSERT INTO song_artist_map VALUES ('dQw4w9WgXcQ', 'UCabc', 0)",
        "INSERT INTO song_artist_map VALUES ('dQw4w9WgXcQ', 'UCdef', 1)",
        "INSERT INTO album VALUES ('MPREb_abc', 'Whenever', NULL, 1700000000000)",
        "INSERT INTO playlist VALUES ('p1', 'Drive', NULL, 1)",
        "INSERT INTO playlist VALUES ('p2', 'Empty', 'VLPLxyz', 0)",
        "INSERT INTO playlist_song_map VALUES (1, 'p1', 'aaaaaaaaaaa', 1)",
        "INSERT INTO playlist_song_map VALUES (2, 'p1', 'dQw4w9WgXcQ', 0)",
        "INSERT INTO playlist_song_map VALUES (3, 'p1', 'local-file-1', 2)",
        "INSERT INTO event VALUES (1, 'dQw4w9WgXcQ', 1700000100000, 200000)",
        "INSERT INTO event VALUES (2, 'local-file-1', 1700000200000, 30000)",
    )

    @Test
    fun readsMetrolist() {
        val library = assertNotNull(read(database("song.db", *metrolist)))
        assertEquals(BackupSource.INNERTUNE, library.source)
        val song = assertNotNull(library.song("dQw4w9WgXcQ"))
        assertEquals(listOf("Rick", "Guest"), song.artists.map { it.name })
        assertEquals("UCabc", song.artists.first().browseId)
        assertTrue(song.liked)
        assertEquals(listOf("dQw4w9WgXcQ"), library.likedSongs.map { it.id }, "a local file is no like here")
        val drive = library.usablePlaylists.single()
        assertEquals("Drive", drive.name)
        assertEquals(listOf("dQw4w9WgXcQ", "aaaaaaaaaaa", "local-file-1"), drive.songIds, "in playlist order")
        assertNull(drive.browseId, "a local playlist has no YouTube id")
        assertEquals(1, library.usablePlays.size)
        assertEquals(listOf("local-file-1"), library.missing(playlists = true, likes = true).map { it.id })
        assertEquals(listOf("UCabc"), library.followedArtists.map { it.id })
        assertEquals(listOf("MPREb_abc"), library.savedAlbums.map { it.id })
    }

    @Test
    fun readsViMusic() {
        val file = database(
            "vimusic.db",
            "CREATE TABLE Song (id TEXT PRIMARY KEY, title TEXT, artistsText TEXT, durationText TEXT, thumbnailUrl TEXT, likedAt INTEGER, totalPlayTimeMs INTEGER)",
            "CREATE TABLE Playlist (id INTEGER PRIMARY KEY, name TEXT, browseId TEXT)",
            "CREATE TABLE SongPlaylistMap (songId TEXT, playlistId INTEGER, position INTEGER)",
            "CREATE TABLE Event (id INTEGER PRIMARY KEY, songId TEXT, timestamp INTEGER, playTime INTEGER)",
            "INSERT INTO Song VALUES ('bbbbbbbbbbb', 'Tum Hi Ho', 'Arijit Singh', '4:22', NULL, 1690000000000, 0)",
            "INSERT INTO Song VALUES ('ccccccccccc', 'Disliked', 'X', '3:00', NULL, -1, 0)",
            "INSERT INTO Playlist VALUES (1, 'Old Bollywood', NULL)",
            "INSERT INTO SongPlaylistMap VALUES ('ccccccccccc', 1, 1)",
            "INSERT INTO SongPlaylistMap VALUES ('bbbbbbbbbbb', 1, 0)",
            "INSERT INTO Event VALUES (1, 'bbbbbbbbbbb', 1690000100000, 120000)",
        )
        val library = assertNotNull(read(file))
        assertEquals(BackupSource.VIMUSIC, library.source)
        assertEquals(listOf("bbbbbbbbbbb"), library.likedSongs.map { it.id }, "-1 is a dislike")
        assertEquals(262, library.song("bbbbbbbbbbb")?.durationSeconds)
        assertEquals("Arijit Singh", library.song("bbbbbbbbbbb")?.artist)
        assertEquals(listOf("bbbbbbbbbbb", "ccccccccccc"), library.usablePlaylists.single().songIds)
        assertEquals(1, library.playCount)
    }

    @Test
    fun readsSimpMusicWithTrackLists() {
        val file = database(
            "simp.db",
            "CREATE TABLE song (videoId TEXT PRIMARY KEY, title TEXT, artistName TEXT, artistId TEXT, liked INTEGER, favoriteAt INTEGER, durationSeconds INTEGER, videoType TEXT, thumbnails TEXT)",
            "CREATE TABLE local_playlist (id INTEGER PRIMARY KEY, title TEXT, tracks TEXT, youtubePlaylistId TEXT, thumbnail TEXT)",
            "INSERT INTO song VALUES ('ddddddddddd', 'Song', '[\"A\",\"B\"]', '[\"UCa\",null]', 1, 5, 200, 'MUSIC_VIDEO_TYPE_ATV', NULL)",
            "INSERT INTO local_playlist VALUES (1, 'Gym', '[\"ddddddddddd\"]', NULL, NULL)",
        )
        val library = assertNotNull(read(file))
        assertEquals(BackupSource.SIMPMUSIC, library.source)
        assertEquals(listOf("A", "B"), library.song("ddddddddddd")?.artists?.map { it.name })
        assertEquals("UCa", library.song("ddddddddddd")?.artists?.first()?.browseId)
        assertEquals(listOf("ddddddddddd"), library.usablePlaylists.single().songIds)
        assertEquals(1, library.likedSongs.size)
    }

    @Test
    fun anotherDatabaseIsNotABackup() {
        val file = database("other.db", "CREATE TABLE notes (id INTEGER, body TEXT)")
        assertNull(read(file))
    }

    @Test
    fun stagesAZippedDatabaseAndIgnoresPaths() {
        val db = database("song.db", *metrolist)
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("settings.preferences_pb")); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
                z.putNextEntry(ZipEntry("../../evil/song.db")); z.write(db.readBytes()); z.closeEntry()
            }
        }.toByteArray()
        val staging = File(dir, "staging")
        val staged = BackupArchive.stage(zip.inputStream(), staging)
        val files = (staged as BackupArchive.Staged.Databases).files
        assertEquals(listOf(File(staging, "song.db")), files)
        assertEquals(BackupSource.INNERTUNE, read(files.single())?.source)
    }

    @Test
    fun stagesARawDatabase() {
        val db = database("vim.db", "CREATE TABLE x (a INTEGER)")
        val staged = BackupArchive.stage(db.inputStream(), File(dir, "s2"))
        assertTrue(staged is BackupArchive.Staged.Databases)
    }

    @Test
    fun refusesOtherFiles() {
        assertFailsWith<UnsupportedBackupException> {
            BackupArchive.stage("hello, world".byteInputStream(), File(dir, "s3"))
        }
        assertFailsWith<UnsupportedBackupException> {
            BackupArchive.stage("""{"app":"someone-else","version":1}""".byteInputStream(), File(dir, "s4"))
        }
    }

    @Test
    fun readsATuneTableBackupsReplay() {
        val text = """
            {"app":"tunetable","version":1,"settings":{},
             "listening":[{"month":"2025-03","tracks":[
               {"id":"eeeeeeeeeee","title":"T","artist":"A","ms":600000,"plays":3,"last":1741000000000},
               {"id":"local:file.mp3","title":"L","ms":5}]}]}
        """.trimIndent()
        val staged = BackupArchive.stage(text.byteInputStream(), File(dir, "s5"))
        val library = (staged as BackupArchive.Staged.JsonBackup).library
        assertEquals(BackupSource.TUNETABLE, library.source)
        assertEquals(3, library.playCount)
        assertEquals(listOf("eeeeeeeeeee"), library.replayMonths.single().tracks.map { it.id })
    }

    @Test
    fun readsABitChordForksFavoritesAndPlaylists() {
        val text = """
            {"app":"bitchard","version":1,"listening":[],
             "favorites":[{"videoId":"fffffffffff","title":"Fav","artist":"Z"}],
             "playlists":[{"id":"1","title":"Mine","songs":[{"videoId":"fffffffffff"},{"videoId":"ggggggggggg","title":"G"}]}]}
        """.trimIndent()
        val library = BackupArchive.readJson(text)
        assertEquals(BackupSource.BITCHORD, library.source)
        assertEquals(listOf("fffffffffff"), library.likedSongs.map { it.id })
        assertEquals(listOf("fffffffffff", "ggggggggggg"), library.usablePlaylists.single().songIds)
        assertEquals("Fav", library.song("fffffffffff")?.title)
    }

    @Test
    fun parsesDurations() {
        assertEquals(225, ForeignBackupReader.parseDuration("3:45"))
        assertEquals(3723, ForeignBackupReader.parseDuration("1:02:03"))
        assertNull(ForeignBackupReader.parseDuration("abc"))
    }
}
