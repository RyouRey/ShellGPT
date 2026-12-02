# ShellGPT — Stage 3C: Vendored Termux Terminal Source

Application ID: `com.suirei.shellgpt` · minSdk 26 · Kotlin + Jetpack Compose.

## Requested language split

- Kotlin: ShellGPT UI, Jetpack Compose, ChatGPT/SIWC, ViewModel and app flow.
- Java: vendored Termux `terminal-emulator` and `terminal-view` source, plus the ShellGPT host adapter.
- C/JNI: Termux PTY implementation compiled locally as `libtermux.so`.

## Terminal behavior

ShellGPT owns exactly one persistent `TerminalSession` / PTY. It starts Android's interactive `/system/bin/sh`. Typing `su` requests root inside that same PTY (subject to KernelSU policy); `exit` returns to the original shell. Chat and Terminal are separate views, but switching tabs does not create a second session.

## Termux source integration

The `termux/terminal-emulator` and `termux/terminal-view` modules contain source copied from the user-supplied `termux-app-0.118.3.zip` archive (upstream tag `v0.118.3`).

- Java sources are retained under their upstream packages: `com.termux.terminal` and `com.termux.view`.
- `terminal-emulator/src/main/jni/termux.c` is retained as the PTY implementation. Gradle builds it as `libtermux.so` through CMake, matching the CMake-based NDK project supplied for Code On The Go. `Android.mk` is retained as upstream/reference source but is not invoked by this build.
- The modules are local Gradle projects. There is no JitPack dependency for Termux.
- `app/.../TermuxTerminalController.java` is the ShellGPT-specific Java adapter.
- Kotlin UI continues to host `com.termux.view.TerminalView` through `AndroidView`.

The upstream source has been minimally adapted for current Android Gradle Plugin configuration: module Gradle scripts and library manifests are ShellGPT build wrappers; the Java terminal implementation and PTY JNI source remain in the upstream packages. See `docs/TERMUX-SOURCE-INTEGRATION.md`.

## Scope: terminal engine vs full Termux

This stage vendors the Termux terminal UI/emulator and PTY engine, not the entire Termux Android application. It does not yet include Termux's `termux-shared` app services, bootstrap archives, `$PREFIX`, `apt`, `pkg`, or the Termux package repository. The initial shell remains Android `/system/bin/sh`.

## Build in Code On The Go

1. Extract this ZIP.
2. Open the `ShellGPT-Stage3-TermuxBridge` project root.
3. Sync Gradle.
4. Ensure the Code On The Go NDK `29.0.14206865` and CMake are installed (the same NDK version used by the supplied working sample project).
5. Run `:app:assembleDebug`.

The terminal-emulator module compiles `libtermux.so` from `src/main/jni/termux.c` using CMake for `arm64-v8a`. This avoids invoking the NDK `ndk-build` shell wrapper, which rejected the Android ARM64 host architecture (`aarch64`) in the earlier build log. It does not remove or replace the PTY JNI implementation.

## Verification

- In Terminal, run `id`; it should show the app's ordinary UID.
- Type `su`, approve the KernelSU prompt, then run `id`; if policy permits, it should show `uid=0(root)`.
- Type `exit`; the original shell should resume.
- Switch to Chat and back to Terminal; the same session should remain alive.

## Licensing and provenance

See `docs/LICENSING.md`, `licenses/TERMUX-LICENSE.md`, and `licenses/Apache-2.0.txt`. Upstream notices are retained. Do not remove attribution or license files when redistributing.
<<<<<<< HEAD
\nSee `docs/CODE-ON-THE-GO-NDK-FIX.md` for the NDK build migration details.\n
## AI-controlled terminal

The terminal is display-only; ChatGPT issues shell commands through the persistent PTY and receives command output. See `docs/AI-CONTROLLED-TERMINAL.md`.\n

The AI-controlled terminal uses a real Responses API function tool (`run_shell`), not text-tag parsing. See `docs/AI-CONTROLLED-TERMINAL.md`.\n
=======

See `docs/CODE-ON-THE-GO-NDK-FIX.md` for the NDK build migration details.

## AI-controlled terminal

The terminal is display-only; ChatGPT issues shell commands through the persistent PTY and receives command output. See `docs/AI-CONTROLLED-TERMINAL.md`.

The AI-controlled terminal uses a real Responses API function tool (`run_shell`), not text-tag parsing. See `docs/AI-CONTROLLED-TERMINAL.md`.

>>>>>>> 783499f4db975b2f73bb2b897d2410d27ec79920
## Termux environment (Stage 5)

ShellGPT now includes a private-prefix Termux bootstrap installer and starts its single PTY with Termux Bash after bootstrap installation. The bootstrap archive itself must be generated for the ShellGPT package ID; do not use the stock `com.termux` archive.

Run `.github/workflows/build-termux-bootstrap.yml` in GitHub Actions, download the `shellgpt-termux-bootstrap-aarch64` artifact, and place `bootstrap-aarch64.zip` in `app/src/main/assets/` before building the APK. See `docs/TERMUX-BOOTSTRAP-INTEGRATION.md`.

### Required one-time bootstrap preparation

The source ZIP does not contain a prebuilt ARM64 bootstrap because it must be compiled for ShellGPT's own package prefix. Run the included GitHub Actions workflow and add its `bootstrap-aarch64.zip` artifact to `app/src/main/assets/` before building the APK. Without that asset, chat still works, but Termux package installation and terminal startup remain unavailable.
