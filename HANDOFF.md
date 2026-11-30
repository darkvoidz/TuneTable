# TuneTable — handoff notes

Paste this file (or its link) into a new session to carry on.

## About the user and how we work
- Not a coder: tests by installing APKs sent to them. Wants a **mockup before any design change**.
- Never push to `kushagrasinghx/BitChord` (upstream). Never press "Sync fork". Push to `main` only with the user's OK.
- The user runs releases: Actions → Release, tag `vX.Y.Z`, branch `main`. Release notes come from `docs/releases/<tag>.md` **on main**.
- Commit trailer:
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` and a `Claude-Session:` line.
- Only push after a build/test **actually succeeds** (check the exit code).
- The user sometimes works on the same branches from another session — fetch before pushing.

## Repo
- `darkvoidz/TuneTable`, a fork of BitChord. Package `com.darkvoidz.tunetable`. KMP: app, shared, sharedUi, tv, wearos.
- Branches:
  - `main` — **v1.0.7** (code 8), merged; the user runs the Release workflow.
  - `release-1.0.7` — what 1.0.7 was released from (same as main).
  - `release-1.0.8` — fixes for the next update. So far: Add from link at the top of the full Playlists page. Version not bumped yet; no notes yet.
  - `turntable-2.0` — the 2.0 work; has everything from main and from release-1.0.7.
- Fixes go on **both** the current release branch (now release-1.0.8) and 2.0.
- Website: GitHub Pages from `docs/` → darkvoidz.github.io/TuneTable.
- `ROADMAP.md` (2.0 branch): Next up = tidy up Home; parked ideas listed there.

## Releasing (as done for 1.0.7)
1. On the release branch: bump `tunetableVersionCode`/`tunetableVersionName` in the root `build.gradle.kts`, write `docs/releases/vX.Y.Z.md`, build and test.
2. Put the branch on `main` (a fast-forward) — only when the user explicitly says so ("push it to main"); the safety check blocks it otherwise.
3. The user runs Actions → Release → tag `vX.Y.Z`, branch `main`.

## Pending pull requests (on hold, the user's call)
- #3 SMB server discovery and #4 LinkPlay/WiiM output, by Taykun345. Only string-file clashes with today's code. #3 looked reasonable (needs build, safety review, method-size check); #4 is large and untested on hardware.

1.0.7 contains: Add from link (Spotify playlists/albums without a Spotify login, YouTube Music/YouTube playlists and albums), landscape album page (sleeve left, tracks right, Play/Shuffle/+ in the top bar via `TopBarExtras`), Home hides videos and plays audio by default, the player's heart level with the title, Neon output/lyrics icons, and a build fix.

## Building locally (this sandbox)
Add to `app/build.gradle.kts`, never commit:
- after the `UPDATE_APK_PREFIX` line:
  `externalNativeBuild { cmake { arguments += "-DFETCHCONTENT_SOURCE_DIR_OBOE=/opt/deps/oboe" } } // TEMP local build`
- `compileSdk = 36` (real value 37).

Then:
- `./gradlew --no-daemon -q :app:assembleProdRelease -x :app:checkProdReleaseAarMetadata`
- Tests: `:app:testDevDebugUnitTest -x checkDevDebugAarMetadata`, `:sharedUi:jvmTest`, `:shared:jvmTest`.
- `kotlin_module ... incompatible version` lines are harmless noise.
- Undo with `sed -i '/\/\/ TEMP local build$/d'` and set compileSdk back to 37.
- `local.properties` and `keystore.properties` live in the main checkout; copy them into worktrees and remove after.
- open.spotify.com can't be reached from the sandbox: Spotify parsing is covered by `SpotifyLibraryTest`, the fetch only on the phone.

Gotchas:
- **`MainActivity.TuneTableApp` is at the JVM 64KB method limit** ("Method too large"). Every new val/lambda in it counts. Put new code in top-level helper functions/composables (see `RecordRoomRoute`, `LinkImportRoute`, `playRadioAs`, `SideBySideBarsInLandscape`).
- Anything a page draws under the top bar's row is blurred. To put a button there, lend it to the bar with `TopBarExtras.Lend { … }` (FrostedTopBar.kt).
- Material icons need their own import, e.g. `import androidx.compose.material.icons.rounded.HighQuality`.

## 2.0 so far (on turntable-2.0)
- Turntable player, the ☕ knob sheet, Vinyl Sound (rebuilt engine; presets Light / Classic / Worn / Lo-fi / Slowed / Custom; speeds 16⅔ 0.8×, 33⅓ 0.91×, 45, 78 1.15×; Lo-fi 0.91×). Turning Vinyl Sound off and on brings back the preset that was on.
- Turntable switch at the top of Settings, sleep timer spin-down, Now spinning share card (merged from the user's own branch).
- Crate digging: one style (Classic), heart / Play / shuffle, sleeve opens the album; source chips For you / Made for vinyl / New releases / Your library / Your artists / Mixed with ↻; "Made for vinyl" follows the Vinyl Sound preset and has a Sound row; "Dig for new records" at the end; one-time Vinyl Sound hint.
- Record shelf (12 spines per shelf).
- Landscape: tabs and mini player side by side in one row (scrolling doesn't fold them); Crate digging and Your shelf two-column; album page as in 1.0.7.
- Audio quality page; style-aware switches.
- 2.0 text translated into 19 languages.
- Latest test APK: **test22**.

## Open items
- User testing test22 and 1.0.8 test1.
- 1.0.7 released from main (the user runs the workflow).
- Tidy up Home (mockup first).
- Parked ideas in ROADMAP.md.
