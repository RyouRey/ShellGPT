# Licensing inventory

## ShellGPT-authored code
The ShellGPT-specific Kotlin/Compose integration and Java host adapter are authored for this project.

## Vendored Termux source
The following source modules were copied from the user-provided `termux-app-0.118.3.zip` archive (upstream tag `v0.118.3`):

- `termux/terminal-emulator/`
- `termux/terminal-view/`

The upstream `LICENSE.md` says the Termux repository is GPLv3-only and identifies the `terminal-view` and `terminal-emulator` libraries as exceptions using Apache License 2.0. The corresponding full Apache-2.0 license text is included at `licenses/Apache-2.0.txt`; the upstream license notice is included at `licenses/TERMUX-LICENSE.md`.

The upstream Java package names are preserved (`com.termux.terminal` and `com.termux.view`) because JNI method exports in `termux.c` depend on `com.termux.terminal.JNI`. The PTY C source is included in `terminal-emulator/src/main/jni/`.

## Build adaptations
Only Gradle module scripts, Android library manifests, and `Android.mk` build flags were adapted for this project. The upstream Java terminal engine/view source and PTY JNI implementation were retained. The local Gradle modules replace the previous JitPack binary dependency.

## Not included
The GPLv3 Termux app module and `termux-shared` module are not vendored in this stage. Neither is the Termux bootstrap/userland. The app therefore still launches Android `/system/bin/sh`, not a complete Termux `$PREFIX` environment.

## Upstream
- Repository: https://github.com/termux/termux-app
- Tag: `v0.118.3`
- Archive supplied by the user: `termux-app-0.118.3.zip`
- Upstream license notice: `licenses/TERMUX-LICENSE.md`
