---
title: TuneTable privacy policy
---

# TuneTable privacy policy

_Last updated: 29 November 2026_

TuneTable is a free, open-source music player for Android. It is made by an
individual developer, has no ads, and has **no servers of its own**. This page
explains what the app keeps, where it sends things, and what you control.

## What stays on your phone

Your settings, library, listening history, downloads, playlists and the
accounts you sign in to are stored on your phone. Passwords, tokens and other
sign-in details are kept in Android's encrypted storage. On the few phones
where that isn't available, they're kept in storage only TuneTable can read.
Either way, they're left out of Android's own device backups.

TuneTable does not collect analytics, does not track you, and does not sell or
share your data with anyone.

## Services the app talks to

TuneTable connects directly from your phone to the services you use it with.
What each service receives is covered by that service's own privacy policy.

- **YouTube Music**, to search, browse and play music, and your Google account
  there if you sign in.
- **Spotify**, **Discord**, **Last.fm** and **ListenBrainz**, only if you sign
  in to them in the app.
- **Lyrics and artwork providers**, which receive the song you're playing so
  they can return its lyrics or artwork.
- **Sources and add-ons you add yourself** (for example a WebDAV or SMB server,
  or an add-on), which receive what they need to play your music.
- **Listen Together**, only when you start or join a party: the party server,
  run by the BitChord project, receives a nickname and what the party plays.
- **GitHub**, to check whether a new version of TuneTable is available.

## Google Drive backup

Google Drive backup is optional and off until you connect it in
Settings → Backup and Restore.

When you connect it, TuneTable asks Google only for access to its own
**app data folder** in your Drive (the `drive.appdata` permission). That folder
is hidden and separate: TuneTable cannot see, open or change any of your other
Drive files, and other apps cannot see TuneTable's folder.

What it stores there:

- your TuneTable settings, and
- your listening history, so it can be restored or combined across your
  devices.

The backup goes from your phone straight to your own Google Drive. It is never
sent to the developer or to anyone else. You can disconnect at any time in the
app, and you can delete the backup in Google Drive under
Settings → Manage apps → TuneTable → Delete hidden app data.

TuneTable's use of information received from Google APIs adheres to the
[Google API Services User Data Policy](https://developers.google.com/terms/api-services-user-data-policy),
including the Limited Use requirements.

## Removing your data

Uninstalling TuneTable removes everything it stored on your phone. Use the step
above to remove a Google Drive backup, and sign out of, or revoke access for,
any other service from that service's own account settings.

## Children

TuneTable is not directed at children under 13.

## Changes

If this policy changes, the new version will be published on this page with a
new date.

## Contact

Questions about privacy can be asked by opening an issue at
[github.com/darkvoidz/TuneTable/issues](https://github.com/darkvoidz/TuneTable/issues).
