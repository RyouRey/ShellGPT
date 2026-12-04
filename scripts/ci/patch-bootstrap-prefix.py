#!/usr/bin/env python3
"""Rewrite stale Termux app-data paths in a generated ShellGPT bootstrap ZIP.

Do not globally replace the com.termux package identifier: Android component
class names and the bundled TermuxAm Java package are separate compatibility
interfaces and must be reviewed independently.
"""
from __future__ import annotations

import argparse
import copy
import os
from pathlib import Path
import tempfile
import zipfile

REPLACEMENTS = (
    (
        b"/data/data/com.termux/files/usr",
        b"/data/data/com.suirei.shellgpt/files/usr",
    ),
    (
        b"/data/data/com.termux/files/home",
        b"/data/data/com.suirei.shellgpt/files/home",
    ),
    (
        b"/data/data/com.termux/cache",
        b"/data/data/com.suirei.shellgpt/cache",
    ),
    (
        b"/data/data/com.termux/files",
        b"/data/data/com.suirei.shellgpt/files",
    ),
    (
        b"Termux (com.termux; install-prefix:",
        b"ShellGPT (com.suirei.shellgpt; install-prefix:",
    ),
    (
        b'echo -n "com.termux"',
        b'echo -n "com.suirei.shellgpt"',
    ),
)

STALE_PATHS = (
    b"/data/data/com.termux/files/usr",
    b"/data/data/com.termux/files/home",
    b"/data/data/com.termux/cache",
    b"/data/data/com.termux/files",
)


def rewrite_text(data: bytes, member_name: str = "") -> tuple[bytes, int]:
    """Patch UTF-8 text payloads and adapt known Android integration scripts."""
    if b"\0" in data:
        return data, 0
    try:
        data.decode("utf-8")
    except UnicodeDecodeError:
        return data, 0

    total = 0
    for old, new in REPLACEMENTS:
        count = data.count(old)
        if count:
            data = data.replace(old, new)
            total += count

    special_replacements = {}
    if member_name == "bin/termux-wake-lock":
        special_replacements = {
            b'''am startservice \\
\t--user "$TERMUX__USER_ID" \\
\t-a "com.termux.service_wake_lock" \\
\t"com.termux/com.termux.app.TermuxService" \\
\t> /dev/null''':
            b'''am startservice \\
\t--user "$TERMUX__USER_ID" \\
\t-a "com.suirei.shellgpt.action.WAKE_LOCK" \\
\t"com.suirei.shellgpt/com.suirei.shellgpt.terminal.ShellGptWakeLockService" \\
\t> /dev/null'''
        }
    elif member_name == "bin/termux-wake-unlock":
        special_replacements = {
            b'''am startservice \\
\t--user "$TERMUX__USER_ID" \\
\t-a "com.termux.service_wake_unlock" \\
\t"com.termux/com.termux.app.TermuxService" \\
\t> /dev/null''':
            b'''am startservice \\
\t--user "$TERMUX__USER_ID" \\
\t-a "com.suirei.shellgpt.action.WAKE_UNLOCK" \\
\t"com.suirei.shellgpt/com.suirei.shellgpt.terminal.ShellGptWakeLockService" \\
\t> /dev/null'''
        }
    elif member_name == "bin/termux-open":
        special_replacements = {
            b'''am broadcast --user "$TERMUX__USER_ID" \\
\t-a "$ACTION" \\
\t-n "com.termux/com.termux.app.TermuxOpenReceiver" \\
\t$EXTRAS \\
\t-d "$FILE" \\
\t> /dev/null''':
            b'''case "$ACTION" in
    android.intent.action.VIEW) ;;
    *)
        echo "ShellGPT termux-open supports URL viewing only; file sharing is not available yet." >&2
        exit 1
        ;;
esac

case "$FILE" in
    http://*|https://*) ;;
    *)
        echo "ShellGPT cannot share app-private/local files with external apps yet." >&2
        exit 1
        ;;
esac

am start --user "$TERMUX__USER_ID" \\
    -a "$ACTION" \\
    $EXTRAS \\
    -d "$FILE" \\
    > /dev/null'''
        }
    elif member_name == "bin/termux-open-url":
        data = (
            b"#!/data/data/com.suirei.shellgpt/files/usr/bin/sh\n"
            b'if [ "$#" -ne 1 ]; then echo "ShellGPT termux-open-url accepts one URL argument." >&2; exit 1; fi\n'
            b'case "$1" in http://*|https://*) ;; *) echo "Only HTTP and HTTPS URLs can be opened by ShellGPT." >&2; exit 1 ;; esac\n'
            b'case "${TERMUX__USER_ID:-}" in ""|*[!0-9]*|0[0-9]*) TERMUX__USER_ID=0 ;; esac\n'
            b'exec am start --user "$TERMUX__USER_ID" -a android.intent.action.VIEW -d "$1" > /dev/null\n'
        )
        total += 1
        return data, total
    elif member_name == "bin/termux-setup-storage":
        data = (
            b"#!/data/data/com.suirei.shellgpt/files/usr/bin/bash\n"
            b'echo "ShellGPT storage setup is not implemented yet. Android shared-storage access requires an app-mediated Storage Access Framework permission flow." >&2\n'
            b"exit 1\n"
        )
        total += 1
        return data, total
    elif member_name == "bin/termux-reload-settings":
        special_replacements = {
            b'''am broadcast --user "$TERMUX__USER_ID" -a "com.termux.app.reload_style" "com.termux" > /dev/null''':
            b'''echo "ShellGPT does not currently implement the Termux theme/settings reload broadcast." >&2
exit 1'''
        }
    elif member_name == "bin/termux-change-repo":
        data = (
            b"#!/data/data/com.suirei.shellgpt/files/usr/bin/bash\n"
            b'echo "termux-change-repo is interactive and not supported in ShellGPT. Edit $PREFIX/etc/apt/sources.list with a non-interactive command instead." >&2\n'
            b"exit 1\n"
        )
        total += 1
        return data, total
    elif member_name == "bin/termux-reset":
        # The upstream reset command also tries to stop Termux's Android
        # service. ShellGPT has no equivalent reset UI yet, so fail safely.
        data = (
            b"#!/data/data/com.suirei.shellgpt/files/usr/bin/bash\n"
            b'echo "termux-reset is disabled in ShellGPT. Clear ShellGPT app data to remove the private environment." >&2\n'
            b"exit 1\n"
        )
        total += 1
        return data, total

    for old, new in special_replacements.items():
        count = data.count(old)
        if count != 1:
            raise RuntimeError(
                f"Expected exactly one known integration block in {member_name}; found {count}"
            )
        data = data.replace(old, new, 1)
        total += 1

    return data, total


