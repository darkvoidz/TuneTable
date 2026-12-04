# TuneTable Desktop 2.0 beta 6 (Windows)

A new style, Panorama, inspired by the Zune desktop app, and a few fixes.

## Download
- **TuneTable-2.0-beta6-windows-x64-setup.exe**: the installer (recommended).
- **…-windows-x64.msi**: the same app as an .msi.
- **…-windows-x64-portable.zip**: no install. Unzip it and run `TuneTable.exe`.

The app isn't code-signed yet (signing is on its way), so Windows may stop it:
- If SmartScreen shows "Windows protected your PC", click **More info → Run anyway**.
- On PCs with **Smart App Control** turned on, Windows blocks unsigned apps with no way to run them. TuneTable will install there once it's signed.

## What's new
- **Panorama style** (Settings → Appearance → Style → Panorama): no sidebar. The sections are big words across the top (home, explore, library), the whole app is set in the Outfit font, artist and album names are huge and lowercase, and the page is lit by the playing song's cover.
- **The Library in Panorama** is one wide page you scroll sideways (the mouse wheel works): accent tiles for Liked music, Downloads, Local Music, Replay and New playlist, then your playlists, albums, artists, subscriptions and podcasts as covers with their names on them. Click a section's name to see all of it.
- **The player now goes with the style:** Panorama uses the full-art player (and the visualizer, in Settings → Appearance), every other style uses the regular player with Turntable mode. The layout buttons in the player are gone.
- **Full-art player:** a small album cover beside the song’s name, and a button showing where the sound comes out: click it to pick another output.

## Fixes
- **Closing the window now quits TuneTable.** To keep the music playing from the tray instead, turn on **Settings → Keep playing when closed** (with the tray icon on). If you had already changed that setting, your choice stays.
- **Windows 11 look:** changing the accent colour in Windows now shows in TuneTable as soon as you come back to it, without a restart.
- **TuneTable Connect:** while the music plays on your phone, the seek bar on the PC now moves along with it, instead of standing still.

## Good to know
- TuneTable Connect needs the [TuneTable 2.0 beta](https://github.com/darkvoidz/TuneTable/releases/tag/v2.0-beta2) on your phone, on the same Wi-Fi. It's meant for your home Wi-Fi for now.
- The release lists a SHA-256 fingerprint for every file, and each file carries GitHub's build attestation, showing it was built from this repository's public code by GitHub.

TuneTable is based on BitChord, by its contributors. Made with the help of AI (Claude by Anthropic).
