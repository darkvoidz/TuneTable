package com.darkvoidz.tunetable.auth

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.darkvoidz.tunetable.MainActivity
import com.darkvoidz.tunetable.data.discord.DiscordOAuth

/**
 * Where Discord's Authorize screen sends the user back to. It hands the link to
 * [DiscordOAuth], which finishes the sign-in on its own, then brings TuneTable
 * back to the front — on the Discord page the user started from — and closes.
 * It draws nothing.
 */
class DiscordAuthActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.let(DiscordOAuth::handleRedirect)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}
