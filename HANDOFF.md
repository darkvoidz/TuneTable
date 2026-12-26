# TuneTable — handoff notes

Paste this file (or its link) into a new session to carry on.

## About the user and how we work
- Not a coder: tests by installing APKs sent to them **in the chat** (they prefer that to GitHub
  builds). Wants a **mockup before any design change**.
- Never push to `kushagrasinghx/BitChord` (upstream). Never press "Sync fork". Push to `main` only
  with the user's explicit OK ("push it to main" / "merge it").
- The user runs releases: Actions → Release, tag `vX.Y.Z`, branch `main`. Release notes come from
  `docs/releases/<tag>.md` **on main**.
- Commit trailer:
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` and a `Claude-Session:` line.
- Only push after a build/test **actually succeeds** (check the exit code).
- The user sometimes works on the same branches from another session — fetch before pushing.
- Keep the user's email and personal details out of anything sent outside.

## Signing test APKs in a new session
Test APKs must be signed with the release key, or they won't install over the user's app.
The user attaches two files to the first message:
- `KEYSTORE_BASE64.txt` — the key as base64 text.
- `README-KEEP-SAFE.txt` — alias (`tunetable`) and the store/key passwords.

Set it up **outside the repo** (in the session's scratchpad), never commit or echo it:
1. `base64 -d KEYSTORE_BASE64.txt > <scratchpad>/release-key/tunetable-release.jks`
2. Write `keystore.properties` in the repo root (it is git-ignored; see
   `keystore.properties.example`): `storeFile=<that .jks path>`, `storePassword=…`,
   `keyAlias=tunetable`, `keyPassword=…`.
3. Copy it (and `local.properties`, if any) into worktrees when building there; remove after.
Real releases are signed by the Release workflow from the GitHub secrets `KEYSTORE_BASE64` /
`KEYSTORE_PASSWORD`, so they never need this.

## Repo
- `darkvoidz/TuneTable`, a fork of BitChord. Package `com.darkvoidz.tunetable`.
  KMP: app, shared, sharedUi, tv, wearos, and (on `desktop`) desktopApp.
- Branches:
  - `main` — **2.0** (code 30), released 16 Dec as v2.0 (latest; Release run 49818729308). main
    was merged with `-s ours` into the 2.0 line (merge 351307e6): its 1.0.x fixes were already
    copied into 2.0. Fixes for a 2.0.1 go on main (or a `release-2.0` branch); next code 31.
  - `turntable-2.0` — same code as main before the merge (a608dbbc); no longer needed for new work.
  - `release-1.0.9` — 1.0.10, frozen.
  - `desktop` — **TuneTable Desktop 2.0**, released 16 Dec as desktop-v2.0 (not "latest": the
    workflow passes --latest=false, and the phone's update check only reads phone releases).
    Windows files are unsigned: SignPath Foundation turned TuneTable down, and the user chose
    not to do a Microsoft Store release.
  - `test-shelf-crate` — where test builds 41–44 were made before the user approved them; all of
    it is now on turntable-2.0 (same tree as b8c283dd's parent). Can be deleted.
  - `desktop` — the Windows app (from 2.0): `desktopApp/`. Every push builds the Windows
    installer on GitHub (Actions → Desktop (Windows) → TuneTable-Windows).
    Desktop releases: Actions → Desktop (Windows) → Run workflow, branch `desktop`, version
    (e.g. 2.0-beta2), tick Publish. It publishes tag `desktop-v<version>` (a pre-release when
    the version has a "-") with notes from `docs/releases/desktop-v<version>.md` on desktop.
    The desktop's update check only looks at `desktop-v…` releases. This session can't push
    tags (git returns 403), so start releases that way (`gh api …/dispatches` works).
- Fixes go on **both** the current release branch (now release-1.0.9) and 2.0 (cherry-pick -x).
- The **TV app is kept as is** — the user wants to work on it later; don't clean it up.
- Website: GitHub Pages from `docs/` → darkvoidz.github.io/TuneTable.
- `ROADMAP.md` (2.0 branch): Next up and "Later in 2.0" ideas (incl. USB stick for the car, one
  play count across every client).

## Releasing
Phone stable (as done for 1.0.7 – 1.0.10):
1. On the release branch: bump `tunetableVersionCode`/`tunetableVersionName` in the root
   `build.gradle.kts`, write `docs/releases/vX.Y.Z.md`, build and test.
2. Put the branch on `main` (a fast-forward) — only when the user explicitly says so.
3. Actions → Release → tag `vX.Y.Z`, ref `main`, latest ticked. This session can start it:
   `gh api -X POST repos/darkvoidz/TuneTable/actions/workflows/android.yml/dispatches -f ref=main
   -f 'inputs[tag]=vX.Y.Z' -f 'inputs[ref]=main' -F 'inputs[latest]=true'` (1.0.10 was done so,
   at the user's request).

Phone 2.0 betas: on turntable-2.0, version `2.0-betaN`, notes `docs/releases/v2.0-betaN.md`
there, then dispatch with `-f ref=turntable-2.0 -f 'inputs[ref]=turntable-2.0'
-F 'inputs[latest]=false' -F 'inputs[prerelease]=true'` (the `prerelease` input exists only in
the workflow on turntable-2.0, so the run must use that branch's workflow).

Desktop: see the `desktop` branch notes above (workflow_dispatch with publish).

## Pending pull requests (on hold, the user's call)
- #3 SMB server discovery and #4 LinkPlay/WiiM output, by Taykun345.

## Building locally (this sandbox)
Add to `app/build.gradle.kts` (and `tv/build.gradle.kts` for the TV app), never commit:
- after the `UPDATE_APK_PREFIX` line:
  `externalNativeBuild { cmake { arguments += "-DFETCHCONTENT_SOURCE_DIR_OBOE=/opt/deps/oboe" } } // TEMP local build`
