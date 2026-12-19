package com.darkvoidz.tunetable

import com.darkvoidz.tunetable.data.sources.MuzoSource
import com.darkvoidz.tunetable.data.sources.SourceConfig
import com.darkvoidz.tunetable.data.sources.SourceHealth
import com.darkvoidz.tunetable.data.sources.SourceKind
import com.darkvoidz.tunetable.data.sources.SourceRegistry
import com.darkvoidz.tunetable.data.sources.StreamRequest
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Muzo Data, asked directly with the listener's key, against a stand-in for its API. */
class MuzoSourceTest {

    private val key = "muzo_live_" + "0123456789abcdef".repeat(3)
    private val id = "R-hYM3BqTbA"

    private lateinit var server: MockWebServer
    private val seen = mutableListOf<RecordedRequest>()

    /** What `/stream` answers; each test sets its own. */
    private var streamAnswer: MockResponse = MockResponse().setResponseCode(404)
    private var usageAnswer: MockResponse = MockResponse().setBody("""{"today":{"used":2.5,"remaining":97.5}}""")

    private val search = """
        {"query":"self aware","filter":"songs","count":2,"items":[
          {"type":"song","id":"$id","videoId":"$id","title":"Self Aware",
           "artists":[{"name":"Temper City","id":"UC1"},{"name":"Guest","id":"UC2"}],
           "album":{"name":"Self Aware - Single","id":"MPREb_1"},"durationSeconds":181,
           "thumbnails":[{"url":"https://img.example/a=w60-h60-l90-rj","width":60},
                         {"url":"https://img.example/a=w120-h120-l90-rj","width":120}]},
          {"type":"video","id":"vvvvvvvvvvv","videoId":"vvvvvvvvvvv","title":"Not a song"}
        ]}
    """.trimIndent()

    private fun streams(lossless: Boolean = true, m4a: Boolean = true) = MockResponse().setBody(
        """{"id":"$id","available":{"lossless":$lossless,"m4a":$m4a},
            "losslessUrl":"https://cdn.example/flac/$id?sig=a","m4aUrl":"https://cdn.example/m4a/$id?sig=b"}""",
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(seen) { seen += request }
                val path = request.requestUrl?.encodedPath.orEmpty()
                if (path != "/api/v1/stream/add" && request.getHeader("X-API-Key") != key) {
                    return MockResponse().setResponseCode(401).setBody("""{"error":"Unauthorized"}""")
                }
                return when (path) {
                    "/api/v1/ytm/search" -> MockResponse().setBody(search)
                    "/api/v1/stream" -> streamAnswer
                    "/api/v1/stream/add" -> MockResponse().setBody("""{"queued":["$id"]}""")
                    "/api/v1/user/usage" -> usageAnswer
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun source(withKey: String = key) = MuzoSource(
        SourceConfig(kind = SourceKind.MUZO, label = "Muzo Data", apiKey = withKey),
        api = server.url("/api/v1/"),
    )

    private fun hits(path: String) = synchronized(seen) { seen.count { it.requestUrl?.encodedPath == path } }

    @Test
    fun `only a muzo_live_ key with 48 hex characters is a key`() {
        assertTrue(MuzoSource.isKey(key))
        assertTrue(MuzoSource.isKey("  $key  "))
        assertFalse(MuzoSource.isKey("muzo_live_123"))
        assertFalse(MuzoSource.isKey("https://my-addon.example.com/manifest.json"))
    }

    @Test
    fun `a pasted key is identified as a Muzo source holding it`() = runBlocking {
        val config = SourceRegistry.identify(" $key ").getOrThrow()
        assertEquals(SourceKind.MUZO, config.kind)
        assertEquals(key, config.apiKey)
        assertTrue(config.isComplete)
        assertFalse(SourceConfig(kind = SourceKind.MUZO).isComplete)
    }

    @Test
    fun `search keeps songs and maps them`() = runBlocking {
        val songs = source().search("self aware")
        assertEquals(1, songs.size)
        val song = songs.single()
        assertEquals("Self Aware", song.title)
        assertEquals("Temper City, Guest", song.artist)
        assertEquals("Self Aware - Single", song.albumName)
        assertEquals("3:01", song.durationText)
        assertEquals("https://img.example/a=w544-h544-l90-rj", song.thumbnailUrl)
        assertEquals(id, SourceRegistry.parseTrackKey(song.videoId)?.second)
        val request = seen.single()
        assertEquals("songs", request.requestUrl?.queryParameter("filter"))
    }

    @Test
    fun `a lossless request gets the FLAC, a capped one the AAC`() = runBlocking {
        streamAnswer = streams()
        val muzo = source()
        val flac = muzo.stream(id, StreamRequest.Lossless)!!
        assertEquals("https://cdn.example/flac/$id?sig=a", flac.url)
        assertEquals("flac", flac.format.codec)

        val aac = muzo.stream(id, StreamRequest.Capped(320))!!
        assertEquals("https://cdn.example/m4a/$id?sig=b", aac.url)
        assertEquals(320, aac.format.kbps)

        assertNull(muzo.stream(id, StreamRequest.Capped(128)))
        // One lookup served all three: credits are not spent again on a repeat.
        assertEquals(1, hits("/api/v1/stream"))
    }

    @Test
    fun `no FLAC falls back to the AAC and asks Muzo to add the track`() = runBlocking {
        streamAnswer = streams(lossless = false)
        val stream = source().stream(id, StreamRequest.Lossless)!!
        assertEquals("aac", stream.format.codec)
        assertEquals(1, hits("/api/v1/stream/add"))
    }

    @Test
    fun `a track Muzo doesn't have is a miss, and is queued`() = runBlocking {
        streamAnswer = MockResponse().setResponseCode(404).setBody("""{"error":"Not found"}""")
        assertNull(source().stream(id, StreamRequest.Lossless))
        assertEquals(1, hits("/api/v1/stream/add"))
    }

    @Test
    fun `health reports credits left, and a wrong key as rejected`() = runBlocking {
        val ok = source().health()
        assertTrue(ok is SourceHealth.Ok)
        assertEquals("97.5 credits left today", (ok as SourceHealth.Ok).detail)

        val wrong = source(withKey = "muzo_live_" + "f".repeat(48)).health()
        assertTrue(wrong is SourceHealth.Rejected)

        assertTrue(source(withKey = "not a key").health() is SourceHealth.Rejected)
    }

    @Test
    fun `used-up credits are an outage, not a bad key`() = runBlocking {
        usageAnswer = MockResponse().setResponseCode(429).setBody("""{"error":"Daily limit"}""")
        assertTrue(source().health() is SourceHealth.Unreachable)
    }
}
