package com.darkvoidz.tunetable.data.apple

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppleMusicImporterTest {

    @Test
    fun parsesPlaylistAndAlbumLinks() {
        val editorial = AppleMusicImporter.parse(
            "https://music.apple.com/us/playlist/todays-hits/pl.f4d106fed2bd41149aaacabb233eb5eb",
        )!!
        assertEquals(AppleMusicLink.Kind.PLAYLIST, editorial.kind)
        assertEquals("us", editorial.storefront)
        assertEquals("pl.f4d106fed2bd41149aaacabb233eb5eb", editorial.id)
        assertEquals("https://music.apple.com/us/playlist/pl.f4d106fed2bd41149aaacabb233eb5eb", editorial.pageUrl)

        val shared = AppleMusicImporter.parse("  music.apple.com/in/playlist/road-trip/pl.u-mJy8zXVCKl5Wzr?l=en  ")!!
        assertEquals("in", shared.storefront)
        assertEquals("pl.u-mJy8zXVCKl5Wzr", shared.id)

        val album = AppleMusicImporter.parse("https://music.apple.com/gb/album/housewife-single/6822497770?i=6822497774")!!
        assertEquals(AppleMusicLink.Kind.ALBUM, album.kind)
        assertEquals("6822497770", album.id)

        assertEquals("us", AppleMusicImporter.parse("https://music.apple.com/playlist/x/pl.u-abcdef123")!!.storefront)
    }

    @Test
    fun rejectsOtherLinks() {
        assertNull(AppleMusicImporter.parse("https://music.apple.com/library/playlist/p.abc123"))
        assertNull(AppleMusicImporter.parse("https://music.apple.com/us/artist/tate-mcrae/1446365464"))
        assertNull(AppleMusicImporter.parse("https://notapple.com/us/playlist/x/pl.u-abcdef123"))
        assertNull(AppleMusicImporter.parse("ftp://music.apple.com/us/playlist/x/pl.u-abcdef123"))
        assertNull(AppleMusicImporter.parse("https://open.spotify.com/playlist/2FXhw6mxEMq5Ba1qSXYHw8"))
        assertNull(AppleMusicImporter.parse(""))
    }

    @Test
    fun readsTracksFromThePage() {
        val page = """
            <html><body><script type="application/json" id="serialized-server-data">
            {"data":[{"intent":{},"data":{"sections":[
              {"id":"playlist-detail-header-section","itemKind":"containerDetailHeaderLockup","items":[
                {"title":"Road Trip","trackCount":3,"subtitleLinks":[{"title":"Amit"}]}]},
              {"id":"track-list","itemKind":"trackLockup","items":[
                {"title":"Housewife","artistName":"Tate McRae","duration":208810,"showExplicitBadge":true,
                 "tertiaryLinks":[{"title":"Housewife - Single"}]},
                {"title":"Kesariya","subtitleLinks":[{"title":"Arijit Singh"}],"duration":268000,
                 "tertiaryLinks":[{"title":"Brahmastra"}]}]},
              {"id":"artist - featured-artists","itemKind":"bubbleLockup","items":[{"title":"Not a song"}]}
            ]}}]}
            </script></body></html>
        """.trimIndent()
        val read = AppleMusicImporter.parsePage(page)!!
        assertEquals("Road Trip", read.title)
        assertEquals(3, read.trackCount)
        assertEquals(1, read.notListed)
        assertEquals(2, read.tracks.size)
        with(read.tracks[0]) {
            assertEquals("Housewife", title)
            assertEquals("Tate McRae", artist)
            assertEquals("Housewife", album)
            assertEquals(208, durationSec)
            assertEquals(true, isExplicit)
        }
        assertEquals("Arijit Singh", read.tracks[1].artist)
        assertEquals("Brahmastra", read.tracks[1].album)
    }

    @Test
    fun albumTracksTakeTheAlbumFromThePage() {
        val page = """
            <script type="application/json" id="serialized-server-data">
            {"data":[{"data":{"sections":[
              {"itemKind":"containerDetailHeaderLockup","items":[
                {"title":"Housewife - Single","trackCount":1,"subtitleLinks":[{"title":"Tate McRae"}]}]},
              {"itemKind":"trackLockup","items":[{"title":"Housewife","duration":208810}]}
            ]}}]}
            </script>
        """.trimIndent()
        val track = AppleMusicImporter.parsePage(page)!!.tracks.single()
        assertEquals("Tate McRae", track.artist)
        assertEquals("Housewife", track.album)
    }

    @Test
    fun aPageWithoutDataIsNotRead() {
        assertNull(AppleMusicImporter.parsePage("<html>Not found</html>"))
    }
}
