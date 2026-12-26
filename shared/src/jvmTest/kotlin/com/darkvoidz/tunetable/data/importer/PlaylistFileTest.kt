package com.darkvoidz.tunetable.data.importer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PlaylistFileTest {

    @Test
    fun readsAnExportifyCsv() {
        val csv = "Track URI,Track Name,Artist Name(s),Album Name,Track Duration (ms)\n" +
            "spotify:track:1,\"Hello, World\",Adele;Someone,25,295502\n" +
            "spotify:track:2,Second,B,Alb,180000\n"
        val parsed = PlaylistFile.parse("Road trip.csv", csv)
        assertEquals("Road trip", parsed.title)
        assertEquals(2, parsed.tracks.size)
        val first = parsed.tracks.first()
        assertEquals("Hello, World", first.title)
        assertEquals("Adele, Someone", first.artist)
        assertEquals("25", first.album)
        assertEquals(295, first.durationSec)
    }

    @Test
    fun readsATuneMyMusicCsvWithSemicolons() {
        val csv = "Track name;Artist name;Album;Playlist name\nTum Hi Ho;Arijit Singh;Aashiqui 2;Old\n"
        val track = PlaylistFile.parse("x.csv", csv).tracks.single()
        assertEquals("Tum Hi Ho", track.title)
        assertEquals("Arijit Singh", track.artist)
    }

    @Test
    fun readsAnM3uWithYouTubeLinks() {
        val m3u = "#EXTM3U\n#EXTINF:213,Rick Astley - Never Gonna Give You Up\nhttps://www.youtube.com/watch?v=dQw4w9WgXcQ\n" +
            "#EXTINF:-1,Local Artist - Local Song\n/sdcard/Music/song.mp3\n"
        val tracks = PlaylistFile.parse("mine.m3u8", m3u).tracks
        assertEquals("dQw4w9WgXcQ", tracks[0].videoId)
        assertEquals("Rick Astley", tracks[0].artist)
        assertEquals(213, tracks[0].durationSec)
        assertEquals("Local Song", tracks[1].title)
        assertNull(tracks[1].videoId)
    }

    @Test
    fun readsPlainLines() {
        val text = "1. Arijit Singh - Kesariya\nhttps://youtu.be/dQw4w9WgXcQ\nJust a title\n"
        val tracks = PlaylistFile.parse("list.txt", text).tracks
        assertEquals(3, tracks.size)
        assertEquals("Kesariya", tracks[0].title)
        assertEquals("Arijit Singh", tracks[0].artist)
        assertEquals("dQw4w9WgXcQ", tracks[1].videoId)
        assertEquals("Just a title", tracks[2].title)
    }

    @Test
    fun findsVideoIds() {
        assertEquals("dQw4w9WgXcQ", PlaylistFile.videoIdIn("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=x"))
        assertNull(PlaylistFile.videoIdIn("Arijit Sing"))
    }

    @Test
    fun readsTidalEmbedMetadataWithoutRunningIt() {
        val html = """<script>window.tidalMediaSessionMetadata={"1":{"title":"A {b}","artist":"C \"D\""}};alert(1)</script>"""
        val meta = assertNotNull(PlaylistLinks.tidalMetadata(html))
        assertEquals(setOf("1"), meta.keys)
    }

    @Test
    fun knowsTheServices() {
        // Apple Music links go to AppleMusicImporter instead.
        assertNull(PlaylistLinks.serviceOf("https://music.apple.com/in/playlist/x/pl.abc"))
        assertEquals(PlaylistLinks.DEEZER, PlaylistLinks.serviceOf("https://www.deezer.com/en/playlist/123"))
        assertEquals(PlaylistLinks.TIDAL, PlaylistLinks.serviceOf("https://tidal.com/browse/playlist/abc"))
        assertNull(PlaylistLinks.serviceOf("https://evil.com/music.apple.com/playlist"))
    }
}
