package com.darkvoidz.tunetable.data.discord

import org.junit.Assert.assertEquals
import org.junit.Test

class DiscordOAuthTest {
    @Test
    fun `PKCE challenge matches RFC 7636's worked example`() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            DiscordOAuthApi.challengeOf("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun `redirect is TuneTable's own app`() {
        assertEquals("discord-1582290230889680960:/authorize/callback", DiscordOAuth.REDIRECT_URI)
    }
}
