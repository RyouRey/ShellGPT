#!/usr/bin/env python3
"""Apply narrowly-scoped compatibility patches to Termux package sources."""
from __future__ import annotations

import argparse
import stat
from pathlib import Path


def patch_perl(source_dir: Path) -> None:
    path = source_dir / "ext/POSIX/POSIX.xs"
    if not path.is_file():
        raise SystemExit(f"Perl POSIX.xs not found: {path}")

    content = path.read_text()
    marker = "RETVAL = ctermid(s);"
    # This helper runs only for the Android target. Keep the replacement as a
    # plain C expression: xsubpp parses preprocessor conditionals in XS files
    # before the target C compiler sees them.
    replacement = """RETVAL = s ? (strcpy(s, "/dev/tty"), s) : (char *)"/dev/tty";"""

    if replacement in content:
        print("Already applied: Perl ctermid Android compatibility")
        return

    count = content.count(marker)
    if count != 1:
        raise SystemExit(
            f"Perl ctermid patch expected exactly one match, found {count}: {path}"
        )

    # Upstream source archives may mark files read-only. Temporarily add
    # owner-write permission, apply the narrow patch, then restore the mode.
    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(content.replace(marker, replacement, 1))
    finally:
        path.chmod(original_mode)
    print(f"Applied Perl ctermid Android compatibility: {path}")


def patch_attr(source_dir: Path) -> None:
    path = source_dir / "libmisc/walk_tree.c"
    if not path.is_file():
        raise SystemExit(f"attr walk_tree.c not found: {path}")

    content = path.read_text()
    marker = "dirtype = IFTODT(st.st_mode);"
    replacement = "dirtype = (st.st_mode & S_IFMT) >> 12;"

    if replacement in content:
        print("Already applied: attr IFTODT Android compatibility")
        return

    count = content.count(marker)
    if count != 1:
        raise SystemExit(
            f"attr IFTODT patch expected exactly one match, found {count}: {path}"
        )

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(content.replace(marker, replacement, 1))
    finally:
        path.chmod(original_mode)
    print(f"Applied attr IFTODT Android compatibility: {path}")


def patch_tar_timezone(include_dir: Path) -> None:
    """Hide timezone_t below API 35, where Bionic has no tzalloc/mktime_z."""
    path = include_dir / "time.h"
    if not path.is_file():
        raise SystemExit(f"Android sysroot time.h not found: {path}")

    content = path.read_text()
    start = "struct __timezone_t;"
    typedef = "typedef struct __timezone_t* timezone_t;"

    if "#if __ANDROID_API__ >= 35\n" + start in content:
        print("Already applied: Android timezone_t API-level guard")
        return

    if content.count(start) != 1 or content.count(typedef) != 1:
        raise SystemExit(
            "Expected one timezone_t declaration pair in Android time.h; refusing to patch."
        )

    patched = content.replace(
        start,
        "#if __ANDROID_API__ >= 35\n" + start,
        1,
    )
    patched = patched.replace(typedef, typedef + "\n#endif /* __ANDROID_API__ >= 35 */", 1)

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(patched)
    finally:
        path.chmod(original_mode)

    print(f"Applied Android timezone_t API-level guard: {path}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("package", choices=("perl", "attr", "libacl", "tar"))
    parser.add_argument("source_dir", type=Path)
    args = parser.parse_args()

    if args.package == "perl":
        patch_perl(args.source_dir)
    elif args.package in ("attr", "libacl"):
        patch_attr(args.source_dir)
    elif args.package == "tar":
        patch_tar_timezone(args.source_dir)


if __name__ == "__main__":
    main()
