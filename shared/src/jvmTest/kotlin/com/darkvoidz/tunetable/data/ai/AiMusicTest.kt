package com.darkvoidz.tunetable.data.ai

import com.darkvoidz.tunetable.data.model.ArtistRef
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.AfterTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.BeforeTest
import kotlin.test.Test
import java.nio.file.Files

class AiMusicTest {

    private val aiId = "UCaaaaaaaaaaaaaaaaaaaaaa"
    private val realId = "UCbbbbbbbbbbbbbbbbbbbbbb"

    private val ids = "! comment\n$aiId\nnot an id\n"
    private val handles = "! AiSList\n@ChillBeatsDaily\n@ab\n"

    private fun song(id: String, artist: String, artistId: String?) =
        Song(videoId = id, title = "t", artist = artist, thumbnailUrl = null, artistId = artistId)

    @BeforeTest
    fun setUp() {
        val dir = Files.createTempDirectory("ai").toFile()
        AiMusic.init(dir)
        val f = AiMusic::class.java.getDeclaredField("listed").apply { isAccessible = true }
        f.set(AiMusic, AiMusic.parse(ids, handles))
        AiMusic.enabled.value = true
        AiMusic.useList.value = true
        AiMusic.useYouTubeLabel.value = true
        AiMusic.hideInOwnMusic.value = false
        AiMusic.keptArtists.value = emptySet()
        AiMusic.markedArtists.value = emptySet()
    }

    @AfterTest
    fun tearDown() {
        AiMusic.enabled.value = false
    }

    @Test
    fun listedChannel_isAi_byIdOrHandle() {
        assertEquals(AiMusic.Reason.LIST, AiMusic.reason(song("aaaaaaaaaaa", "Anyone", aiId)))
        assertEquals(AiMusic.Reason.LIST, AiMusic.reason(song("aaaaaaaaaab", "Chill Beats Daily", null)))
        assertNull(AiMusic.reason(song("aaaaaaaaaac", "Kupla", realId)))
    }

    @Test
    fun shortNames_neverMatchHandles() {
        assertNull(AiMusic.handleKey("AB"))
        assertNull(AiMusic.reason(song("aaaaaaaaaad", "ab", null)))
    }

    @Test
    fun off_judgesNothing() {
        AiMusic.enabled.value = false
        assertNull(AiMusic.reason(song("aaaaaaaaaaa", "x", aiId)))
    }

    @Test
    fun keptArtist_winsOverList_andMarkedArtistIsAi() {
        val ai = song("aaaaaaaaaaa", "Anyone", aiId)
        AiMusic.keptArtists.value = AiMusic.artistKeys(ai).toSet()
        assertNull(AiMusic.reason(ai))
        val real = song("aaaaaaaaaac", "Kupla", realId)
        AiMusic.markedArtists.value = AiMusic.artistKeys(real).toSet()
        assertEquals(AiMusic.Reason.YOU, AiMusic.reason(real))
    }

    @Test
    fun shelves_loseAiCards_andEmptyShelves() {
        val shelves = listOf(
            HomeShelf("a", listOf(
                ShelfItem("ai", "", null, "aaaaaaaaaaa", null, artists = listOf(ArtistRef("x", aiId))),
                ShelfItem("ok", "", null, "aaaaaaaaaac", null, artists = listOf(ArtistRef("Kupla", realId))),
            )),
            HomeShelf("b", listOf(ShelfItem("artist", "", null, null, aiId))),
        )
        val out = AiMusic.pickedShelves(shelves)
        assertEquals(1, out.size)
        assertEquals(listOf("ok"), out[0].items.map { it.title })
    }

    @Test
    fun ownMusic_keepsAiUnlessAsked() {
        val songs = listOf(song("aaaaaaaaaaa", "x", aiId), song("aaaaaaaaaac", "Kupla", realId))
        assertEquals(2, AiMusic.own(songs).size)
        assertEquals(1, AiMusic.picked(songs).size)
        AiMusic.hideInOwnMusic.value = true
        assertEquals(1, AiMusic.own(songs).size)
    }

    @Test
    fun youTubeLabel_isReadOffTheBadge() {
        val labelled = Json.parseToJsonElement(
            """{"currentVideoEndpoint":{"watchEndpoint":{"videoId":"v1"}},
               "playerOverlays":{"playerOverlayRenderer":{"subtitleBadges":[{"musicInlineBadgeRenderer":
               {"onTap":{"elementsCommand":{"x":[{"urlEndpoint":{"url":"https://support.google.com/youtube/answer/15447836?hl=en"}}]}}}}]}}}""",
        ).jsonObject
        assertEquals(true, AiMusic.aiLabel(labelled, "v1"))
        assertNull(AiMusic.aiLabel(labelled, "v2"))
        val plain = Json.parseToJsonElement(
            """{"currentVideoEndpoint":{"watchEndpoint":{"videoId":"v1"}},"playerOverlays":{"playerOverlayRenderer":{}}}""",
        ).jsonObject
        assertEquals(false, AiMusic.aiLabel(plain, "v1"))
    }

    @Test
    fun parse_countsAndDedupes() {
        val table = AiMusic.parse(ids + aiId + "\n", handles)
        assertEquals(3, table.size) // id, @chillbeatsdaily, @ab
        assertTrue(table.toList().zipWithNext().all { (a, b) -> a < b })
        assertEquals(2, AiMusic.countEntries(handles))
        assertFalse(table.isEmpty())
    }
}
