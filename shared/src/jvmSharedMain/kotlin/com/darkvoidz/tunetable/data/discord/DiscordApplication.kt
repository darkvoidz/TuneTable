package com.darkvoidz.tunetable.data.discord

/**
 * TuneTable's own Discord application, shared by the phone and desktop presence.
 *
 * Discord reads more off this id than the code suggests. The local socket on
 * the desktop titles the activity with the application's registered name, some
 * Discord surfaces do the same for a gateway activity that carries it, and an
 * activity with no `large_image` shows the application's icon. Both come from
 * the developer portal entry, so the name there has to stay "TuneTable".
 *
 * The phone signs in through this application's OAuth2 page (see DiscordOAuth),
 * which needs Public Client on, the `discord-<id>:/authorize/callback` redirect
 * registered and the Social SDK enabled.
 *
 * Until 2.0 this was BitChord's application id, carried over with the code
 * TuneTable started from.
 */
object DiscordApplication {
    const val ID = "1582290230889680960"
}
