package com.darkvoidz.tunetable

import com.darkvoidz.tunetable.data.smb.SmbConnection
import com.darkvoidz.tunetable.data.smb.SmbDiscovery
import com.darkvoidz.tunetable.data.smb.SmbDiscovery.Host
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

class SmbDiscoveryTest {

    @Test
    fun `a NetBIOS request encodes its name the RFC 1002 way`() {
        val query = SmbDiscovery.nbRequest(0x1234, "nas", 0x20, 0x20, broadcast = true)
        assertEquals(50, query.size)
        assertEquals(0x01, query[2].toInt())
        assertEquals(0x10, query[3].toInt())
        // Each byte as two letters from 'A': "N" (0x4E) is "EO", the space padding "CA".
        assertEquals("EOEBFD" + "CA".repeat(13), String(query, 13, 32, Charsets.US_ASCII))
        val status = SmbDiscovery.nbRequest(1, "*", 0, 0x21, broadcast = false)
        assertEquals("CKAAAA", String(status, 13, 6, Charsets.US_ASCII))
    }

    @Test
    fun `a node status reply names the file server, not the workgroup`() {
        val names = listOf(Triple("NAS", 0x00, false), Triple("WORKGROUP", 0x00, true), Triple("NAS", 0x20, false))
        assertEquals("NAS", SmbDiscovery.parseNodeStatus(reply(0x21, nodeStatusData(names))))
        assertEquals("BOX", SmbDiscovery.parseNodeStatus(reply(0x21, nodeStatusData(listOf(Triple("BOX", 0x00, false))))))
        assertNull(SmbDiscovery.parseNodeStatus(reply(0x21, nodeStatusData(listOf(Triple("WG", 0x00, true))))))
        assertNull(SmbDiscovery.parseNodeStatus(byteArrayOf(1, 2, 3)))
        // Truncated mid-table: what is there is still read, nothing throws.
        val cut = reply(0x21, nodeStatusData(names))
        SmbDiscovery.parseNodeStatus(cut.copyOf(cut.size - 30))
    }

    @Test
    fun `a name query reply gives the address`() {
        val data = byteArrayOf(0, 0, 192.toByte(), 168.toByte(), 1, 23)
        assertEquals("192.168.1.23", SmbDiscovery.parseNameQuery(reply(0x20, data)))
        assertNull(SmbDiscovery.parseNameQuery(reply(0x21, data)))
    }

    @Test
    fun `sightings of one server fold into one row with the best name`() {
        var hosts = SmbDiscovery.merge(emptyList(), Host("192.168.1.5", "192.168.1.5"))
        hosts = SmbDiscovery.merge(hosts, Host("NAS", "192.168.1.5", "NAS"))
        hosts = SmbDiscovery.merge(hosts, Host("Living Room NAS", "192.168.1.5", null, fromMdns = true))
        hosts = SmbDiscovery.merge(hosts, Host("PC", "192.168.1.9", "PC"))
        // Same 15-character NetBIOS name on a second interface.
        hosts = SmbDiscovery.merge(hosts, Host("PC", "192.168.1.10", "PC"))
        assertEquals(listOf("Living Room NAS", "PC"), hosts.map { it.name })
        assertEquals("nas", hosts[0].saveAs)
        assertEquals("192.168.7.7", Host("Mac", "192.168.7.7", fromMdns = true).saveAs)
    }

    @Test
    fun `a share list keeps disk shares and drops admin and hidden ones`() {
        val stub = shareEnumStub(listOf("Music" to 0, "IPC$" to 0x80000003.toInt(), "C$" to 0x80000000.toInt(), "Printer" to 1, "Secret$" to 0, "Video" to 0))
        assertEquals(listOf("Music", "Video"), SmbDiscovery.parseShareEnum(stub))
        // The same stub split over two fragments is joined; one is not enough.
        val one = pdu(stub.copyOfRange(0, 20), last = false)
        val two = pdu(stub.copyOfRange(20, stub.size), last = true)
        assertNull(SmbDiscovery.rpcStub(one))
        assertEquals(listOf("Music", "Video"), SmbDiscovery.parseShareEnum(SmbDiscovery.rpcStub(one + two)!!))
        // A fragment too short to be one is broken, not a reason to wait for more.
        val broken = one.copyOf().also { it[8] = 4; it[9] = 0 }
        assertTrue(runCatching { SmbDiscovery.rpcStub(broken) }.exceptionOrNull() is SmbConnection.SmbException)
    }

