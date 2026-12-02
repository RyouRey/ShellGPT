# ShellGPT Termux environment (ARM64)

## Why the bootstrap must be custom-built

Termux packages are not relocatable: package binaries and scripts are built against the Termux prefix. A stock bootstrap for `com.termux` must not be extracted into ShellGPT's private directory and expected to work. ShellGPT's bootstrap must be built with:

`TERMUX_APP_PACKAGE=com.suirei.shellgpt`

The included GitHub Actions workflow checks out the official `termux/termux-packages` build system and runs its `scripts/build-bootstraps.sh` for `aarch64`. This produces a bootstrap whose prefix is `/data/data/com.suirei.shellgpt/files/usr`.

## Build the bootstrap

1. Push/import this project into a GitHub repository.
2. Open Actions → **Build ShellGPT Termux bootstrap** → Run workflow.
3. Download artifact `shellgpt-termux-bootstrap-aarch64`.
4. Put `bootstrap-aarch64.zip` into `app/src/main/assets/` (create the directory if needed).
5. Rebuild ShellGPT.

The archive is intentionally not replaced with a generic upstream `com.termux` bootstrap. Do not download a random bootstrap zip and rename it; that does not change the prefix embedded in its binaries.

## Installation behavior

On first app launch / first shell tool use, `TermuxEnvironmentManager` extracts the archive into a staging directory under `Context.getFilesDir()`, restores the upstream `SYMLINKS.txt` entries, applies executable permissions using the same path rules as the upstream Termux installer, and atomically renames the staging prefix to `files/usr`.

Expected paths:

- `HOME=$APP_FILES/home`
- `PREFIX=$APP_FILES/usr`
- `TMPDIR=$PREFIX/tmp`
- `PATH=$PREFIX/bin:/system/bin:/system/xbin:/vendor/bin:/vendor/xbin:/product/bin`

The shell runs `$PREFIX/bin/bash --login -i` in the same Termux `TerminalSession` PTY. `apt`, `dpkg`, and `pkg` are supplied by the actual bootstrap. The Termux environment is private to ShellGPT and does not require the Termux APK.

## Important limitations and safety

- This first integration targets `arm64-v8a` only.
- `pkg`/`apt` install packages inside ShellGPT's private prefix, not into Android's system partition.
- Android app sandbox and SELinux still apply. Root is not implied; `su` is a separate explicit elevation.
- `LD_PRELOAD` loads Termux's `libtermux-exec.so`; system commands may need explicit `/system/bin/...` paths if a Termux wrapper shadows them.
- The bootstrap is large (tens of MB). Ensure sufficient internal storage and a stable connection for the GitHub Actions build/download.
- Preserve Termux upstream license notices. The bootstrap includes packages with their own licenses; see the Termux packages repository and package metadata.

## Test after installing

Run these through ChatGPT:

```sh
echo "$PREFIX"
command -v bash
command -v apt
command -v pkg
apt --version
dpkg --print-architecture
```

Expected architecture: `aarch64`. Then try `pkg update`. Do not run `pkg upgrade` automatically during bootstrap installation.
