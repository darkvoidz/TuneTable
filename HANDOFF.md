# TuneTable — handoff notes

Paste this file (or its link) into a new session to carry on.

## About the user and how we work
- Not a coder: tests by installing APKs sent to them. Wants a **mockup before any design change**.
- Never push to `kushagrasinghx/BitChord` (upstream). Push to `main` only with the user's OK.
- The user runs releases: Actions → Release, tag `vX.Y.Z`, branch `main`. Release notes come from `docs/releases/<tag>.md` **on main**.
- Commit trailer:
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` and a `Claude-Session:` line.
- Only push after a build/test **actually succeeds** (check the exit code).

## Repo
- `darkvoidz/TuneTable`, a fork of BitChord. Package `com.darkvoidz.tunetable`. KMP: app, shared, sharedUi, tv, wearos.
- Branches:
  - `main` — released **v1.0.6** (code 7).
  - `turntable-2.0` — the 2.0 work; has everything from main.
  - `spin-down-and-share-card` — built on `turntable-2.0`: Turntable mode, the spin-down sleep timer and the Now spinning card. Not merged into 2.0 yet; merge only with the user's OK.
  - `release-1.0.7` — small fixes for the next update; so far the Neon output icon (three rings) and lyrics icon (quote marks). Fixes go on **both** this and 2.0.
- Website: GitHub Pages from `docs/` (`index.html`, `privacy.md`, `terms.md`, `_layouts`, `assets/site.css`) → darkvoidz.github.io/TuneTable.
- `ROADMAP.md` (2.0 branch): Next up = tidy up Home; Later = Record of the day, Worn sleeves, Mixtapes, Needle drop on the shelf.

## Building in a fresh cloud session
Nothing is preinstalled; this worked:
- SDK: download the command-line tools from dl.google.com into `/opt/android-sdk`, then `sdkmanager "platforms;android-36" "build-tools;36.0.0" "cmake;3.22.1" "platform-tools"`. The NDK installs itself on the first build. `local.properties`: `sdk.dir=/opt/android-sdk`.
- Oboe: `git clone --depth 1 --branch 1.11.0 https://github.com/google/oboe /opt/deps/oboe` (the GitHub archive download is blocked, git clone works).
- If Gradle says "Could not find ….jar" for files that do exist, it cached a failed download: run once with `--refresh-dependencies`.
- No release key here, so test builds are `:app:assembleDevBenchmark` (send `app-dev-arm64-v8a-benchmark.apk`). It installs next to the real app as **TuneTable Dev**, signed with that session's debug key — a build from a new session can't update it without uninstalling first.
- Undo the TEMP lines below before committing: delete the oboe line and set compileSdk back to 37.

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

Gotchas:
- `MainActivity.TuneTableApp` is at the JVM 64KB method limit. Keep new code in helper functions or `Isolated { }`.
- Material icons need their own import, e.g. `import androidx.compose.material.icons.rounded.HighQuality`.

## 2.0 so far (on turntable-2.0)
- Turntable player.
- Crate digging with three styles to try — Classic / Crate / Carousel, picker at the top. The **user hasn't picked one yet**.
- Record shelf (12 spines per shelf).
- Vinyl Sound + Lo-fi (0.9×; Classic has light reverb), the ☕ knob sheet (option B), earphone warning.
- Audio quality page.
- Switches by style:
  - Neon: outlined, no glow.
  - Deep: Deep's icon colours.
  - Others: gradient.
- 2.0 text translated into 19 languages.
- Latest test APK: **test10**.

## Turntable mode (spin-down-and-share-card)
- Settings → **Turntable** (its own card at the top) → **Turntable mode** switch. Under it: Record on the player, ☕ Lo-fi button, Vinyl Sound, Crate digging and Record shelf, Sleep timer ending, Now spinning card.
- Off: none of them show or sound (Vinyl Sound preset kept but silent; sleep timer offers only Fade out / Just stop; Share sends the link). Starts on for anyone who already had the record on the player.
- Code: `AppSettings.turntableOn` plus one setting per feature; read the combined flags (`turntableMode`, `lofiButtonShown`, `recordRoomShown`, `nowSpinningShown`), and `SleepTimer.ending()` for the timer.
- Spin-down: `PlaybackService.spinDownForSleep`, curve in `SleepTimer`; the player's record follows `PlatterSpeed`.
- Share card: `ui/player/NowSpinningCard.kt` (drawing) and `NowSpinningShareSheet.kt`.
- Vinyl Sound presets use the ☕ sheet's icons (`presetIcon` in `VinylQuickSheet.kt`).
- Latest test APK: **test12** (TuneTable Dev).

## Open items
- User testing test10: pick a crate style; report fixes.
- Tidy up Home (mockup first).
- Four parked ideas in ROADMAP.md.
- Merge `spin-down-and-share-card` into `turntable-2.0` once the user is happy with test12.
- Upstream BitChord: only a SECURITY.md change since 1.10.1 — nothing to bring in. Never press "Sync fork".