- `compileSdk = 36` (real value 37).

Then:
- `./gradlew --no-daemon -q :app:assembleProdRelease :app:testDevDebugUnitTest -x :app:checkProdReleaseAarMetadata -x checkDevDebugAarMetadata`
- Also `:shared:jvmTest`, `:sharedUi:jvmTest`, `:wearos:compileProdReleaseKotlin`.
- Universal APK: `app/build/outputs/apk/prod/release/app-prod-universal-release.apk`.
- `kotlin_module ... incompatible version` lines are harmless noise.
- Undo with `sed -i '/\/\/ TEMP local build$/d'` and set compileSdk back to 37.
- Desktop: `./gradlew :desktopApp:compileKotlin :desktopApp:test -Ptunetable.target=linux`
  (Maven sometimes answers 429 — retry). Run it on a virtual screen with `Xvfb :78` +
  `SKIKO_RENDER_API=SOFTWARE` and `./gradlew :desktopApp:run -Ptunetable.target=linux`.
- open.spotify.com and YouTube playback can't be reached from the sandbox.

Gotchas:
- **`MainActivity.TuneTableApp` is at the JVM 64KB method limit** ("Method too large"). Put new
  code in top-level helper functions/composables (see `RecordRoomRoute`, `LinkImportRoute`,
  `playRadioAs`, `SideBySideBarsInLandscape`).
- Anything a page draws under the top bar's row is blurred. To put a button there, lend it to the
  bar with `TopBarExtras.Lend { … }` (FrostedTopBar.kt).
- Material icons need their own import, e.g. `import androidx.compose.material.icons.rounded.HighQuality`.
- Desktop natives (`desktopApp/native/**`) use JNI names `Java_com_darkvoidz_tunetable_desktop_…`;
  keep them in step if a class moves. The desktop build ships trimmed ONNX Runtime and icon jars
  ("Slimming the packages" in `desktopApp/build.gradle.kts`).

## 2.0 so far (on turntable-2.0)
- Turntable mode (switch at the top of Settings): the record player, also in the landscape player;
  real scrubbing by turning the record; the ☕ knob sheet; spin-down sleep timer; the "Now
  spinning" share card (spinning record, with a link) whether Turntable mode is on or off.
- Vinyl Sound (presets Light / Classic / Worn / Lo-fi / Slowed / Custom; speeds 16⅔ 0.8×,
  33⅓ 0.91×, 45, 78 1.15×; Lo-fi 0.91×).