    @Test
    fun `a share list with an impossible count or length is refused, not allocated`() {
        val stub = shareEnumStub(listOf("Music" to 0))
        val hugeCount = stub.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(12, Int.MAX_VALUE) }
        assertTrue(runCatching { SmbDiscovery.parseShareEnum(hugeCount) }.exceptionOrNull() is SmbConnection.SmbException)
        // The name's character count: after 6 header ints, one 12-byte entry, then max count and offset.
        val hugeName = stub.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(24 + 12 + 8, 0x40000000) }
        assertTrue(runCatching { SmbDiscovery.parseShareEnum(hugeName) }.exceptionOrNull() is SmbConnection.SmbException)
    }

    @Test
    fun `an SMB1-only server is told apart from a newer one`() {
        fun answer(reply: ByteArray): Boolean = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            var wellFormed = false
            val peer = thread {
                server.accept().use { client ->
                    val input = DataInputStream(client.getInputStream())
                    val length = input.readInt() and 0xFFFFFF
                    val smb = ByteArray(length).also(input::readFully)
                    val byteCount = (smb[33].toInt() and 0xFF) or ((smb[34].toInt() and 0xFF) shl 8)
                    wellFormed = smb[0] == 0xFF.toByte() && smb[4] == 0x72.toByte() && smb[32].toInt() == 0 &&
                        byteCount == length - 35 && String(smb, 35, byteCount).contains("SMB 2.002")
                    client.getOutputStream().write(reply)
                }
            }
            val smb1 = SmbDiscovery.isSmb1Only("127.0.0.1", server.localPort)
            peer.join()
            assertTrue("negotiate request is malformed", wellFormed)
            smb1
        }
        assertTrue(answer(byteArrayOf(0, 0, 0, 40, 0xFF.toByte(), 'S'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte())))
        assertFalse(answer(byteArrayOf(0, 0, 0, 64, 0xFE.toByte(), 'S'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte())))
    }

    private fun reply(type: Int, data: ByteArray): ByteArray = ByteBuffer.allocate(12 + 34 + 10 + data.size).apply {
        putShort(1); putShort(0x8400.toShort()); putShort(0); putShort(1); putShort(0); putShort(0)
        put(0x20); repeat(32) { put('A'.code.toByte()) }; put(0)
        putShort(type.toShort()); putShort(1); putInt(0); putShort(data.size.toShort()); put(data)
    }.array()

    private fun nodeStatusData(names: List<Triple<String, Int, Boolean>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(names.size)
        for ((name, suffix, group) in names) {
            out.write(name.padEnd(15).toByteArray())
            out.write(suffix)
            out.write(if (group) 0x84 else 0x04)
            out.write(0)
        }
        return out.toByteArray()
    }

    private fun shareEnumStub(shares: List<Pair<String, Int>>): ByteArray {
        val b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(1); b.putInt(1); b.putInt(0x20000); b.putInt(shares.size); b.putInt(0x20004); b.putInt(shares.size)
        shares.forEachIndexed { i, (_, type) -> b.putInt(0x20008 + i); b.putInt(type); b.putInt(0x30000 + i) }
        for ((name, _) in shares) {
            listOf(name, "").forEach { text ->
                val chars = text.length + 1
                b.putInt(chars); b.putInt(0); b.putInt(chars)
                (text + "\u0000").forEach { b.putChar(it) }
                if (chars % 2 != 0) b.putShort(0)
            }
        }
        b.putInt(shares.size); b.putInt(0); b.putInt(0)
        return b.array().copyOf(b.position())
    }

    private fun pdu(stub: ByteArray, last: Boolean): ByteArray = ByteBuffer.allocate(24 + stub.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(5); put(0); put(2); put(if (last) 2 else 0); putInt(0x10)
        putShort((24 + stub.size).toShort()); putShort(0); putInt(2)
        putInt(stub.size); putShort(0); put(0); put(0); put(stub)
    }.array()
}
