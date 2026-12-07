# TuneTable Desktop 2.0 beta 7 (Windows)

Panorama is now the default style, with a new Home and page animations, plus Spotify and Discord sign-in and an accent colour of None.

## Download
- **TuneTable-2.0-beta7-windows-x64-setup.exe**: the installer (recommended).
- **…-windows-x64.msi**: the same app as an .msi.
- **…-windows-x64-portable.zip**: no install. Unzip it and run `TuneTable.exe`.

The app isn't code-signed yet (signing is on its way), so Windows may stop it:
- If SmartScreen shows "Windows protected your PC", click **More info → Run anyway**.
- On PCs with **Smart App Control** turned on, Windows blocks unsigned apps with no way to run them. TuneTable will install there once it's signed.

## What's new
- **Panorama is the default style.** It's what a new install opens in. If you picked another style before, you keep it. You can change it in Settings → Appearance → Style.
- **Home in Panorama:** sections side by side that you scroll sideways, like the Library: your last song, recently played, quick picks and your shelves.
- **Page animations in Panorama:** pages swing in and out on a hinge, the Windows Phone "turnstile", one column after another.
- **Spotify and Discord sign-in** in Settings → Account and integrations. "Sign in with Spotify" opens a Chrome or Edge window to sign in; you can still paste an sp_dc token instead.
- **Accent colour: None** (Settings → Appearance → Accent colour, the first swatch): BitChord's plain look, a dark charcoal page with white highlights and a red liked heart.

## Fixes
- **Settings pages scroll:** Account and integrations and the other long pages now have a scroll bar and show everything.
- **TuneTable Connect:** the seek bar on your phone keeps moving while TuneTable on the PC is minimised, and the PC only sends updates while a phone is connected.

## Good to know
- TuneTable Connect needs the [TuneTable 2.0 beta 5](https://github.com/darkvoidz/TuneTable/releases/tag/v2.0-beta5) on your phone, on the same Wi-Fi. It's meant for your home Wi-Fi for now.
- The release lists a SHA-256 fingerprint for every file, and each file carries GitHub's build attestation, showing it was built from this repository's public code by GitHub.

TuneTable is based on BitChord, by its contributors. Made with the help of AI (Claude by Anthropic).
