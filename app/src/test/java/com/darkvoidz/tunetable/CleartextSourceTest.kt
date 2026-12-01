package com.darkvoidz.tunetable

import com.darkvoidz.tunetable.data.sources.addon.cleartextAddonRefusal
import com.darkvoidz.tunetable.data.webdav.WebDavConfig
import com.darkvoidz.tunetable.net.Lan
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CleartextSourceTest {

    @Test
    fun `release builds refuse plain-HTTP addons with an actionable message`() {
        val refusal = cleartextAddonRefusal("http://192.168.1.10:8080", cleartextAllowed = false)
        assertNotNull(refusal)
        assertNotNull(refusal!!.contains("HTTPS"))
        assertNull(cleartextAddonRefusal("https://addon.example", cleartextAllowed = false))
    }

    @Test
    fun `debug builds still allow local HTTP addon development`() {
        assertNull(cleartextAddonRefusal("http://127.0.0.1:8080", cleartextAllowed = true))
    }

    @Test
    fun `release builds refuse plain-HTTP WebDAV`() {
        val refusal = WebDavConfig.cleartextRefusal("http://dav.local", cleartextAllowed = false)
        assertNotNull(refusal)
        assertNull(WebDavConfig.cleartextRefusal("https://dav.example", cleartextAllowed = false))
        assertNull(WebDavConfig.cleartextRefusal("http://dav.local", cleartextAllowed = true))
    }

    @Test
    fun `the app as a whole still refuses cleartext`() {
        val manifest = listOf("app/src/main/AndroidManifest.xml", "src/main/AndroidManifest.xml")
            .map(::File).first { it.exists() }.readText()
        assertTrue(manifest.contains("android:usesCleartextTraffic=\"false\""))
    }

    /**
     * The one exception: [Lan.get], for speakers and NAS boxes that speak
     * nothing but plain HTTP. It must never reach past the local network.
     */
    @Test
    fun `the LAN client refuses anything not on the local network`() {
        listOf("1.1.1.1", "127.0.0.1", "2606:4700::1111").forEach { host ->
            val refused = runCatching { Lan.get(host, 80, "/", tls = false) }.exceptionOrNull()
            assertTrue(host, refused is IllegalArgumentException)
        }
        // A name could resolve anywhere, so it is refused unresolved.
        assertTrue(!Lan.isPrivate("speaker.local"))
    }
}
