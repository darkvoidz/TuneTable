package com.darkvoidz.tunetable.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DesktopSecretStoreTest {
    @Test
    fun windowsKeyIgnoresAttributeOrderButNotValues() {
        val a = DesktopSecretStore.windowsKey(mapOf("application" to "tunetable", "account" to "discord"))
        val b = DesktopSecretStore.windowsKey(linkedMapOf("account" to "discord", "application" to "tunetable"))
        val c = DesktopSecretStore.windowsKey(mapOf("application" to "tunetable", "account" to "abc"))
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertTrue(a.startsWith("secret_") && a.length == "secret_".length + 32)
    }
}