def patch_archive(archive: Path) -> tuple[int, int]:
    if not archive.is_file():
        raise FileNotFoundError(archive)

    fd, temporary_name = tempfile.mkstemp(
        prefix=archive.name + ".",
        suffix=".patched",
        dir=str(archive.parent),
    )
    os.close(fd)
    temporary = Path(temporary_name)
    changed_files = 0
    replacements = 0

    try:
        with zipfile.ZipFile(archive, "r") as source:
            with zipfile.ZipFile(temporary, "w", allowZip64=True) as output:
                output.comment = source.comment
                for info in source.infolist():
                    payload = source.read(info.filename)
                    if not info.is_dir():
                        payload, count = rewrite_text(payload, info.filename)
                        if count:
                            changed_files += 1
                            replacements += count
                    output.writestr(copy.copy(info), payload)

        # Validate the rewritten archive before replacing the original.
        with zipfile.ZipFile(temporary, "r") as check:
            bad_member = check.testzip()
            if bad_member:
                raise RuntimeError(f"ZIP CRC validation failed: {bad_member}")
            for info in check.infolist():
                if info.is_dir():
                    continue
                payload = check.read(info.filename)
                if b"\0" in payload:
                    continue
                try:
                    payload.decode("utf-8")
                except UnicodeDecodeError:
                    continue
                if any(token in payload for token in STALE_PATHS):
                    raise RuntimeError(
                        f"Stale com.termux app-data path remains in {info.filename}"
                    )

            pkg = check.read("bin/pkg")
            if b"/data/data/com.suirei.shellgpt/files/usr/bin/termux-setup-package-manager" not in pkg:
                raise RuntimeError("bin/pkg does not reference the ShellGPT package-manager helper")
            termux_info = check.read("bin/termux-info")
            if b'echo -n "com.suirei.shellgpt"' not in termux_info:
                raise RuntimeError("bin/termux-info package identifier was not migrated")

            for name in (
                "bin/termux-open",
                "bin/termux-open-url",
                "bin/termux-wake-lock",
                "bin/termux-wake-unlock",
                "bin/termux-setup-storage",
                "bin/termux-change-repo",
                "bin/termux-reload-settings",
                "bin/termux-reset",
            ):
                payload = check.read(name)
                if b"com.termux/" in payload or b"com.termux.app." in payload:
                    raise RuntimeError(f"{name} still calls a missing Termux Android component")

        os.replace(temporary, archive)
        return changed_files, replacements
    except Exception:
        temporary.unlink(missing_ok=True)
        raise


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("archive", type=Path, help="Generated bootstrap-aarch64.zip")
    args = parser.parse_args()

    changed_files, replacements = patch_archive(args.archive)
    print(
        f"ShellGPT bootstrap prefix migration verified: "
        f"{changed_files} text files changed, {replacements} replacements."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
