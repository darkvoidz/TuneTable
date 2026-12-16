# TuneTable Desktop 2.0 (Windows)

TuneTable Desktop 2.0, alongside TuneTable 2.0 for Android: encrypted TuneTable Connect, Discord status without your account token, and a Panorama that fills a big screen.

## Download
- **TuneTable-2.0-windows-x64-setup.exe**: the installer (recommended).
- **…-windows-x64.msi**: the same app as an .msi.
- **…-windows-x64-portable.zip**: no install. Unzip it and run `TuneTable.exe`.

Installing over a 2.0 beta keeps your settings and your YouTube Music sign-in.

The app isn't code-signed, so Windows may stop it:
- If SmartScreen shows "Windows protected your PC", click **More info → Run anyway**.
- On PCs with **Smart App Control** turned on, Windows blocks unsigned apps and offers no way to run them; use the phone app there, or turn Smart App Control off.

## What's new since beta 8
- **TuneTable Connect is encrypted** end to end, and pairing can't be cracked from a recording of it. Pair your phone again once: pairings from a beta don't carry over. Your phone needs [TuneTable 2.0](https://github.com/darkvoidz/TuneTable/releases/tag/v2.0).
- **Play on** has **Pair a device…** and **Connect by address…**, as on the phone, and a phone with an older TuneTable shows as **Needs an update** instead of not showing at all.
- **Discord status without your account token:** Settings → Integrations → **Connect with Discord** opens Discord's own **Authorize** page in your browser. TuneTable only gets permission to show what you're listening to, and you can remove it any time in Discord → Settings → Authorized Apps. The old token sign-in is gone, so connect once more. Sharing through the Discord app on the same PC still needs no sign-in.
- **Panorama grows with the window:** on a big screen, the words, covers and text are drawn larger together, so the pages fill the screen instead of its top half. A normal-sized window looks the same as before.

## Fixes
- **Sign-ins are encrypted on Windows:** your YouTube Music sign-in and the Discord connection are sealed for your Windows user, so other users and apps copying TuneTable's settings can't read them. A YouTube Music sign-in from a beta moves over by itself, and Discord stays connected after a restart.
- The last **BitChord** names are gone, and songs tagged before the rename keep their word-by-word lyrics.

## Good to know
- The release lists a SHA-256 fingerprint for every file, and each file carries GitHub's build attestation, showing it was built from this repository's public code by GitHub.

TuneTable is based on BitChord, by its contributors. Made with the help of AI (Claude by Anthropic).
