# TuneTable Desktop 2.0 beta 5 (Windows)

A new full-window player, inspired by the Zune HD.

## Download
- **TuneTable-2.0-beta5-windows-x64-setup.exe**: the installer (recommended).
- **…-windows-x64.msi**: the same app as an .msi.
- **…-windows-x64-portable.zip**: no install. Unzip it and run `TuneTable.exe`.

The app isn't code-signed yet (signing is on its way), so Windows may stop it:
- If SmartScreen shows "Windows protected your PC", click **More info → Run anyway**.
- On PCs with **Smart App Control** turned on, Windows blocks unsigned apps with no way to run them. TuneTable will install there once it's signed.

## What's new
- **Full-art player:** the cover fills the whole window, with the song's name set large over it and the controls tucked into the bottom right. A thin progress bar (click to jump) and what's up next sit along the bottom.
- **Pick your player layout** from the buttons at the player's top right: **Full art**, **Cover** (the player as before) or **Turntable**. Also in Settings → Appearance.
- **Visualizer:** bars that move with the music along the bottom of the full-art player. Off by default; turn it on in Settings → Appearance → Visualizer.

## Good to know
- TuneTable Connect needs the [TuneTable 2.0 beta](https://github.com/darkvoidz/TuneTable/releases/tag/v2.0-beta2) on your phone, on the same Wi-Fi. It's meant for your home Wi-Fi for now.
- Closing the window keeps the music playing from the tray icon (near the clock, under **^**). To quit, right-click it → **Quit TuneTable**, or turn off **Settings → Keep playing when closed**.
- The release lists a SHA-256 fingerprint for every file, and each file carries GitHub's build attestation, showing it was built from this repository's public code by GitHub.

TuneTable is based on BitChord, by its contributors. Made with the help of AI (Claude by Anthropic).