- Crate digging (sources For you / Made for vinyl / New releases / Your library / Your artists /
  Mixed, ↻, Sound row); two-column in landscape. Beta 2: bigger record (the crate uses its own
  bottom padding, `CRATE_BARS*` in RecordRoomRoute, instead of the lists' 210dp), the next three
  records standing in a taller crate with a hand-hole, a smooth flick (the sleeve carries on out
  and fades, the next rises from the crate), and the record slides out of each new sleeve
  (`peek` in SleeveWithRecord) after a flick. The user is happy with the size.
- Record shelf (beta 2): "flip bins" — your most played albums in two sideways bins, All time
  and This month (HorizontalPager, `FlipBin` in RecordRoom.kt, neighbours rotated/zIndexed);
  Jump back in opens the all-time bin on it, or gets its own row. **The user isn't convinced by
  the shelf as a concept** (it overlaps Replay's Top albums) — see Open items.
- Year story (REPLAY'26 on Home, ui/replay/year): the last card has **Save as a playlist** beside
  Share (`YearSaveBar`, `YearSave`; saveYearAsPlaylist in MainActivity, "Replay · 2026", top 100
  songs); turns to Saved with an Open note. Added because the year story never reaches the Replay
  page, where the only Save button was.
- Landscape: tabs and mini player side by side; album page sleeve-left, tracks-right.
- Home: Playlists chip with icons; Jump back in.
- Audio quality page; 2.0 text in 19 languages.

## Desktop (on `desktop`)
- BitChord's desktop app, renamed to TuneTable, Inter font, TuneTable icons.
- Styles (Settings → Appearance → Style): Subtle, **Graphite**, **Ambient**, Duotone, Deep, Glow.
  Neon was removed on desktop (a saved Neon becomes Subtle); the phone keeps Neon. Graphite and
  Ambient are desktop-only (`DesktopLook.Extra`; the shared `Accent.style` stays SUBTLE under
  them): Graphite = neutral greys, sidebar and player bar flush with hairlines
  (`DesktopLook.flush`); Ambient = page lit by the playing cover (DesktopAmbientTracker, eases
  900ms), white sidebar/top-bar icons (`DesktopChromeIcon`). A third, **Daylight** (light style),
  was approved in the mockup but not built: ~200 hard-coded white text colours to go through.
- Sidebar: icons tinted with the accent, no separate Search item (the search box is the way
  in), Local Music uses the music-note icon. Settings has a scroll bar (DesktopScrollbar).
- Listen Together and Last.fm hidden (`DesktopFeatures`). BitChord names renamed except the
  keyring id and the lyrics tag (see Open items).
- Security (3 Dec): module fetches follow the phone's sandbox (`DesktopModuleSandbox`, a copy of
  ModuleSandboxPolicy: HTTPS only, LAN only for self-hosted modules, never link-local, redirects
  checked, 8 MB cap; module code over HTTPS; a watchdog stops a module that never returns). The
  browser cookie import takes youtube.com and its subdomains only.
- **Desktop 2.0 beta 4** released 3 Dec (desktop-v2.0-beta4, pre-release, unsigned; run
  47096324903): Graphite/Ambient, Neon gone, sidebar, the security fixes. Notes explain
  SmartScreen and that Smart App Control blocks it until it's signed. The user chose to release
  unsigned because signing will take a while.
- **Desktop 2.0 beta 5** released 3 Dec (desktop-v2.0-beta5, pre-release, unsigned, run
  47128336663): the **full-art player** (DesktopFullArtPlayer.kt: cover fills the window, big
  lowercase title, small controls bottom right, progress bar, Up next) with Full art / Cover /
  Turntable chips, and a **visualizer** (DesktopVisualizer.kt: 2048-pt FFT on the audio thread,
  56 log-spaced bars, fed from DesktopAudioEngine.play() only while shown; setting off by
  default). The user hadn't tried it on Windows before release.
- After beta 5, on `desktop` (not released): an **audio output caption/button** in the full-art
  player (opens the shared Audio output sheet via the new public `PlayerOutputSheets` /
  `rememberPlayerOutputName` in sharedUi PlayerOutputSheets.kt — the user had noticed it
  missing), and a **small album cover beside the title** (Zune-like, the user's idea).
- **Panorama style (in progress, branch `desktop-panorama`, NOT on desktop yet):** a Zune-desktop
  style for the whole app. Mockups: full-art player artifact JWsP8wq7J8jiQ8EFC7u34Y; whole app
  artifact 9gwZr6L2GtzZYJj7VQnfzi (home, library, artist, album) — the user said "looks good".
  The user's rule: the player layout is set by the style, only in Settings — **Panorama = the
  full-art player; every other style = the regular player with the Turntable mode switch**. So
  the layout chips are gone from the player, the "Full-art player" setting is gone, Settings
  shows Visualizer only in Panorama and Turntable mode only outside it (turntable is off on
  Home/bar in Panorama). Built so far (commit on desktop-panorama, test build run 47157582672,
  version 2.0-panorama-test2, artifact "TuneTable-Windows" — the user downloads it from Actions;
  this sandbox can't download artifacts): `DesktopLook.Extra.PANORAMA`, `panorama`, `coverLit`
  (Ambient or Panorama: cover-lit page via DesktopAmbientTracker), flush chrome, near-black page;
  no sidebar — `DesktopPanoramaNav` under the top bar (home/explore/library 36sp, history/
  downloads/local music 17sp, search field, settings gear); the whole app in **Outfit**
  (composeResources/font/outfit_*.ttf, OFL in docs/licenses/Outfit-OFL.txt, NOTICE.md); faint
  huge section name behind the page (DesktopPageBackdrop `ghost`); artist name 112sp lowercase
  running off the banner; album/playlist titles 64sp lowercase; SectionTitle lowercase 27sp.
  Checked by running the app under Xvfb (style set in ~/.java/.userPrefs/<encoded node>/
  prefs.xml, key `tunetable_style.0`); YouTube is blocked here, so artist/album pages and the
  bar with a song were not seen. **Still to do:** the Library as side-by-side panorama sections
  (LibraryScreen lives in sharedUi, shared with the phone — needs a desktop-only layout or a
  slot), Home/Explore tabs as pivot words, the player bar's thin accent progress line, maybe the
  accent from the cover; then the user tests, then merge desktop-panorama into desktop and
  release beta 6. Later Panorama ideas: a font choice (Inter/Outfit/Nunito/Manrope/Windows).
- **Rust for desktop?** The user asked; advised against (loses the shared Kotlin code with the
  phone, NewPipe Extractor is Java-only, months to get back to today). Offered instead: work on
  memory/size/start-up in the current app. The user left it there.
- TuneTable look: Settings → Appearance → Style and Accent colour; floating
  rounded sidebar; player bar along the bottom (64dp, 16dp corners). A Windows 11 look is still to
  come (mockup approved earlier: Mica, Segoe UI, Windows accent).
- Two looks (Settings → Appearance → Look): TuneTable (styles, accent, rounded panels) and
  Windows 11 (Mica/Acrylic, Windows accent, system font, flat sidebar, full-width player).
- Windows 11 caption buttons drawn by the app (no WS_SYSMENU, so DWM draws none); one copy at a
  time (DesktopSingleInstance); trimmed ONNX/icon jars ("Slimming the packages").
- Connect works end to end: the PC is a RemoteSpeaker on the phone (PcSpeaker), pairing by code,
  "Connect a PC" / "Add a phone by address" for networks where discovery can't cross (the user's
  office: phone 192.168.29.x, PC behind a second router on 192.168.10.x — the PC can reach the
  phone, not the other way). Songs picked on either side play where the music is; the phone
  takes the PC's running order (NowPlaying.upNext); the phone's slider is the PC's volume.

## Connect phone to phone (approved 9 Dec, BUILT 9 Dec for beta 7; not yet tried on two phones)
The user wants TuneTable Connect between two Android phones, not only phone ↔ PC. Mockup
approved: artifact DQ3nA6Ktt7EjoD5AFM9rtN ("TuneTable Connect: phone to phone", 6 screens; the
decisions are on its sticky notes). The user will build it from their own working branch, from
these notes. Build on turntable-2.0; it goes out in a 2.0 phone beta.

**Why it is mostly there already:** every phone already runs a `ConnectServer`, sends beacons
as `ConnectDeviceKind.PHONE`, and obeys `TakeOver` / `Command` / `HandBack`, publishing
`NowPlaying` back (PhoneConnect.handle, takeOverHere, obey, publishLoop). `PcSpeaker` only
speaks those messages, so it can drive a second phone exactly as it drives a PC.
`PhoneConnect.refreshPeers` doesn't filter by kind, and phones already get a phone icon
(ad8eb12). Read with the code before changing anything.

Decisions (the user's words in brackets):
1. **Wording: one "Pair a device" row** ("pair a device instead of pair phone or pair pc, it's
   getting too crowded"). In `AudioOutputSheet.ConnectRows`, replace `ConnectByAddress`
   ("Connect a PC") with one **Pair a device** row (subtitle "A phone or PC with TuneTable").
   It opens one panel: the 4-digit code big (`server.showCode()`, 2 min), "Waiting for the
   other device · works for 2:00", New code / Done; under it a "Not listed on the other
   device?" box with this phone's address (today's `showConnectAddressCode` pair, folded in).
   Strings (sharedUi composeResources, all 19 languages): `connect_pair_prompt` → "Type the
   code shown on %1$s. To show one there: Audio output → Pair a device";
   `connect_pair_expired` → "…Show a new one on the other device."; `connect_add_pc` →
   "Pair a device"; `connect_add_pc_subtitle`, `connect_address_prompt` to match
   ("…There: Audio output → Pair a device → Connect by address…"). `PhoneConnect.refreshPeers`
   falls back to the name "PC" and kind DESKTOP: use the kind, and a neutral "Device" name.
   Desktop (`desktop` branch, DesktopConnectUi): "Pair a phone…" → "Pair a device…",
   "Add a phone by address" → "Connect by address", so both ends say the same.
2. **Audio pipeline moves to the player's ⋯ menu** ("we can shift the audio pipeline to the
   menu"). Remove `AudioPipelineRow` (and the `onOpenPipeline` param) from AudioOutputSheet;
   the sheet ends with the volume row. Add an "Audio pipeline" row (subtitle
   `audio_pipeline_subtitle`) to SongActionsMenu's player-only section, right under Sleep
   timer, opening the existing `AudioPipelineDialog` (`showAudioPipeline` lives in
   NowPlayingScreen; the menu is built in MainActivity, so plumb a callback/request through,
   and mind the 64KB `TuneTableApp` limit: helper functions). Landscape player too.
3. **Shared queue** ("I would prefer shared queue", "the queue should go through when changed
   on either, even with desktop"). **DONE (9 Dec)** — phone and shared code on
   `ccr-8464e246-tpuuwd` (on top of turntable-2.0), desktop on `ccr-8464e246-tpuuwd-desktop`
   (on top of desktop). Not yet tried on devices. How it works:
   - New message `QueueUpdate(queue, index)` (ConnectMessages): the device steering sends its
     running order after a queue edit (300 ms debounce, so adding an album is one message);
     the device playing takes it after the playing song without restarting it.
   - The device playing reports `NowPlaying.upNext` on a new song **and on every queue edit**;
     the device steering follows it, also on the same song (PcSpeaker.onStatus, DesktopQueue.
     followingRemote). Both use `spliceAfterPlaying` (shared, tested), which returns null when
     nothing differs, so edits don't echo back and forth; `agreedOrder` (phone) /
     `connectAgreedOrder` (desktop) stop a device sending back what it just took.
   - The whole queue travels with the music, up to `CONNECT_QUEUE_WINDOW` = 300 songs (was 50),
     so both really hold the same queue; the desktop's hand-over also sends 20 songs of history
     (was the entire queue, which could pass the 512 KB message cap).
   - Only YouTube songs travel (as before): a local/WebDAV song queued on one device drops out
     of the shared queue when the other's order is taken.
   - The PC now follows the phone's queue while the music is on the phone (it used to keep its
     own stale copy), so its Up next is the phone's.
   - Apps without this ignore `QueueUpdate` and keep working as before.
4. **Staying findable** ("should stay findable on the same network, once connected it
   shouldn't disappear, without draining the battery"). No switch (removed from the mockup).
   In `PhoneConnect.start`, discovery is wanted when `onScreen || sessions.isNotEmpty()`;
   add **"music is playing here"** (a StateFlow fed from the playback service's player).
   Keep the 30 s `DISCOVERY_LINGER_MS`. A connected session keeps it listed (already so).
   Also remember each paired device's last address (in `StoredConnectKeys`) and let
   `sessionFor` dial it when the device isn't beaconing, so a paired phone in the background
   can still be reached once it's playing/connected. Fully closed app = not findable; that is
   accepted (a service running all the time would drain the battery). Tell the user so in the
   notes.
5. **Phone B shows "Playing from <name>"** (screen 4): a bar at the top of B's player, "One
   shared queue · add songs from either phone", with **Send back**. Add
   `PhoneConnect.playingFrom: StateFlow<Peer?>`, set in `takeOverHere`, cleared when B picks
   another output, or the music leaves. Send back = B sends `TakeOver` (its queue, index,
   position) to A and pauses; A's `takeOverHere` already stops its speaker and plays.
   Phone A (screen 5) needs nothing new: mini player shows the device glyph + name, the
   notification/lock screen/volume buttons steer B (PcSpeaker as RemoteSpeaker). Check the
   output caption and Output list wording say the device's name, not "PC".
6. Tests: `shared/src/jvmTest/.../ConnectTest.kt` — pairing with both ends PHONE,
   `QueueUpdate` round-trip and sanitising. Then a test APK (signed with the release key, see
   above) on two phones: pair, play on B, skip/seek/volume from A, add to queue on A and on B,
   Send back, lock A's screen, put B in the background while playing, PC still works.
7. Security: phone-to-phone makes **Connect on public Wi-Fi** (Open items) more pressing —
   people will try it in cafés. Still before 2.0 stable.
- Later, not in this build: phone A typing another phone's address (today only a PC can dial
  by address); Wi-Fi Direct / Nearby for phones with no shared network.

## Apple Music playlist import (23 Dec, on main via PR #22; not in a release yet)
- Library → Add from link now takes **Apple Music playlist and album links** too
  (`shared/.../data/apple/AppleMusicImporter.kt`). It reads the public music.apple.com page's
  embedded JSON (`serialized-server-data`): no Apple account, token or key; nothing plays from
  Apple. A person's own playlist works once shared (Share → Copy link gives `pl.u-…`);
  `music.apple.com/library/…` links are private and refused. Songs are matched on YouTube Music
  with the Spotify path (`SpotifyImporter.resolveToSongs`), now also by album, length and explicit.
  If Apple's page lists fewer songs than its count, the dialog says how many weren't imported
  (186-song playlists were listed in full in testing).
- Decided against: Qtide-style FairPlay/DRM bridges and the web player's scraped token for sign-in.
  Full library import by sign-in would need MusicKit for Android + the user's own Apple Developer
  key ($99/yr) and a token server; not started.

## Hide AI music (built 19 Dec on `claude/elegant-rubin-oy5t4v`; merged into main 23 Dec; in 2.1 beta 3; not yet tried on a phone)
Idea 3 from the Metrolist comparison. Mockup approved: artifact Ghb2p8f1S4x9UKJgGffhBJ (screens 4–5;
screens 1–3 are Import, idea 2, still to build). The user chose to use AiSList.
- Settings › Content preferences › **Hide AI-generated music** (off by default), and while on:
  Community list (AiSList), YouTube Music's AI label, Hide in your own music too, Artists you
  kept / hid (tap to clear), About the list (opens github.com/Override92/AiSList).
- Core: `shared/.../data/ai/AiMusic.kt`. The list (CC BY-NC 4.0, so downloaded, not shipped):
  both the channel-id and @handle files from raw.githubusercontent.com, at most once a day, kept
  as sorted 64-bit hashes in `filesDir/ai/aislist.bin` (~180k entries, under 2 MB). Artists match
  by channel id, or by name as a handle (spaces/punctuation dropped, 5+ characters).
- YouTube's label: `Innertube.playerBadges` (ANDROID_MUSIC 9.49.51 `next` with a field mask; the
  badge links support.google.com/youtube/answer/15447836, as Metrolist reads it). Asked only
  for AutoPlay batches and Top Picks stations (`checkLabels`). **No song came back labelled from
  this sandbox (US, anonymous), not even The Velvet Sundown**, so it is untested against a real
  label; it may be region-limited.
- Hidden from: AutoPlay/radio (`loadAutoplayTracks`), Top Picks (`TopPicks.queue`), Home shelves
  (`homeShelvesShown`, Recently played excepted), Crate digging (`CrateSources.load`, the Library
  crate only with Hide in your own music). Search, playlists and likes: an "AI" tag in `SongRow`
  (`AiTag.kt`), or the row hidden with Hide in your own music. Playing a playlist still plays its
  AI songs.
- ⋯ menu: **Not AI** (keeps the artists, by id and name) / **Mark as AI**; saved in AppSettings
  string sets `ai_kept_artists` / `ai_marked_artists`, so they go into backups.
- Home cards now carry their artists (`ShelfItem.artists`) for this.
- Tests: `shared/src/jvmTest/.../data/ai/AiMusicTest.kt`.
- Next: Import (idea 2). Settled below.

## Import (built 23 Dec, same branch, not yet tried on a phone)

From the mockup (artifact Ghb2p8f1S4x9UKJgGffhBJ, screens 1-3). One page, `AppRoute.Import`
(`ui/screens/ImportPage.kt`), opened from Settings › Your data › Import and from the Library's
playlist card (renamed "Import"; the old "Add from link" dialog now opens from inside the page).

- **Links:** `SpotifyImportAlert` also takes Apple Music, Deezer and Tidal (`data/importer/PlaylistLinks.kt`,
  shared). Apple: catalogue API with the token from music.apple.com's own JS bundle. Deezer: its
  public API. Tidal: the embed page, which shows only the first 50 songs (the user is told).
  **Amazon Music was left out**: its pages give no song list to any client tried (desktop UA,
  Googlebot, facebookexternalhit). Checked live 23 Dec: Apple, Deezer, Tidal all worked.
- **Files:** `PlaylistFile.kt` reads CSV (Exportify, TuneMyMusic, Soundiiz, `,` `;` or tab), M3U/M3U8
  and plain text ("Artist - Title" lines, YouTube links). A YouTube link skips the search
  (`SpotifyImportTrack.videoId`, new); album and length now reach `TrackMatcher`.
- **Backups:** `BackupArchive` (zip / raw SQLite / JSON, by the first bytes) and
  `ForeignBackupReader` (shared): Metrolist/InnerTune/OuterTune, ViMusic, Kreate (old and v3
  profiles), SimpMusic, Prism (database only, not its JSON playlists), BitChord-family and
  TuneTable JSON. Table knowledge adapted from Metrolist's ForeignLibraryImport (GPL-3.0, credited
  in the file). Android reads the staged database with its own SQLite (`AndroidSqlDatabase` in
  `app/.../data/importer/LibraryImport.kt`); tests use sqlite-jdbc (jvmTest only).
- **Bringing it in** (`LibraryImport.apply`): playlists via `createPlaylistAndWait` (account when
  signed in, this device otherwise, same fallback as Add from link). **Liked songs: liked on the
  account AND gathered in a playlist "Liked from <app>"** (user's choice, 23 Dec); signed out, only
  the playlist. Plays go into Replay through `ListeningStats.importPlays`, which adds (never
  replaces) and remembers each play's key in `listening/imported-plays.bin`, so a second import
  adds nothing twice; plays under 30 s and older than the 36 kept months are skipped. TuneTable /
  BitChord months become their counted plays at the track's last listen. Saved albums and
  followed artists: signed in only, off by default.
- Tests: `shared/src/jvmTest/.../data/importer/` (readers, archive, files) and
  `app/src/test/.../LibraryImportTest.kt`.

## Material 3 Expressive layout (asked 26 Dec; not started)

A fourth layout beside TuneTable, Panorama and Minimal: Material 3 Expressive,
with blur and the accent colour. Planned order, as the person asked: first a
2.1 stable release with everything since 2.0, then this in the first beta after
it. Mockup before building, as with every design.

## BitChord check (26 Dec, up to v1.12)

Ported: note-only YouTube Music lyric lines are instrumental breaks; Connect
falls back to a free port. Not needed: "mix in the last quarter" (our planner
already never skips more than 12 s of music). Left for later: karaoke (offered
to port), smart track buffering (big and still changing), the Automix
planner rework (clashes with ours).

## Open items
- **Where we stopped (9 Dec):** Connect phone to phone is built (all of the plan above: Pair a
  device row and panel, Audio pipeline in the ⋯ menu, findable while playing + last address,
  Playing from bar with Send back, ConnectTest.twoPhonesPairAndSendTheMusicBack). Notes in
  docs/releases/v2.0-beta7.md; version not bumped yet. Desktop wording changed on `desktop`.
  Next: the user tries the test APK on two phones; Panorama profile picture: the user tried A (too much space) and B, then chose C:
  no History/picture on Panorama's main pages; the jump list (tap the big word) has "you",
  history and settings, and swings in word by word (PanoramaJumpList, jumpSwing). Earlier (3 Dec): the desktop
  Panorama test build 47157582672; their feedback on it, then the Library panorama.
- **Tab bar labels:** done (Settings → Appearance, off by default).
- **Before 2.0 stable — Connect on public Wi-Fi (the user's request):** Connect traffic is not
  encrypted, and the 4-digit pairing code can be brute-forced offline by anyone who recorded the
  pairing handshake on the same network (they then hold the pairing key and can steer playback).
  Fine at home, weak on public Wi-Fi. Fix: encrypt the session (e.g. TLS or a Noise-style
  handshake) and pair with a PAKE (e.g. SPAKE2) or a longer code / QR code. Also in ROADMAP.md.
- **Security review (3 Dec), fixed:** WebDAV origin match (1.0.10 + 2.0); Connect caps
  pre-pairing lines at 4 KB, messages at 512 KB, 8 handshakes at once, and keeps only YouTube
  video ids from a peer (`ConnectMessage.sanitized`, `isYouTubeId`) — on 2.0 and desktop;
  desktop module sandbox and cookie filter (above). Checked and fine: exported components, media
  session controller check, updater SHA-256 check, backup exclusions, phone module sandbox,
  Listen Together invite confirmation, sign-in WebViews.
- **Mini player:** 59dp on turntable-2.0 (cover 34dp, padding 7dp; was 71dp), in beta 2. The
  user picked "between A and B" from the mockup and confirmed 59dp is perfect. MiniPlayer.kt is
  identical on main, but the user decided: no 1.0.11 for it, it arrives with 2.0.
- **Record shelf rethink (the user's request):** they're not convinced by the shelf, since it
  shows the same "most played albums" as Replay. Ideas given so far: keep both and link them
  (rejected for now), or make the shelf **your collection** (saved/liked albums) so Replay =
  what you played, shelf = what you own. Mockups first. Shelf mockups: artifact
  SqhXy4ESS4mJnmALpgizEj (A wall display, B spines, C flip bin — chosen, D cube unit).
- **Reddit post for 2.0 beta 2:** written and sent (title "TuneTable 2.0 beta: my free,
  open-source YouTube Music app for Android now has a turntable you can play"; an AI disclaimer
  near the top; link to v2.0-beta2), plus a promo image (drawn, marked "Illustration"; the user
  was told to add real screenshots). Advice given: leave the desktop app out of this post, or
  mention it honestly (unsigned: SmartScreen warning; Smart App Control blocks it outright), and
  desktop beta 4 is now out.
- **Desktop fixes to do (from the user's testing):**
  1. Done: the Settings page scroll bar.
  2. Connect: after moving the music from the PC to the phone, the PC's seek bar stops moving,
     even when the next song starts. The other way round (phone → PC) it happens sometimes.
     Hand-off timing, the queue and song positions are otherwise right.
  3. The PC's outputs on the phone (approved: mockup A, "listed under the PC"): while the music
     is on the PC, its speakers/headphones are listed under it in the phone's output sheet; a tap
     switches. NowPlaying gains the outputs, Command gains a "pick output" action.
  5. Closing the window (X) doesn't quit: the music keeps playing. It's the "close to tray"
     setting, on by default, and the tray icon is easy to miss in Windows' hidden-icons area.
     Plan: X quits by default; keeping it running in the tray becomes an opt-in.
  6. Memory: ~700 MB on Windows. Ideas: -Xmx 512m → ~256-320m with eager uncommit, a smaller
     image cache, free covers/Skia surfaces while hidden or minimised, keep heavy parts (ONNX
     Automix analyser) unloaded until used. Measure on Windows before/after.
  7. Windows 11 look: changing the accent colour in Windows doesn't change TuneTable's until a
     restart (DesktopLook.applyAccent reads the registry once). Plan: follow it live (re-read
     when the window regains focus / Windows announces a colour change); a "restart to apply"
     prompt only as a fallback. The user suggested the prompt; live is preferred if it works.
  4. Experiment: offer the PC (and Cast devices) to Android's own output panel
     (MediaRoute2ProviderService). The user's phone is a OnePlus (OxygenOS panel), which may
     ignore app-provided routes — try it in a test build and keep it only if it shows up.
- **Code signing (Windows):** Smart App Control blocks the unsigned installer on the user's PC
  (no "Run anyway" there, unlike SmartScreen; the portable zip is blocked too).
  Prepared on desktop: `docs/code-signing.md` (policy page), `.signpath/artifact-configuration.xml`,
  and the workflow step (runs only when secret `SIGNPATH_API_TOKEN` and variables
  `SIGNPATH_ORGANIZATION_ID` / `SIGNPATH_PROJECT_SLUG` exist). Still to do: the policy page on
  main (user's OK), GitHub 2FA, apply to SignPath Foundation (application text was given in
  chat), then add the token/IDs. 3 Dec: the user is turning on GitHub 2FA (sent to
  github.com/settings/security; the GitHub phone app has no such setting). They haven't
  answered yet whether code-signing.md may go on main. SignPath's site is blocked
  from this sandbox, so the action inputs are from memory — check them against their docs.
- Desktop sign-in (on desktop, Windows build 46933985114, untested by the user): browsers listed
  with Windows' default first, a Continue button, waits on the profile lockfile. The user is
  signed in on the PC with a cookie pasted from Brave for now.
- **For 2.0 stable (the user's request):** rename the last two BitChord names on desktop, and say
  so in the 2.0 notes with a "back up first" line:
  - the keyring id (`"application" to "bitchord"` in DesktopAccounts.attributesFor): read the
    old id when the new one has nothing, save under the new id, so sign-ins carry over;
  - the lyrics tag `BITCHORD_LYRICS` (DesktopEmbeddedLyrics, and the phone's own copy): write
    `TUNETABLE_LYRICS`, keep reading the old one, so lyrics already in files still show.
- Point the next desktop beta's notes at the phone beta ("Connect needs TuneTable 2.0 beta on
  your phone", link to the newest phone beta, not v2.0-beta1, which may be deleted).
- Release pages: separate for now (phone `vX`, desktop `desktop-vX`). For 2.0 stable, maybe one
  shared page with APKs + Windows files (the Release workflow would also build Windows, and the
  desktop update check would also read `v…` releases). The user hasn't decided.
- Desktop 2.0 beta 1 is out (desktop-v2.0-beta1, pre-release). Its notes on GitHub lack the line
  "Connect needs the TuneTable 2.0 beta on your phone" — the user was asked to add it (this
  session can't edit releases); it's in docs/releases/desktop-v2.0-beta1.md on desktop.
- Replay ideas offered (mockups first, none chosen yet): "Play top songs" in order; month by
  month; new artists; compare with last period; Turntable share card. And YouTube Music data in
  Replay (roadmap item 6): Google Takeout import for the past + YT Music history to keep up;
  waiting on the user's OK for a mockup.
- User testing: 2.0 beta 2 on the phone, desktop beta 5 (full-art player), and the Panorama
  test build.
- Desktop: port the rest of TuneTable's features.
- Tidy up Home (mockup first); parked ideas in ROADMAP.md.
