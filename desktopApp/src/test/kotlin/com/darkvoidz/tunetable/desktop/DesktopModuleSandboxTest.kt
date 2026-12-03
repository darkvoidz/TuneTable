package com.darkvoidz.tunetable.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopModuleSandboxTest {
    private val remote = "https://modules.example.com/spine/"

    @Test
    fun aRemoteModuleReachesOnlyTheInternetOverHttps() {
        assertTrue(DesktopModuleSandbox.allowsDestination("https://api.example.org/search", remote))
        assertFalse(DesktopModuleSandbox.allowsDestination("http://api.example.org/search", remote))
        assertFalse(DesktopModuleSandbox.allowsDestination("http://192.168.1.1/admin", remote))
        assertFalse(DesktopModuleSandbox.allowsDestination("https://127.0.0.1:8080/", remote))
        assertFalse(DesktopModuleSandbox.allowsDestination("http://localhost:3000/", remote))
        assertFalse(DesktopModuleSandbox.allowsDestination("http://169.254.169.254/latest/meta-data", remote))
        assertFalse(DesktopModuleSandbox.allowsDestination("file:///C:/Windows/win.ini", remote))
    }

    @Test
    fun aSelfHostedModuleKeepsItsNetworkButNeverLinkLocal() {
        val local = "http://192.168.1.20:8080/modules/"
        assertTrue(DesktopModuleSandbox.allowsDestination("http://192.168.1.20:8080/api", local))
        assertTrue(DesktopModuleSandbox.allowsDestination("http://10.0.0.5/api", local))
        assertFalse(DesktopModuleSandbox.allowsDestination("http://169.254.169.254/", local))
    }

    @Test
    fun modulesDownloadOverHttpsUnlessSelfHosted() {
        assertTrue(DesktopModuleSandbox.allowsModuleDownload("https://modules.example.com/index.json"))
        assertFalse(DesktopModuleSandbox.allowsModuleDownload("http://modules.example.com/index.json"))
        assertTrue(DesktopModuleSandbox.allowsModuleDownload("http://localhost:8080/index.json"))
    }

    @Test
    fun aNameThatResolvesToTheHomeNetworkIsRefusedForARemoteModule() {
        val dns = DesktopSandboxDns(allowPrivate = false) { listOf(java.net.InetAddress.getByName("192.168.0.10")) }
        assertTrue(runCatching { dns.lookup("rebind.example.com") }.isFailure)
    }
}
