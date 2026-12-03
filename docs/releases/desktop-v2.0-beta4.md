# TuneTable Desktop 2.0 beta 4 (Windows)

Two new styles, a tidier sidebar, and security fixes.

## Download
- **TuneTable-2.0-beta4-windows-x64-setup.exe**: the installer (recommended).
- **…-windows-x64.msi**: the same app as an .msi.
- **…-windows-x64-portable.zip**: no install. Unzip it and run `TuneTable.exe`.

The app isn't code-signed yet (signing is on its way), so Windows may stop it:
- If SmartScreen shows "Windows protected your PC", click **More info → Run anyway**.
- On PCs with **Smart App Control** turned on, Windows blocks unsigned apps with no way to run them. TuneTable will install there once it's signed.

## What's new
- **Two new styles** (Settings → Appearance → Style):
  - **Graphite:** calm neutral greys, with the sidebar and player bar sitting flush against the window.
  - **Ambient:** the page is lit by the colours of the cover that's playing, and changes gently with each song.
- **The Neon style is gone** from the desktop app. If you were using it, you're moved to Subtle.
- **Sidebar:** the icons take your accent colour, Search is reached from the search box, and Local Music has a music-note icon.

## Security
- **Addons** can only download over HTTPS, can't reach your local network (unless the addon is one you host yourself there), have each redirect checked, and can download at most 8 MB at a time. An addon that never answers is stopped.
- **Signing in from a browser** only takes your YouTube cookies, nothing from other sites.
- **TuneTable Connect** turns away devices that send oversized messages before pairing, and a paired phone can only send YouTube songs.

## Good to know
- TuneTable Connect needs the [TuneTable 2.0 beta](https://github.com/darkvoidz/TuneTable/releases/tag/v2.0-beta2) on your phone, on the same Wi-Fi. It's meant for your home Wi-Fi for now.
- Closing the window keeps the music playing from the tray icon (near the clock, under **^**). To quit, right-click it → **Quit TuneTable**, or turn off **Settings → Keep playing when closed**.
- The release lists a SHA-256 fingerprint for every file, and each file carries GitHub's build attestation, showing it was built from this repository's public code by GitHub.

TuneTable is based on BitChord, by its contributors. Made with the help of AI (Claude by Anthropic).
