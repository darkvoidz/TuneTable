package com.darkvoidz.tunetable.data.sources

import com.darkvoidz.tunetable.data.Http
import com.darkvoidz.tunetable.data.TrackLog
import com.darkvoidz.tunetable.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException
import java.util.Collections
import java.util.Locale

/**
 * Muzo Data (https://data.kouzu.in), asked directly with the listener's own key.
 *
 * Muzo serves FLAC, with a 320 kbps AAC fallback, for any YouTube Music video
 * id. Its own search is YouTube Music's, so the ids it hands back are the ones
 * its stream endpoint takes. The key is the only thing to configure. It lives
 * in [SourceConfig.apiKey], which is in the same encrypted store as every
 * other source's address, and goes nowhere but Muzo's API host.
 *
 * Credits are the cost to watch: Muzo's free tier gives 100 a day, a search
 * costs 0.25 and a stream lookup 1. Both answers are kept for a while here so
 * a replay, or the resolver asking twice about one track, is not charged
 * again. The audio itself is free and comes from Muzo's CDN, whose signed URLs
 * need no key.
 */
class MuzoSource(
    override val config: SourceConfig,
    /** Muzo's API root. Only tests point it elsewhere. */
    private val api: HttpUrl = API,
) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = SourceKind.MUZO
    override val displayName: String get() = config.label.ifBlank { SourceKind.MUZO.label }

    private val key: String get() = config.apiKey.trim()

    private val searches = TimedCache<List<MuzoTrack>>(SEARCH_TTL_MS)
    private val streams = TimedCache<MuzoStreams>(STREAM_TTL_MS)

    /** Durations from search rows, so a stream can carry the length its match was made on. */
    private val durations = Collections.synchronizedMap(
        object : LinkedHashMap<String, Int>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, Int>) = size > MAX_ROWS
        },
    )

    /** Asks the free usage endpoint: it costs no credits and is the one that checks the key. */
    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        if (!isKey(key)) return@withContext SourceHealth.Rejected(KEY_FORMAT)
        try {
            val usage = get(url("user/usage"))
            SourceHealth.Ok(remainingCredits(usage)?.let { "$it credits left today" })
        } catch (e: MuzoRejected) {
            SourceHealth.Rejected(e.message.orEmpty())
        } catch (e: MuzoUnavailable) {
            SourceHealth.Unreachable(e.message.orEmpty())
        } catch (e: IOException) {
            SourceHealth.Unreachable(e.message ?: "Muzo Data could not be reached")
        }
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty() || !isKey(key)) return@withContext emptyList()
        val tracks = searches.get(q.lowercase(Locale.ROOT)) {
            val answer = get(
                url("ytm/search") {
                    addQueryParameter("q", q)
                    addQueryParameter("filter", "songs")
                    addQueryParameter("limit", SEARCH_LIMIT.toString())
                },
            )
            json.decodeFromString<MuzoSearch>(answer).items
                .filter { (it.type == null || it.type == "song") && VIDEO_ID.matches(it.videoId) }
        }.getOrElse { failure ->
            TrackLog.w(TAG, "$displayName: search failed — ${failure.message}")
            return@withContext emptyList()
        }
        tracks.take(limit).map { track ->
            track.durationSeconds?.let { durations[track.videoId] = it }
            Song(
                videoId = SourceRegistry.trackKey(config.id, track.videoId),
                title = track.title,
                artist = track.artists.mapNotNull { it.name?.ifBlank { null } }.joinToString(", "),
                albumName = track.album?.name?.ifBlank { null },
                thumbnailUrl = track.artwork,
                durationText = track.durationSeconds?.let {
                    "${it / 60}:${"%02d".format(Locale.ROOT, it % 60)}"
                },
                // Muzo's catalogue is lossless where it holds a track; whether
                // it holds this one is only known once the stream is asked for.
                sourceQuality = ModuleSource.LOSSLESS,
            )
        }
    }

    /**
     * FLAC for a lossless request, the AAC file otherwise or when there is no
     * FLAC. Null, a miss rather than an error, when Muzo has neither yet: the
     * track is then queued through the free `/stream/add`, so it can play from
     * here next time.
     */
    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? =
        withContext(Dispatchers.IO) {
            if (!VIDEO_ID.matches(trackId) || !isKey(key)) return@withContext null
            val found = streams.get(trackId) {
                json.decodeFromString<MuzoStreams>(get(url("stream") { addQueryParameter("id", trackId) }))
            }.getOrElse { failure ->
                if (failure is MuzoNotFound) {
                    TrackLog.d(TAG, "$displayName: doesn't hold $trackId yet; queuing it")
                    queue(trackId)
                    return@withContext null
                }
                TrackLog.w(TAG, "$displayName: stream lookup failed for $trackId — ${failure.message}")
                return@withContext null
            }

            val flac = found.losslessUrl?.takeIf { it.isNotBlank() && found.available?.lossless != false }
            val aac = found.m4aUrl?.takeIf { it.isNotBlank() && found.available?.m4a != false }
            if (flac == null) queue(trackId)

            val aacAllowed = when (request) {
                is StreamRequest.Capped -> request.maxKbps >= AAC_KBPS
                else -> true
            }
            val duration = durations[trackId]
            when {
                flac != null && request !is StreamRequest.Capped ->
                    SourceStream(url = flac, format = StreamFormat(codec = "flac"), durationSec = duration)
                aac != null && aacAllowed ->
                    SourceStream(
                        url = aac,
                        format = StreamFormat(codec = "aac", kbps = AAC_KBPS, kbpsInferred = true),
                        durationSec = duration,
                    )
                else -> null
            }
        }

    // ── Transport ─────────────────────────────────────────────────────────

    private fun url(path: String, build: HttpUrl.Builder.() -> Unit = {}): HttpUrl =
        api.newBuilder().addPathSegments(path).apply(build).build()

    private fun get(url: HttpUrl): String {
        val request = Request.Builder()
            .url(url)
            .header("X-API-Key", key)
            .header("Accept", "application/json")
            .build()
        Http.client.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (response.isSuccessful) return body
            val said = runCatching {
                (json.parseToJsonElement(body) as? JsonObject)?.get("error")?.jsonPrimitive?.content
            }.getOrNull()?.ifBlank { null }
            throw when (response.code) {
                401, 403 -> MuzoRejected("Muzo Data rejected the key. Check it, or roll a new one in the Muzo console")
                402 -> MuzoRejected(said ?: "This needs a paid Muzo Data plan")
                404 -> MuzoNotFound()
                429 -> MuzoUnavailable("Today's Muzo Data credits are used up; they reset at 00:00 UTC")
                else -> MuzoUnavailable(said ?: "Muzo Data answered ${response.code}")
            }
        }
    }

    /** Free and keyless: asks Muzo to add the track to its catalogue. Best effort. */
    private fun queue(trackId: String) {
        runCatching {
            val request = Request.Builder().url(url("stream/add") { addQueryParameter("id", trackId) }).build()
            Http.client.newCall(request).execute().close()
        }
    }

    private class TimedCache<T>(private val ttlMs: Long) {
        private val entries = Collections.synchronizedMap(
            object : LinkedHashMap<String, Pair<Long, T>>(32, 0.75f, true) {
                override fun removeEldestEntry(eldest: Map.Entry<String, Pair<Long, T>>) = size > MAX_ROWS
            },
        )

        fun get(key: String, load: () -> T): Result<T> {
            val now = System.currentTimeMillis()
            entries[key]?.takeIf { now - it.first < ttlMs }?.let { return Result.success(it.second) }
            return runCatching(load).onSuccess { entries[key] = now to it }
        }
    }

    companion object {
        private const val TAG = "TuneTable"
        private val API = "https://data.kouzu.in/api/v1/".toHttpUrl()
        private val KEY = Regex("""muzo_live_[0-9a-fA-F]{48}""")
        private val VIDEO_ID = Regex("""[A-Za-z0-9_-]{11}""")
        private const val KEY_FORMAT = "A Muzo Data key starts with muzo_live_"
        private const val SEARCH_LIMIT = 10
        private const val AAC_KBPS = 320
        private const val MAX_ROWS = 256
        private const val SEARCH_TTL_MS = 10 * 60_000L

        /** Muzo's links are signed for far longer; this only bounds how long a lookup is reused. */
        private const val STREAM_TTL_MS = 30 * 60_000L
        private const val ARTWORK_SIZE = 544

        private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

        /** Whether [text] is a Muzo key, so the add-source box can tell one from an address. */
        fun isKey(text: String): Boolean = KEY.matches(text.trim())

        /** The remaining credits, wherever the usage answer puts them; null if it doesn't say. */
        internal fun remainingCredits(usage: String): String? {
            val root = runCatching { json.parseToJsonElement(usage) as? JsonObject }.getOrNull() ?: return null
            fun find(obj: JsonObject): Double? {
                obj.entries.forEach { (name, value) ->
                    if (name.equals("remaining", ignoreCase = true)) {
                        (value as? JsonPrimitive)?.doubleOrNull?.let { return it }
                    }
                }
                return obj.values.firstNotNullOfOrNull { (it as? JsonObject)?.let(::find) }
            }
            val remaining = find(root) ?: return null
            return java.math.BigDecimal(remaining).setScale(2, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString()
        }

        internal fun artworkOf(thumbnails: List<MuzoThumbnail>): String? =
            thumbnails.maxByOrNull { it.width ?: 0 }?.url?.ifBlank { null }
                ?.replace(Regex("""=w\d+-h\d+"""), "=w$ARTWORK_SIZE-h$ARTWORK_SIZE")
    }
}

