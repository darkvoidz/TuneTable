# TuneTable roadmap

## Next up

- **Connect phone to phone (approved 9 Dec, next phone beta)** — Connect between two Android
  phones. The shared queue is done (beta 6). Still to build: one "Pair a device" row,
  "Playing from…" with Send back, findable while open or playing, Audio pipeline moved to the
  player's ⋯ menu. Plan in HANDOFF.md.
- **Tab bar labels, as an option (next phone beta, the user's request)** — the tab bar shows
  icons only. Add a setting to show the names (Home, Explore, Radio, Library, Search) under
  the icons; icons only stays the default. Mockup first.
- **Tidy up Home** — the page has grown busy. Review its layout (greeting,
  filters, Your playlists, Recently played, Top picks, the Crate and Shelf
  cards, the feed's shelves) and mock up a cleaner version first. Include a Spotify-style row
  of your most-played artists (YouTube's feed sends none; Panorama already has one).

## Before 2.0 stable

- **Connect on public Wi-Fi** — encrypt Connect's traffic and make pairing safe against
  someone recording it on the same network (today the 4-digit code can be worked out
  afterwards from a recorded pairing). Fine at home; needed before 2.0 stable.
- **Rename the last BitChord names** on desktop (keyring id, lyrics tag), with a "back up
  first" line in the notes.
- **Rethink the Record shelf** — today it shows your most played albums, which Replay's Top
  albums already does. One idea: make it your collection (saved/liked albums) instead.
  Mockups first.
- **Code-sign the Windows app** (SignPath Foundation), so Smart App Control stops blocking it.

Ideas for after the current 2.0 features are finished. Each gets a detailed
mockup before it is built.

## Later

- **Our own Listen Together server** — Listen Together is hidden in TuneTable today because
  it ships with no party server. BitChord's server is open source (GPL-3, `backend/` in
  BitChord: Go, no database, parties in memory) and is what the app's code was written for.
  Plan: copy it into a `server/` folder renamed to TuneTable (keep the credit), run its tests,
  host it free on Render (sleeps after ~15 idle minutes, so the first party can take a minute)
  or always-on on an Oracle Cloud free VM (needs a card and a domain; BitChord's
  `deploy/setup.sh` does the setup) or a ~€4/month VPS. Then put its address in the
  `LISTEN_TOGETHER_SERVER` GitHub secret and Listen Together turns on in the next build. The
  same server can take over the live listener count (Presence.kt still points at BitChord).
  Invites on a custom server use `tunetable://party/CODE` links, which the app already opens.
- **Our own addon sign-in server (only if needed)** — addons that require BitChord sign-in no
  longer work (since beta 6 the app has no sign-in server by default). A TuneTable one (e.g. a
  free Cloudflare Worker: `/v1/challenge`, `/v1/attest` checking the phone's key attestation)
  would only help addons that choose to trust TuneTable's key, so only worth it for an addon
  we make ourselves.

## Later in 2.0

1. **Record of the day** — a Home card with one album from your history to
   rediscover, on a slowly turning record. Changes once a day.
2. **Worn sleeves** — on the Record shelf, the most-played albums look loved:
   softened corners, a ring worn into the sleeve, a "played 120×" sticker.
3. **Mixtapes** — turn a playlist into a cassette with a hand-written label.
   Plays like the playlist; shows as a tape on Home and in the Library.
4. **Needle drop on the shelf** — long-press an album spine on the Record
   shelf and drag it onto a turntable at the bottom of the screen to play it.
5. **Music for the car, on a USB stick** — copy songs, albums or playlists
   onto a USB memory stick (from the phone with a USB-OTG adapter, or from
   the PC) in a form car radios play: MP3s with their titles, artists and
   cover art, a folder per playlist or album, plain file names. Plug the
   stick into the car and the radio plays them. Mockup first.
6. **One play count across every client** — plays made in TuneTable, the PC
   app, YouTube Music itself and other clients all land in one shared
   history, so Replay, Your shelf and recommendations see everything you
   listen to, whichever app played it. Open questions: whether YouTube
   Music's own history can be the meeting point (each client reporting its
   plays there), or a sync between TuneTable's apps first; how other
   clients could join in. To be worked out together; nothing built yet.
7. **Podcast mode** — a player made for talk instead of music when a podcast
   episode plays (the app already finds and plays YouTube Music podcasts).
   Ideas to choose from: remembers where you stopped in every episode;
   playback speed (0.8×–2×); skip back 15 s / forward 30 s instead of
   previous/next; skip silences; a sleep timer at the end of the episode;
   chapters from the description; "Continue listening" on Home; no Vinyl
   Sound, crossfade or Automix on speech. YouTube Music itself has resume,
   speed, ~10 s skips, Continue listening and Episodes for later (which can
   sync from the account); the extras would be skip silences, chapters and the
   end-of-episode timer. To shape together, mockup first.

## Done (on `spin-down-and-share-card`, waiting to be merged into 2.0)

- **Turntable mode** — one switch at the top of Settings for everything vinyl.
- **Spin-down sleep timer** — the record winds down when the timer ends.
- **"Now spinning" share card** — style A, the record sliding out of its sleeve.
