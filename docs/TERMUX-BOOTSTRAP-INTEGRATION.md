# ShellGPT private Termux environment (ARM64)

## Why the bootstrap must be custom-built

Termux package binaries and scripts are built against a package-specific prefix. A stock `com.termux` bootstrap must not be extracted into ShellGPT's private directory and expected to work.

The pinned Termux packages revision used by this repository defines `TERMUX_APP__PACKAGE_NAME` in `scripts/properties.sh`. The workflow changes that build property from `com.termux` to `com.suirei.shellgpt` before generating the bootstrap. In that upstream revision, `TERMUX_APP_PACKAGE` is a deprecated alias for `TERMUX_APP__PACKAGE_NAME`; it is not the property the workflow edits.

At runtime, ShellGPT also exports `TERMUX_APP_PACKAGE=com.suirei.shellgpt` to the shell process. This runtime environment variable and the upstream build property serve different stages and should not be treated as interchangeable configuration steps.

## Build the bootstrap

1. Open GitHub Actions in this repository.
2. Run **Build ShellGPT Termux bootstrap**.
3. Download the artifact named `shellgpt-termux-bootstrap-aarch64`.
4. Extract the artifact. It contains:
   - `bootstrap-aarch64.zip`
   - `bootstrap-aarch64.sha256`
5. Copy both files into `app/src/main/assets/`.
6. Rebuild ShellGPT.

Do not download a random bootstrap archive, rename it, or pair an archive with a checksum from a different workflow run. The app verifies SHA-256 before extraction.

## Installation behavior

On first app launch / first shell tool use, `TermuxEnvironmentManager`:

1. Confirms the device's primary ABI is `arm64-v8a`.
2. Verifies `bootstrap-aarch64.zip` against `bootstrap-aarch64.sha256`.
3. Extracts regular files into a staging directory under `Context.getFilesDir()`.
4. Validates archive paths and recreates the upstream `SYMLINKS.txt` entries.
5. Promotes the completed staging directory to `files/usr`, preserving the previous prefix for rollback until validation succeeds.
6. Checks the required Bash, apt, dpkg, pkg, apt sources, and Termux exec library paths.

Expected runtime paths:

- `HOME=$APP_FILES/home`
- `PREFIX=$APP_FILES/usr`
- `TMPDIR=$PREFIX/tmp`
- `PATH=$PREFIX/bin:/system/bin:/system/xbin:/vendor/bin:/vendor/xbin:/product/bin`

The single persistent terminal session starts `$PREFIX/bin/bash --login -i`. The bootstrap supplies `apt`, `dpkg`, and `pkg`. The environment is private to ShellGPT and does not require the Termux APK.

## Package manager scope and limitations

- This integration targets `arm64-v8a` only.
- `pkg`, `apt`, and `dpkg` install and manage packages inside ShellGPT's private prefix, not Android's system partition.
- Python and `pip` are available only after the relevant Python package is present and installed in this prefix; the presence of the package manager alone does not mean every package is preinstalled.
- Android app sandbox and SELinux restrictions still apply. Root is not implied.
- The bootstrap is large. Keep sufficient internal storage available.
- Preserve upstream and package-specific license notices.

## Verification after installing

Run these checks through ChatGPT's shell tool:

```sh
printf 'PREFIX=%s\n' "$PREFIX"
command -v bash
command -v apt
command -v dpkg
command -v pkg
apt --version
dpkg --print-architecture
```

Expected architecture: `aarch64`. Then try `pkg update`. Do not run `pkg upgrade` automatically during bootstrap installation.
