# TuneTable Desktop 2.0 beta 8 (Windows)

A new TuneTable layout with its own Home, pages and Now playing, animations throughout, and one shared queue with your phone over TuneTable Connect.

## Download
- **TuneTable-2.0-beta8-windows-x64-setup.exe**: the installer (recommended).
- **…-windows-x64.msi**: the same app as an .msi.
- **…-windows-x64-portable.zip**: no install. Unzip it and run `TuneTable.exe`.

The app isn't code-signed yet (signing is on its way), so Windows may stop it:
- If SmartScreen shows "Windows protected your PC", click **More info → Run anyway**.
- On PCs with **Smart App Control** turned on, Windows blocks unsigned apps with no way to run them. TuneTable will install there once it's signed.

## What's new
- **Three layouts:** Settings → Appearance → **Layout** picks TuneTable, Panorama or Windows 11. Panorama stays the default. **Theme** (Subtle, Duotone, Deep, Glow, Neon, Graphite, Ambient) styles the TuneTable layout, and **Accent colour** works in all three.
- **The TuneTable layout:** a sidebar with your sections, a right rail with what's playing and what's up next, and a player bar across the foot.
  - **Home:** a big greeting, a Jump back in card, your top artists, Recently played, then quick picks and your shelves.
  - **Explore:** a tab for each of YouTube's groups, with the categories as big colour posters.
  - **Library:** chips for each shelf plus Downloads and Local Music, and a grid led by a large Liked Music card.
  - **Playlist, album, artist and search pages** to match, and **Ctrl K** goes to search from anywhere.
- **New Now playing** in the TuneTable and Windows 11 layouts: karaoke lyrics beside a big cover, Up next as a shelf of covers, and in Turntable mode a spinning record whose tonearm lifts when paused.
- **Animations:** pages slide, cards rise in and lift when you point at them, the player grows out of the player bar's cover, the next song crossfades, lyrics glide to the sung line, and the like heart pops. Turn them off in Settings → Appearance → **Animations**.
- **One shared queue with your phone:** while your phone steers this PC, or the music is on your phone, Play next, Add to queue, removing and reordering on either side change the same queue on both, and the whole queue goes along when the music moves.
- **Spotify playlists in the Library:** signed in to Spotify, your playlists (Liked Songs first) join the Library, and each opens with its songs matched to YouTube Music.

## Fixes
- **Smoother on more PCs:** the window is only see-through when TuneTable starts in the Windows 11 look, and the frosted glass is drawn from a smaller copy of the page, both of which cost less every frame.
- **Panorama's playlists** no longer list Liked music twice.

## Good to know
- TuneTable Connect needs the [TuneTable 2.0 beta 6](https://github.com/darkvoidz/TuneTable/releases/tag/v2.0-beta6) on your phone for the shared queue, on the same Wi-Fi. Older phone apps still connect but keep their own queue. It's meant for your home Wi-Fi for now.
- The release lists a SHA-256 fingerprint for every file, and each file carries GitHub's build attestation, showing it was built from this repository's public code by GitHub.

TuneTable is based on BitChord, by its contributors. Made with the help of AI (Claude by Anthropic).
