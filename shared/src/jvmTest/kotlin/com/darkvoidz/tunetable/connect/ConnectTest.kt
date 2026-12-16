package com.darkvoidz.tunetable.connect

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConnectTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pc = ConnectIdentity("pc-id", "Test PC", ConnectDeviceKind.DESKTOP)
    private val phone = ConnectIdentity("phone-id", "Test phone", ConnectDeviceKind.PHONE)
    private val pcKeys = InMemoryConnectKeys()
    private val phoneKeys = InMemoryConnectKeys()
    private val sessions = Channel<ConnectSession>(Channel.UNLIMITED)
    private val server = ConnectServer(pc, pcKeys, port = 0) { sessions.trySend(it) }.also { it.start(scope) }

    @AfterTest
    fun tearDown() {
        server.stop()
        scope.cancel()
    }

    private suspend fun dial(code: String? = null) =
        ConnectLink.dial("127.0.0.1", server.localPort, phone, phoneKeys, code)

    @Test
    fun messagesSurviveTheirOneLine() {
        val messages = listOf(
            NowPlaying(ConnectSong("abc", "Song", "Artist", durationMs = 1000), isPlaying = true, positionMs = 12_000, sampledAtMs = 5),
            Command(Command.Action.SEEK, value = 30_000),
            TakeOver(listOf(ConnectSong("a", "A", "x"), ConnectSong("b", "B", "y")), index = 1, positionMs = 4_000),
            HandBack,
            Refused(RefusalReason.WRONG_CODE),
        )
        for (message in messages) {
            val line = message.toLine()
            assertTrue('\n' !in line, "one line: $line")
            assertEquals(message, connectMessageOf(line))
        }
        assertNull(connectMessageOf("""{"type":"something_newer","x":1}"""))
    }

    @Test
    fun pairingWithTheShownCodeLeavesBothWithTheSameKey() = runBlocking {
        val code = server.showCode()
        val dialled = withTimeout(5_000) { dial(code) }
        val accepted = withTimeout(5_000) { sessions.receive() }
        assertTrue(dialled.newlyPaired)
        assertEquals(pc.deviceId, dialled.peer.deviceId)
        assertEquals(phone.deviceId, accepted.peer.deviceId)
        val phoneSide = assertNotNull(phoneKeys.keyFor(pc.deviceId))
        val pcSide = assertNotNull(pcKeys.keyFor(phone.deviceId))
        assertContentEquals(pcSide, phoneSide)
        assertNull(server.codeShown, "a code pairs one device")

        // And the messages go through, both ways.
        dialled.send(Command(Command.Action.PAUSE))
        assertEquals(Command(Command.Action.PAUSE), withTimeout(5_000) { accepted.receive() })
        accepted.send(NowPlaying(isPlaying = false))
        assertEquals(NowPlaying(isPlaying = false), withTimeout(5_000) { dialled.receive() })
        dialled.close()
        accepted.close()
    }

    @Test
    fun aPairedDeviceComesBackWithoutACode() = runBlocking {
        val code = server.showCode()
        withTimeout(5_000) { dial(code) }.close()
        withTimeout(5_000) { sessions.receive() }.close()

        val again = withTimeout(5_000) { dial(code = null) }
        assertTrue(!again.newlyPaired)
        assertNotNull(withTimeout(5_000) { sessions.receive() })
        again.close()
    }

    @Test
    fun theWrongCodeIsRefused() = runBlocking {
        val code = server.showCode()
        val wrong = if (code == "0000") "1111" else "0000"
        val failure = assertFailsWith<ConnectFailure> { withTimeout(5_000) { dial(wrong) } }
        assertEquals(RefusalReason.WRONG_CODE, failure.reason)
        assertNull(phoneKeys.keyFor(pc.deviceId))
        assertNull(pcKeys.keyFor(phone.deviceId))
    }

    @Test
    fun guessingStopsAfterFiveTries() = runBlocking {
        val code = server.showCode()
        val wrong = if (code == "0000") "1111" else "0000"
        repeat(ConnectServer.MAX_WRONG_GUESSES - 1) {
            assertEquals(RefusalReason.WRONG_CODE, assertFailsWith<ConnectFailure> { dial(wrong) }.reason)
        }
        assertEquals(RefusalReason.TOO_MANY_TRIES, assertFailsWith<ConnectFailure> { dial(wrong) }.reason)
        // Even the right code is refused now, until a new one is shown.
        assertEquals(RefusalReason.TOO_MANY_TRIES, assertFailsWith<ConnectFailure> { dial(code) }.reason)
    }

    @Test
    fun nothingPairsWithoutACodeOnShow() = runBlocking {
        assertEquals(RefusalReason.NO_CODE_SHOWN, assertFailsWith<ConnectFailure> { dial("1234") }.reason)
        assertEquals(RefusalReason.NOT_PAIRED, assertFailsWith<ConnectFailure> { dial(null) }.reason)
    }

    @Test
    fun aForgottenPairingIsRefusedAndForgottenOnThisSideToo() = runBlocking {
        val code = server.showCode()
        withTimeout(5_000) { dial(code) }.close()
        sessions.receive().close()
        pcKeys.forget(phone.deviceId)
        assertEquals(RefusalReason.NOT_PAIRED, assertFailsWith<ConnectFailure> { dial(null) }.reason)
        assertNull(phoneKeys.keyFor(pc.deviceId), "a key the PC no longer knows is dropped, so pairing starts clean")
    }

    @Test
    fun devicesOnAnotherConnectVersionAreListedWithWhoMustUpdate() {
        val discovery = ConnectDiscovery(phone, clock = { 1_000L })
        fun beacon(id: String, protocol: Int) = ConnectJson.encodeToString(
            Beacon.serializer(),
            Beacon(protocol = protocol, deviceId = id, name = id, kind = ConnectDeviceKind.PHONE, port = 47_700),
        )
        discovery.heard(beacon("old", CONNECT_PROTOCOL - 1), "10.0.0.5")
        discovery.heard(beacon("same", CONNECT_PROTOCOL), "10.0.0.6")
        discovery.heard(beacon("new", CONNECT_PROTOCOL + 1), "10.0.0.7")
        discovery.heard(beacon("broken", 0), "10.0.0.8")
        val byId = discovery.devices.value.associate { it.deviceId to it.update }
        assertEquals(
            mapOf("old" to ConnectUpdate.THEIRS, "same" to ConnectUpdate.NONE, "new" to ConnectUpdate.OURS),
            byId,
        )
    }

    @Test
    fun beaconsListOtherDevicesButNotThisOne() {
        var now = 1_000L
        val discovery = ConnectDiscovery(phone, clock = { now })
        fun beacon(id: String, name: String) =
            ConnectJson.encodeToString(Beacon.serializer(), Beacon(deviceId = id, name = name, kind = ConnectDeviceKind.DESKTOP, port = 47_700))
        discovery.heard(beacon(phone.deviceId, "me"), "10.0.0.2")
        discovery.heard(beacon("pc-id", "Test PC"), "10.0.0.5")
        discovery.heard("""{"app":"something-else","deviceId":"x"}""", "10.0.0.9")
        discovery.heard("not json", "10.0.0.9")
        assertEquals(listOf("pc-id"), discovery.devices.value.map { it.deviceId })
        assertEquals("10.0.0.5", discovery.devices.value.single().host)

        // Heard again from a new address: moved, not doubled.
        now += 1_000
        discovery.heard(beacon("pc-id", "Test PC"), "10.0.0.6")
        assertEquals(listOf("10.0.0.6"), discovery.devices.value.map { it.host })

        // Silent too long: gone, once anything else is heard.
        now += ConnectDiscovery.FORGET_AFTER_MS + 1
        discovery.heard(beacon("tv-id", "TV"), "10.0.0.7")
        assertEquals(listOf("tv-id"), discovery.devices.value.map { it.deviceId })
    }

    @Test
    fun aTakeOverKeepsOnlyYouTubeSongs() {
        val yt1 = ConnectSong("dQw4w9WgXcQ", "One", "x")
        val yt2 = ConnectSong("abcdefghijk", "Two", "y")
        val webdav = ConnectSong("webdav:http://192.168.1.2/secret.mp3", "Nope", "z")
        val clean = TakeOver(listOf(webdav, yt1, webdav, yt2), index = 3, positionMs = 9_000).sanitized() as TakeOver
        assertEquals(listOf(yt1, yt2), clean.queue)
        assertEquals(1, clean.index)
        assertEquals(9_000, clean.positionMs)
        // Starting on a refused song: the next kept one plays, from its start.
        val moved = TakeOver(listOf(yt1, webdav, yt2), index = 1, positionMs = 9_000).sanitized() as TakeOver
        assertEquals(1, moved.index)
        assertEquals(0, moved.positionMs)
        assertNull(TakeOver(listOf(webdav), index = 0, positionMs = 0).sanitized())
    }

    @Test
    fun aQueueUpdateTravelsAndKeepsOnlyYouTubeSongs() {
        val yt1 = ConnectSong("dQw4w9WgXcQ", "One", "x")
        val yt2 = ConnectSong("abcdefghijk", "Two", "y")
        val webdav = ConnectSong("webdav:http://192.168.1.2/secret.mp3", "Nope", "z")
        val update = QueueUpdate(listOf(yt1, webdav, yt2), index = 0)
        assertEquals(update, connectMessageOf(update.toLine()))
        val clean = update.sanitized() as QueueUpdate
        assertEquals(listOf(yt1, yt2), clean.queue)
        assertEquals(0, clean.index)
        assertNull(QueueUpdate(listOf(webdav)).sanitized())
    }

    @Test
    fun aRunningOrderIsSplicedInAfterThePlayingSong() {
        fun song(id: String) = ConnectSong(id.padEnd(11, '_'), id, "a")
        fun ids(vararg names: String) = names.map { it.padEnd(11, '_') }
        val playing = "now".padEnd(11, '_')

        // Play next on the other device: what follows here becomes its order.
        val added = spliceAfterPlaying(ids("b", "c"), listOf(song("now"), song("new"), song("b"), song("c")), playing)
        assertEquals(QueueSplice(removeCount = 2, insert = listOf(song("new"), song("b"), song("c"))), added)

        // A song taken out there goes here too.
        assertEquals(QueueSplice(2, listOf(song("c"))), spliceAfterPlaying(ids("b", "c"), listOf(song("now"), song("c")), playing))

        // Already the same: nothing to do, so the two don't echo edits back and forth.
        assertNull(spliceAfterPlaying(ids("b", "c"), listOf(song("now"), song("b"), song("c")), playing))

        // The playing song isn't in it: out of step, left for the next song change.
        assertNull(spliceAfterPlaying(ids("b"), listOf(song("x"), song("b")), playing))

        // Songs before the playing one in the order are history, not what comes next.
        assertNull(spliceAfterPlaying(ids("b"), listOf(song("old"), song("now"), song("b")), playing))

        // A full window may have more behind it: only the songs it names are replaced.
        val window = listOf(song("now")) + (1 until CONNECT_QUEUE_WINDOW).map { song("w$it") }
        val local = (1 until CONNECT_QUEUE_WINDOW).map { "w$it".padEnd(11, '_') } + ids("tail1", "tail2")
        assertNull(spliceAfterPlaying(local, window, playing))
        val changed = window.toMutableList().apply { this[1] = song("swap") }
        val splice = spliceAfterPlaying(local, changed, playing)!!
        assertEquals(CONNECT_QUEUE_WINDOW - 1, splice.removeCount)
        assertEquals(changed.drop(1), splice.insert)
    }

    @Test
    fun twoPhonesPairAndSendTheMusicBack() = runBlocking {
        // Phone B shows a code (Pair a device); phone A types it.
        val phoneB = ConnectIdentity("phone-b", "Phone B", ConnectDeviceKind.PHONE)
        val bKeys = InMemoryConnectKeys()
        val bSessions = Channel<ConnectSession>(Channel.UNLIMITED)
        val bServer = ConnectServer(phoneB, bKeys, port = 0) { bSessions.trySend(it) }.also { it.start(scope) }
        try {
            val code = bServer.showCode()
            val a = withTimeout(5_000) { ConnectLink.dial("127.0.0.1", bServer.localPort, phone, phoneKeys, code) }
            val b = withTimeout(5_000) { bSessions.receive() }
            assertEquals(ConnectDeviceKind.PHONE, a.peer.kind)
            assertEquals(ConnectDeviceKind.PHONE, b.peer.kind)
            assertContentEquals(assertNotNull(bKeys.keyFor(phone.deviceId)), assertNotNull(phoneKeys.keyFor(phoneB.deviceId)))
            assertEquals("127.0.0.1", a.remoteHost)

            // A sends its music to B, edits the queue, and B sends it back.
            val queue = listOf(ConnectSong("aaaaaaaaaaa", "A", "x"), ConnectSong("bbbbbbbbbbb", "B", "y"))
            a.send(TakeOver(queue, index = 0, positionMs = 1_000))
            assertEquals(TakeOver(queue, index = 0, positionMs = 1_000), withTimeout(5_000) { b.receive() })
            a.send(QueueUpdate(queue.reversed(), index = 1))
            assertEquals(QueueUpdate(queue.reversed(), index = 1), withTimeout(5_000) { b.receive() })
            b.send(TakeOver(queue.drop(1), index = 0, positionMs = 9_000, play = true))
            assertEquals(TakeOver(queue.drop(1), index = 0, positionMs = 9_000), withTimeout(5_000) { a.receive() })
            a.close()
            b.close()
        } finally {
            bServer.stop()
        }
    }

    @Test
    fun anEndlessLineBeforePairingIsCutOff() = runBlocking {
        java.net.Socket("127.0.0.1", server.localPort).use { socket ->
            val out = socket.getOutputStream()
            val chunk = ByteArray(64 * 1024) { 'a'.code.toByte() }
            // Far past the handshake limit; the server hangs up rather than keep reading.
            val failed = runCatching { repeat(64) { out.write(chunk); out.flush() } }.isFailure
            val closed = failed || socket.getInputStream().read() == -1
            assertTrue(closed, "the server should drop a connection sending an endless line")
        }
    }
}
