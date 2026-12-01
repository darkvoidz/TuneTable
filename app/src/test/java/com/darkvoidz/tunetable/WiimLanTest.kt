package com.darkvoidz.tunetable

import com.darkvoidz.tunetable.net.Lan
import com.darkvoidz.tunetable.playback.wiim.WiimController
import com.darkvoidz.tunetable.playback.wiim.WiimPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class WiimLanTest {

    @Test
    fun `only LAN addresses count as private, and names are never looked up`() {
        listOf("192.168.1.20", "10.0.0.5", "172.16.4.1", "169.254.10.2", "fe80::1", "fd12:3456::1").forEach {
            assertTrue(it, Lan.isPrivate(it))
        }
        listOf("8.8.8.8", "127.0.0.1", "172.32.0.1", "::1", "2001:4860::8888", "nas.local", "example.com").forEach {
            assertFalse(it, Lan.isPrivate(it))
        }
    }

    @Test
    fun `HTTP replies parse, chunked ones included`() {
        val plain = Lan.parseResponse("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK".toByteArray())
        assertEquals(200, plain.code)
        assertEquals("OK", plain.body)
        val chunked = Lan.parseResponse(
            "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\n{\"a\"\r\n3\r\n:1}\r\n0\r\n\r\n".toByteArray(),
        )
        assertEquals("{\"a\":1}", chunked.body)
        // A negative chunk size ends the body instead of throwing.
        assertEquals("", Lan.parseResponse("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n-5\r\nabc".toByteArray()).body)
    }

    @Test
    fun `a reply is whole by its length or last chunk, whether or not the server closes`() {
        assertFalse(Lan.isComplete("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n".toByteArray()))
        assertFalse(Lan.isComplete("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nabc".toByteArray()))
        assertTrue(Lan.isComplete("HTTP/1.1 200 OK\r\ncontent-length: 5\r\n\r\nabcde".toByteArray()))
        assertFalse(Lan.isComplete("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n".toByteArray()))
        assertTrue(Lan.isComplete("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n0\r\n\r\n".toByteArray()))
        // No length at all: only the server closing ends it.
        assertFalse(Lan.isComplete("HTTP/1.1 200 OK\r\n\r\nabc".toByteArray()))
    }

    @Test
    fun `SSDP replies give their headers and location host, other packets nothing`() {
        val reply = "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nLOCATION: http://192.168.1.44:49152/description.xml\r\n" +
            "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\nUSN: uuid:FF31F09E-1A5A-B0C1-7A8B-0F3C::urn\r\n\r\n"
        val headers = Lan.ssdpHeaders(reply)!!
        assertEquals("urn:schemas-upnp-org:device:MediaRenderer:1", headers["st"])
        assertEquals("192.168.1.44", Lan.locationHost(headers["location"]))
        assertNull(Lan.ssdpHeaders("NOTIFY * HTTP/1.1\r\nNT: upnp:rootdevice\r\n\r\n"))
    }

    @Test
    fun `the sweep covers the subnet, or the phone's slash 24 of a bigger one`() {
        val phone = Lan.toInt(InetAddress.getByName("10.1.2.3"))
        val big = Lan.sweepRange(phone, 16)
        assertEquals(254, big.size)
        assertEquals("10.1.2.1", Lan.toAddress(big.first()).hostAddress)
        assertEquals("10.1.2.254", Lan.toAddress(big.last()).hostAddress)
        val small = Lan.sweepRange(Lan.toInt(InetAddress.getByName("192.168.5.70")), 26)
        assertEquals(62, small.size)
        assertEquals("192.168.5.65", Lan.toAddress(small.first()).hostAddress)
    }

    @Test
    fun `a LinkPlay status names the device by its uuid, anything else is not one`() {
        val status = """{"uuid":"FF31F09E1A5AB0C17A8B0F3C","DeviceName":"Kitchen","project":"Muzo_Mini","firmware":"4.6.415145"}"""
        assertEquals("FF31F09E1A5AB0C17A8B0F3C" to "Kitchen", WiimController.parseStatus(status))
        assertNull(WiimController.parseStatus("""{"uuid":"abc"}"""))
        assertNull(WiimController.parseStatus("unknown command"))
        assertNull(WiimController.parseStatus("<html>router</html>"))
    }

    @Test
    fun `player status reads position, length and volume`() {
        val reply = """{"type":"0","ch":"0","mode":"10","loop":"0","status":"play","curpos":"61234","totlen":"240000",""" +
            """"Title":"48656c6c6f","vol":"37","mute":"0"}"""
        val status = WiimController.parsePlayer(reply)!!
        assertEquals("play", status.state)
        assertEquals(61_234L, status.positionMs)
        assertEquals(240_000L, status.durationMs)
        assertEquals(37, status.volume)
        assertNull(WiimController.parsePlayer("unknown command"))
    }

    @Test
    fun `the relay understands single byte ranges`() {
        assertEquals(0L to null, WiimPlayback.parseRange("bytes=0-"))
        assertEquals(100L to 199L, WiimPlayback.parseRange(" bytes=100-199"))
        assertNull(WiimPlayback.parseRange("bytes=-500"))
        assertNull(WiimPlayback.parseRange("bytes=0-1,5-9"))
        assertEquals("m4a", WiimPlayback.extensionFor("audio/mp4"))
        assertEquals("flac", WiimPlayback.extensionFor("audio/flac"))
    }
}
