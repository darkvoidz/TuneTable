---
title: Code signing policy
---

# Code signing policy

TuneTable for Windows is signed so that Windows (SmartScreen and Smart App Control) can check
that the installer really comes from this project and hasn't been changed.

**Free code signing provided by [SignPath.io](https://about.signpath.io), certificate by
[SignPath Foundation](https://signpath.org).**

## What gets signed
Only the Windows files built from this repository's source by its GitHub Actions workflow
(`.github/workflows/desktop-windows.yml`) on GitHub's own runners:
- the installer (`TuneTable-<version>-windows-x64-setup.exe`) and the `.msi`
- `TuneTable.exe` and the project's own DLLs inside the portable `.zip`

Nothing built on a personal computer is signed. Every signed release is published on
[GitHub Releases](https://github.com/darkvoidz/TuneTable/releases), with its source code
at the release's tag.

## Team roles
- **Committers and reviewers:** [darkvoidz](https://github.com/darkvoidz). Changes from
  other people come in as pull requests and are reviewed before they're merged.
- **Approvers:** [darkvoidz](https://github.com/darkvoidz) approves each signing request.

Everyone with these roles uses multi-factor authentication on GitHub and SignPath.

## Privacy
TuneTable only connects to other services when you use a feature that needs them (for
example, YouTube Music to search and play music). See the
[privacy policy](privacy.html) for what the app sends, where, and what you control.

## Based on BitChord
TuneTable is a modified version of [BitChord](https://github.com/kushagrasinghx/BitChord) by
kushagrasinghx, under the GPLv3. Signing a TuneTable build says it was built by this project,
not by the BitChord project.
