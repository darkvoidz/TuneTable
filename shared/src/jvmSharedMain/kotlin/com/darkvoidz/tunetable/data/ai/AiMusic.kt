package com.darkvoidz.tunetable.data.ai

import com.darkvoidz.tunetable.data.DebugLog as Log
import com.darkvoidz.tunetable.data.Http
import com.darkvoidz.tunetable.data.innertube.Innertube
import com.darkvoidz.tunetable.data.model.ArtistRef
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Request
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Hide AI-generated music: which songs and artists count as AI, and the
 * filters the feeds run their rows through.
 *
 * ## Where a verdict comes from
 *
 * - **The community list.** [AiSList](https://github.com/Override92/AiSList)
 *   names YouTube channels that publish AI-generated content, by channel id
 *   and by @handle. A YouTube Music artist's page id is its channel id, so a
 *   credited artist's [ArtistRef.browseId] is matched exactly; an artist with
 *   no id is matched by name against the handles (see [handleKey]). The list
 *   is shared under CC BY-NC 4.0, so it is downloaded and credited rather
 *   than shipped inside the app, and checked again at most once a day.
 * - **YouTube Music's own label.** The Android app's player shows "AI-generated"
 *   on songs YouTube has marked. Nothing but the player's own request carries
 *   it, so it is asked per song (see [checkLabels]) for the songs the app is
 *   about to pick for you, and the answers are remembered.
 * - **You.** ⋯ › Not AI keeps an artist whatever the other two say; ⋯ › Mark
 *   as AI hides one they missed.
 *
 * ## Where it applies
 *
 * Where the app chooses for you — Home, radio, AutoPlay, Top Picks, Crate
 * digging — AI songs are left out. In what you chose yourself (your
 * playlists, likes and search) they stay with an AI tag, unless
 * [hideInOwnMusic] is on.
 *
 * The settings themselves are kept by the app (AppSettings on the phone) and
 * written into the flows here, so this object stays free of any platform's
 * preference store.
 */
object AiMusic {

    // ---- settings, written by the app ------------------------------------

    val enabled = MutableStateFlow(false)
    val useList = MutableStateFlow(true)
    val useYouTubeLabel = MutableStateFlow(true)
    val hideInOwnMusic = MutableStateFlow(false)

    /** Artist keys (see [artistKeys]) the listener said are not AI. */
    val keptArtists = MutableStateFlow<Set<String>>(emptySet())

    /** Artist keys the listener said are AI. */
    val markedArtists = MutableStateFlow<Set<String>>(emptySet())

    // ---- state ----------------------------------------------------------

    /** Ticks whenever any verdict could have changed, for pages to redraw on. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private val _listSize = MutableStateFlow(0)
    /** How many channels the downloaded list holds; 0 before the first download. */
    val listSize: StateFlow<Int> = _listSize.asStateFlow()

    private val _listUpdatedAt = MutableStateFlow(0L)
    /** When the list was last confirmed current, in epoch millis; 0 for never. */
    val listUpdatedAt: StateFlow<Long> = _listUpdatedAt.asStateFlow()

    /**
     * The list as hashes ([key] of each id and handle), sorted for a binary
     * search. ~180,000 entries as Strings would be tens of megabytes on the
     * heap; as Longs they are under two, and a 64-bit collision between a
     * real artist and a listed channel is not a practical concern.
     */
    @Volatile private var listed: LongArray = LongArray(0)

    /** Songs YouTube Music labels AI-generated: video id → labelled. */
    private val labels = ConcurrentHashMap<String, Boolean>()

    private var dir: File? = null
    private val refreshLock = Mutex()
    private val labelGate = Semaphore(LABEL_CONCURRENCY)

    const val SOURCE_URL = "https://github.com/Override92/AiSList"
    private const val IDS_URL =
        "https://raw.githubusercontent.com/Override92/AiSList/main/AiSList/aislist_blocklist_channelids.txt"
    private const val HANDLES_URL =
        "https://raw.githubusercontent.com/Override92/AiSList/main/AiSList/aislist_blocklist.txt"

    private const val LIST_FILE = "aislist.bin"
    private const val LABELS_FILE = "ai_labels.txt"
    private const val FILE_MAGIC = 0x41494C31 // "AIL1"
    private const val REFRESH_MS = 24L * 60 * 60 * 1000

    /** Each list was ~2 MB in December 2026; this bounds a runaway answer. */
    private const val MAX_LIST_BYTES = 16L * 1024 * 1024
    private const val LABEL_CONCURRENCY = 6
    private const val LABEL_TIMEOUT_MS = 4_000L

    /** Names shorter than this are not matched against handles: too many real artists share them. */
    private const val MIN_HANDLE_MATCH = 5

    /** Loads what earlier runs saved. Cheap enough for app start-up; call once. */
    fun init(storage: File) {
        dir = storage.also { it.mkdirs() }
        runCatching { readList(File(storage, LIST_FILE)) }
            .onFailure { Log.w(TAG, "AI list unreadable; it will be downloaded again", it) }
        runCatching {
            File(storage, LABELS_FILE).takeIf { it.exists() }?.readLines()?.forEach { line ->
                val id = line.trim()
                if (id.isNotEmpty()) labels[id] = true
            }
        }
        bump()
    }

    /** Tells pages to redraw: a setting, the list or a label changed. */
    fun bump() {
        _version.value = _version.value + 1
    }

    // ---- verdicts -------------------------------------------------------

    /** Why a song counts as AI, or null when it doesn't (or the filter is off). */
    enum class Reason { LIST, YOUTUBE, YOU }

    fun reason(song: Song): Reason? {
        if (!enabled.value) return null
        val keys = artistKeys(song)
        if (keys.any { it in keptArtists.value } || videoKey(song.videoId) in keptArtists.value) return null
        if (keys.any { it in markedArtists.value }) return Reason.YOU
        if (useYouTubeLabel.value && labels[song.videoId] == true) return Reason.YOUTUBE
        if (useList.value && listedArtist(song.artists, song.artistId, song.artist)) return Reason.LIST
        return null
    }

    fun isAi(song: Song): Boolean = reason(song) != null

    /**
     * A Home card. A song card names its artists; an artist card is the artist;
     * an album or playlist card is judged by the artists its subtitle links.
     */
    fun isAi(item: ShelfItem): Boolean {
        if (!enabled.value) return false
        val refs = item.artists + listOfNotNull(
            item.browseId?.takeIf { it.startsWith("UC") }?.let { ArtistRef(item.title, it) },
        )
        if (refs.isEmpty()) return item.videoId?.let { useYouTubeLabel.value && labels[it] == true } == true &&
            videoKey(item.videoId) !in keptArtists.value
        val keys = refs.flatMap { refKeys(it) }
        if (keys.any { it in keptArtists.value }) return false
        if (keys.any { it in markedArtists.value }) return true
        if (item.videoId != null && useYouTubeLabel.value && labels[item.videoId] == true) return true
        return useList.value && refs.any { listedRef(it) }
    }

    /** Songs the app picked for you, without the AI ones. */
    fun picked(songs: List<Song>): List<Song> = if (!enabled.value) songs else songs.filterNot(::isAi)

    /** Your own songs (a playlist, search): hidden only when [hideInOwnMusic] is on. */
    fun own(songs: List<Song>): List<Song> =
        if (!enabled.value || !hideInOwnMusic.value) songs else songs.filterNot(::isAi)

    /** Feed shelves without AI cards, and without any shelf that leaves empty. */
    fun pickedShelves(shelves: List<HomeShelf>): List<HomeShelf> {
        if (!enabled.value) return shelves
        return shelves.mapNotNull { shelf ->
            val items = shelf.items.filterNot(::isAi)
            when {
                items.size == shelf.items.size -> shelf
                items.isEmpty() -> null
                else -> shelf.copy(items = items)
            }
        }
    }

    /** Whether a row the listener chose should still wear the AI tag. */
    fun tagged(song: Song): Boolean = isAi(song)

    // ---- the listener's own word ---------------------------------------

    /** Keys naming [song]'s artists, for [keptArtists] and [markedArtists]. */
    fun artistKeys(song: Song): List<String> {
        val refs = song.artists.ifEmpty {
            listOf(ArtistRef(song.artist, song.artistId))
        }
        return refs.flatMap { refKeys(it) }.distinct()
    }

    private fun refKeys(ref: ArtistRef): List<String> = listOfNotNull(
        ref.browseId?.takeIf { it.isNotBlank() }?.let { "id:$it" },
        normalizedName(ref.name).takeIf { it.isNotEmpty() }?.let { "name:$it" },
    )

    /** A song kept on its own, for one YouTube labelled with no artist to hang it on. */
    fun videoKey(videoId: String): String = "video:$videoId"

    // ---- the list -------------------------------------------------------

    private fun listedArtist(artists: List<ArtistRef>, artistId: String?, artist: String): Boolean {
        if (listed.isEmpty()) return false
        val refs = artists.ifEmpty { listOf(ArtistRef(artist, artistId)) }
        return refs.any(::listedRef)
    }

    private fun listedRef(ref: ArtistRef): Boolean {
        val table = listed
        if (table.isEmpty()) return false
        ref.browseId?.takeIf { it.startsWith("UC") }?.let { id ->
            if (table.binarySearch(key(id)) >= 0) return true
        }
        val handle = handleKey(ref.name) ?: return false
        return table.binarySearch(key(handle)) >= 0
    }

    /**
     * Downloads the list when it is older than a day (or [force]), keeping the
     * copy already held when the download fails. Does nothing while the filter
     * or the list is off.
     */
    suspend fun refreshList(force: Boolean = false) {
        if (!enabled.value || !useList.value) return
        refreshLock.withLock {
            val now = System.currentTimeMillis()
            if (!force && listed.isNotEmpty() && now - _listUpdatedAt.value < REFRESH_MS) return
            try {
                val (ids, handles) = withContext(Dispatchers.IO) {
                    download(IDS_URL) to download(HANDLES_URL)
                }
                val table = parse(ids, handles)
                check(table.isNotEmpty()) { "the list came back empty" }
                listed = table
                _listSize.value = countEntries(handles)
                _listUpdatedAt.value = now
                dir?.let { writeList(File(it, LIST_FILE), table, _listSize.value, now) }
                bump()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "AI list refresh failed; keeping ${listed.size} entries", e)
            }
        }
    }

    private fun download(url: String): String {
        val request = Request.Builder().url(url).build()
        Http.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "AI list answered ${response.code}" }
            val body = response.body ?: error("AI list answered with no body")
            val declared = body.contentLength()
            check(declared <= MAX_LIST_BYTES) { "AI list is $declared bytes" }
            val source = body.source()
            source.request(MAX_LIST_BYTES + 1)
            check(source.buffer.size <= MAX_LIST_BYTES) { "AI list is over $MAX_LIST_BYTES bytes" }
            return source.readUtf8()
        }
    }

    /** Both files' entries, as the sorted hash table [listed] holds. */
    internal fun parse(ids: String, handles: String): LongArray {
        val out = ArrayList<Long>(200_000)
        ids.lineSequence().map(String::trim).filter { CHANNEL_ID.matches(it) }.forEach { out += key(it) }
        handles.lineSequence().map(String::trim).forEach { line ->
            when {
                line.startsWith("@") && line.length > 1 -> out += key("@" + line.substring(1).lowercase())
                CHANNEL_ID.matches(line) -> out += key(line)
            }
        }
        return out.toLongArray().also { it.sort() }.distinctSorted()
    }

    /** How many channels a handles file names, for the settings line. */
    internal fun countEntries(handles: String): Int =
        handles.lineSequence().map(String::trim).count { it.startsWith("@") || CHANNEL_ID.matches(it) }

    private fun LongArray.distinctSorted(): LongArray {
        if (isEmpty()) return this
        var n = 1
        for (i in 1 until size) if (this[i] != this[n - 1]) this[n++] = this[i]
        return copyOf(n)
    }

    private fun writeList(file: File, table: LongArray, count: Int, at: Long) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { out ->
            out.writeInt(FILE_MAGIC)
            out.writeLong(at)
            out.writeInt(count)
            out.writeInt(table.size)
            table.forEach(out::writeLong)
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private fun readList(file: File) {
        if (!file.exists()) return
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != FILE_MAGIC) return
            val at = input.readLong()
            val count = input.readInt()
            val size = input.readInt()
            if (size < 0 || size > 5_000_000) return
            val table = LongArray(size) { input.readLong() }
            listed = table
            _listSize.value = count
            _listUpdatedAt.value = at
        }
    }

    // ---- YouTube's label ------------------------------------------------

    /**
     * Asks YouTube Music whether each of the first [max] songs is labelled
     * AI-generated, for the ones not asked before. Answers are remembered:
     * labelled songs on disk, the rest for this run. A failed request leaves
     * the song unjudged rather than guessing.
     */
    suspend fun checkLabels(songs: List<Song>, max: Int = 10) {
        if (!enabled.value || !useYouTubeLabel.value) return
        val todo = songs.asSequence()
            .map { it.videoId }
            .filter { YOUTUBE_ID.matches(it) && !labels.containsKey(it) }
            .distinct()
            .take(max)
            .toList()
        if (todo.isEmpty()) return
        var found = false
        coroutineScope {
            todo.map { id ->
                async {
                    labelGate.withPermit {
                        val labelled = withTimeoutOrNull(LABEL_TIMEOUT_MS) {
                            runCatching { aiLabel(Innertube.playerBadges(id), id) }.getOrNull()
                        }
                        if (labelled != null) {
                            labels[id] = labelled
                            if (labelled) found = true
                        }
                    }
                }
            }.awaitAll()
        }
        if (found) {
            saveLabels()
            bump()
        }
    }

    private fun saveLabels() {
        val file = dir?.let { File(it, LABELS_FILE) } ?: return
        runCatching {
            file.writeText(labels.filterValues { it }.keys.sorted().joinToString("\n"))
        }
    }

    /**
     * Whether a `next` answer for [videoId] carries YouTube's AI label: a
     * subtitle badge whose tap opens Google's help page on AI-generated music
     * (answer 15447836). Null when the answer is for another video or has no
     * player overlay at all — nothing can be said from it.
     */
    internal fun aiLabel(response: JsonObject, videoId: String): Boolean? {
        val current = (((response["currentVideoEndpoint"] as? JsonObject)
            ?.get("watchEndpoint") as? JsonObject)
            ?.get("videoId") as? JsonPrimitive)?.contentOrNull
        if (current != videoId) return null
        val overlay = ((response["playerOverlays"] as? JsonObject)
            ?.get("playerOverlayRenderer") as? JsonObject) ?: return null
        val badges = overlay["subtitleBadges"] as? JsonArray ?: return false
        return badges.any { badge -> urls(badge).any { it.isAiHelpPage() } }
    }

    private fun urls(element: JsonElement): List<String> = when (element) {
        is JsonObject -> element.entries.flatMap { (k, v) ->
            if (k == "url" && v is JsonPrimitive) listOfNotNull(v.contentOrNull) else urls(v)
        }
        is JsonArray -> element.flatMap(::urls)
        else -> emptyList()
    }

    private fun String.isAiHelpPage(): Boolean =
        substringBefore('?').removePrefix("https:").removePrefix("http:") ==
            "//support.google.com/youtube/answer/15447836"

    // ---- keys -----------------------------------------------------------

    private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")
    private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")
    private val NOT_HANDLE = Regex("[^a-z0-9._-]")

    /** A name as a @handle would spell it, or null when too short to trust. */
    internal fun handleKey(name: String): String? {
        val h = name.trim().lowercase().replace(NOT_HANDLE, "")
        return if (h.length < MIN_HANDLE_MATCH) null else "@$h"
    }

    private fun normalizedName(name: String): String = name.trim().lowercase()

    /** FNV-1a, 64-bit. */
    internal fun key(text: String): Long {
        var h = -0x340d631b7bdddcdbL
        for (c in text) {
            h = h xor c.code.toLong()
            h *= 0x100000001b3L
        }
        return h
    }

    private const val TAG = "AiMusic"
}
