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
  - `main` — **1.0.9** (code 10), put on main on 2 Dec with the user's OK. The user still has to
    run Actions → Release, tag `v1.0.9`, branch `main`, "latest" ticked (check it was done).
    1.0.9 has: colour code in the accent picker, "Receive beta updates" switch (Settings →
    Miscellaneous), the Cast popup badge ring, a clean-up, Node 24 workflows.
  - `release-1.0.9` — same as main now. Latest test APK: 1.0.9 test3.
  - `turntable-2.0` — the 2.0 work; has everything from main and release-1.0.9. Version code 20
    (2.0-beta), above every 1.0.x, so 2.0 builds install over them (not the other way round).
    Latest test APK: test39 (beta switch, Replay → "Save as a playlist").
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

## Releasing (as done for 1.0.7 and 1.0.8)
1. On the release branch: bump `tunetableVersionCode`/`tunetableVersionName` in the root
   `build.gradle.kts`, write `docs/releases/vX.Y.Z.md`, build and test.
2. Put the branch on `main` (a fast-forward) — only when the user explicitly says so.
3. The user runs Actions → Release → tag `vX.Y.Z`, branch `main`.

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
  Mixed, ↻, Sound row) and the Record shelf; both two-column in landscape.
- Landscape: tabs and mini player side by side; album page sleeve-left, tracks-right.
- Home: Playlists chip with icons; Jump back in.
- Audio quality page; 2.0 text in 19 languages.

## Desktop (on `desktop`)
- BitChord's desktop app, renamed to TuneTable, Inter font, TuneTable icons.
- TuneTable look: Settings → Appearance → Style (the phone's five) and Accent colour; floating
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

## Open items
- **Desktop fixes to do (from the user's testing):**
  1. The Settings page has no scroll bar.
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
- **Code signing (Windows):** Smart App Control blocks the unsigned installer on the user's PC.
  Prepared on desktop: `docs/code-signing.md` (policy page), `.signpath/artifact-configuration.xml`,
  and the workflow step (runs only when secret `SIGNPATH_API_TOKEN` and variables
  `SIGNPATH_ORGANIZATION_ID` / `SIGNPATH_PROJECT_SLUG` exist). Still to do: the policy page on
  main (user's OK), GitHub 2FA, apply to SignPath Foundation (application text was given in
  chat), then add the token/IDs. Reminder set for 3 Dec 10:00 IST. SignPath's site is blocked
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
- **Next: the phone 2.0 beta 1 release — the user wants it on 3 or 4 Dec.** To prepare:
  0. **Nothing goes on main for the beta** (the user's choice). The workflow and the notes live
     on turntable-2.0; the user runs Release with "Use workflow from: turntable-2.0" (the
     workflow reads the notes from the branch it runs from).
  1. Release workflow (`.github/workflows/android.yml`, on turntable-2.0): add a "pre-release" input
     (`gh release create … --prerelease`), so the beta isn't "latest" and 1.0.x users aren't
     offered it unless they turn on "Receive beta updates".
  2. On turntable-2.0: version name `2.0-beta1` (the workflow checks the tag matches the
     version), code 20 (next betas 21, 22…; 2.0 stable above them). Decide with the user which
     of the open desktop/Connect fixes should be in it first.
  3. Notes `docs/releases/v2.0-beta1.md` on turntable-2.0: Turntable mode, Vinyl Sound, Crate digging, Record shelf,
     landscape, Home, Audio quality, Connect (pairs with TuneTable Desktop 2.0 beta), Replay
     playlist, beta switch; how to install over 1.0.x; going back to 1.0.x means uninstalling.
  4. User runs Actions → Release: tag `v2.0-beta1`, ref `turntable-2.0`, latest unticked,
     pre-release ticked. Then point the desktop beta's notes at it.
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
- User testing: 2.0 test38 with the newest Windows build (Connect song sync, volume).
- Desktop: port the rest of TuneTable's features.
- Tidy up Home (mockup first); parked ideas in ROADMAP.md.