private class MuzoRejected(message: String) : Exception(message)
private class MuzoUnavailable(message: String) : Exception(message)
private class MuzoNotFound : Exception("Not in Muzo Data's catalogue yet")

@Serializable
internal data class MuzoSearch(val items: List<MuzoTrack> = emptyList())

@Serializable
internal data class MuzoTrack(
    val type: String? = null,
    val id: String = "",
    @SerialName("videoId") val rawVideoId: String = "",
    val title: String = "",
    val artists: List<MuzoName> = emptyList(),
    val album: MuzoName? = null,
    val durationSeconds: Int? = null,
    val thumbnails: List<MuzoThumbnail> = emptyList(),
) {
    val artwork: String? get() = MuzoSource.artworkOf(thumbnails)

    /** Muzo sends both; `videoId` is the one its stream endpoint takes. */
    val videoId: String get() = rawVideoId.ifBlank { id }
}

@Serializable
internal data class MuzoName(val name: String? = null)

@Serializable
internal data class MuzoThumbnail(val url: String? = null, val width: Int? = null)

@Serializable
internal data class MuzoStreams(
    val losslessUrl: String? = null,
    val m4aUrl: String? = null,
    val available: MuzoAvailability? = null,
)

@Serializable
internal data class MuzoAvailability(val lossless: Boolean? = null, val m4a: Boolean? = null)
