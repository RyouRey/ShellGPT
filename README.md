# ShellGPT

ShellGPT is an Android application that combines a ChatGPT interface with an app-private ARM64 shell environment.

- Application ID: `com.suirei.shellgpt`
- Minimum Android version: API 26
- UI and application flow: Kotlin, Jetpack Compose
- Terminal engine: vendored Termux `terminal-emulator` and `terminal-view` modules
- Native PTY: locally compiled Termux JNI implementation
- Chat integration: SIWC authentication and ChatGPT model API

## Terminal architecture

ShellGPT owns one persistent `TerminalSession` / PTY. The Terminal tab is a display surface: commands are submitted by the ChatGPT `run_shell` function tool and their output is shown in that session. Switching between Chat and Terminal does not intentionally create a second session.

The shell is started from the private Termux bootstrap at:

- `PREFIX=$APP_FILES/usr`
- `HOME=$APP_FILES/home`
- `TMPDIR=$PREFIX/tmp`

This is the Termux package environment hosted inside ShellGPT. It is not the full Termux Android application and does not require the Termux APK.

## Build the private bootstrap

The ARM64 bootstrap must be built for ShellGPT's application package. Do not use or rename a stock `com.termux` bootstrap.

1. Open GitHub Actions in this repository.
2. Run **Build ShellGPT Termux bootstrap**.
3. Download the `shellgpt-termux-bootstrap-aarch64` artifact.
4. Extract the artifact and copy **both** `bootstrap-aarch64.zip` and `bootstrap-aarch64.sha256` into `app/src/main/assets/`.
5. Build the Android app.

The app verifies the archive against the SHA-256 file before extracting it. Keep the checksum beside the exact archive produced by the same workflow run.

Without these two assets, ChatGPT chat can still be used, but the private shell, `apt`, `dpkg`, and `pkg` environment cannot be installed.

## Build in Code On The Go

1. Open the repository project root in Code On The Go.
2. Sync Gradle.
3. Ensure the required Android SDK, NDK, and CMake components are installed.
4. Build `:app:assembleDebug`.

The Termux terminal modules are local Gradle projects; the terminal implementation is not fetched from JitPack. See `docs/TERMUX-SOURCE-INTEGRATION.md` for source provenance and native build details.

## Package manager scope

`apt`, `dpkg`, and `pkg` operate only inside ShellGPT's private prefix. They do not install packages into Android's system partition. The inspected ARM64 bootstrap includes Python 3.14; `pip` is provided by the separate `python-pip` package and can be installed with `pkg install python-pip`.

Android sandbox and SELinux restrictions still apply. Root access is not implied; any `su` operation is separate and must be explicitly requested.

The bootstrap migration provides a ShellGPT CPU wake-lock service and URL-only `termux-open` / `termux-open-url` support. Termux shared-storage setup, local-file sharing, interactive repository selection, theme reload broadcasts, and `termux-reset` are not implemented; unsupported commands fail explicitly rather than calling missing Termux app components.

## Documentation

- `docs/TERMUX-BOOTSTRAP-INTEGRATION.md` — private bootstrap generation, installation, and verification
- `docs/TERMUX-SOURCE-INTEGRATION.md` — vendored terminal source
- `docs/AI-CONTROLLED-TERMINAL.md` — ChatGPT shell tool integration
- `docs/LICENSING.md` and `licenses/` — third-party notices and licenses
