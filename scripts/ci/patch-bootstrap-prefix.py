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


def rewrite_text(data: bytes) -> tuple[bytes, int]:
    """Patch only UTF-8 text payloads; binary package files remain untouched."""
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
                        payload, count = rewrite_text(payload)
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
