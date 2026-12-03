#!/usr/bin/env python3
"""Apply and validate the Termux package compatibility patches used by ShellGPT CI.

This helper intentionally lives outside the YAML workflow so nested heredoc/string
escaping cannot corrupt the Perl POSIX.xs patch.
"""
from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def replace_once(path: Path, old: str, new: str, description: str) -> None:
    text = path.read_text()
    if new in text:
        print(f"Already applied: {description}")
        return
    count = text.count(old)
    if count != 1:
        raise SystemExit(
            f"{description}: expected exactly one source match, found {count}; "
            "refusing an unsafe patch."
        )
    path.write_text(text.replace(old, new, 1))
    print(f"Applied: {description}")


def patch_perl() -> None:
    path = Path("/home/builder/.termux-build/perl/src/ext/POSIX/POSIX.xs")
    # The build script may use a different source root in future; use the
    # environment-provided location when invoked from a package build hook.
    import os

    path = Path(os.environ.get("TERMUX_PKG_SRCDIR", "/home/builder/.termux-build/perl/src")) / "ext/POSIX/POSIX.xs"
    text = path.read_text()
    marker = "RETVAL = ctermid(s);"
    android_impl = """#ifdef __ANDROID__
        if (s == NULL) {
            RETVAL = (char *)"/dev/tty";
        } else {
            strcpy(s, "/dev/tty");
            RETVAL = s;
        }
#else
        RETVAL = ctermid(s);
#endif"""
    if android_impl in text:
        print("Already applied: Perl ctermid Android compatibility")
        return
    if text.count(marker) != 1:
        raise SystemExit("Perl ctermid: expected exactly one ctermid(s) call; refusing patch.")
    path.write_text(text.replace(marker, android_impl, 1))
    print("Applied: Perl ctermid Android compatibility")


def main() -> None:
    prefix = Path("/data/data/com.suirei.shellgpt/files/usr")
    termux_scripts = Path("/home/builder/termux-packages")
    # Verify the compatibility header is available before allowing affected
    # package builds to proceed. This is intentionally not promoted to a
    # global runtime shim: the Termux header is a compile-time compatibility
    # facility and must not be mistaken for an implementation of Bionic APIs.
    langinfo = termux_scripts / "ndk-patches/langinfo.h"
    if not langinfo.is_file():
        raise SystemExit(f"Missing Termux compatibility header: {langinfo}")
    (prefix / "include").mkdir(parents=True, exist_ok=True)
    target = prefix / "include/langinfo.h"
    if not target.exists() or target.read_bytes() != langinfo.read_bytes():
        target.write_bytes(langinfo.read_bytes())
        print(f"Installed verified langinfo header: {target}")
    else:
        print(f"Header already current: {target}")

    patch_perl()


if __name__ == "__main__":
    main()
